package com.empresa.serviceimpl;

import com.empresa.dto.RiesgoMorosidadDto;
import com.empresa.entity.Contrato;
import com.empresa.entity.Cuota;
import com.empresa.entity.Pago;
import com.empresa.ia.NaiveBayesMorosidad;
import com.empresa.ia.NaiveBayesMorosidad.Muestra;
import com.empresa.repository.ContratoRepository;
import com.empresa.repository.CuotaRepository;
import com.empresa.repository.PagoRepository;
import com.empresa.service.RiesgoMorosidadService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * HU32 - Riesgo de morosidad de inquilinos.
 *
 * 1. Entrena un Naive Bayes con todas las cuotas ya vencidas del sistema:
 *    la etiqueta es si se pagó completa hasta su fecha de vencimiento.
 * 2. Para cada contrato vigente calcula las mismas características con el
 *    historial actual del inquilino y estima la probabilidad de que no pague
 *    a tiempo su próxima cuota.
 */
@Service
public class RiesgoMorosidadServiceImpl implements RiesgoMorosidadService {

    private static final BigDecimal MONTO_MEDIO = new BigDecimal("1000");
    private static final BigDecimal MONTO_ALTO = new BigDecimal("2500");

    @Autowired
    private ContratoRepository contratoRepository;

    @Autowired
    private CuotaRepository cuotaRepository;

    @Autowired
    private PagoRepository pagoRepository;

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> evaluarContratosVigentes() {

        Datos datos = cargarDatos();

        List<RiesgoMorosidadDto> contratos = contratoRepository
                .consultaDinamica(-1, -1, "VIGENTE").stream()
                .map(c -> evaluar(c, datos))
                .sorted(Comparator.comparingDouble(RiesgoMorosidadDto::probabilidad).reversed())
                .toList();

        Map<String, Object> modelo = new LinkedHashMap<>();
        modelo.put("algoritmo", "Naive Bayes con suavizado de Laplace");
        modelo.put("cuotasEntrenamiento", datos.modelo.getTotalMuestras());
        modelo.put("cuotasMorosas", datos.modelo.getMuestras(NaiveBayesMorosidad.MOROSA));
        modelo.put("cuotasPuntuales", datos.modelo.getMuestras(NaiveBayesMorosidad.PUNTUAL));
        modelo.put("fechaEvaluacion", datos.hoy.toString());

        Map<String, Object> salida = new LinkedHashMap<>();
        salida.put("modelo", modelo);
        salida.put("contratos", contratos);
        return salida;
    }

    @Override
    @Transactional(readOnly = true)
    public RiesgoMorosidadDto evaluarContrato(int idContrato) {

        Contrato contrato = contratoRepository.consultaDinamica(-1, -1, "VIGENTE").stream()
                .filter(c -> c.getIdContrato() == idContrato)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No existe un contrato vigente con ese id"));

        return evaluar(contrato, cargarDatos());
    }

    // ---------- datos y entrenamiento ----------

    private record Datos(
            LocalDate hoy,
            Map<Integer, List<Cuota>> vencidasPorInquilino,
            Map<Integer, BigDecimal> pagadoATiempo,
            NaiveBayesMorosidad modelo) {
    }

    private Datos cargarDatos() {

        LocalDate hoy = LocalDate.now(ZoneId.of("America/Lima"));

        // Lo pagado de cada cuota hasta su fecha de vencimiento (pagos no anulados)
        Map<Integer, BigDecimal> pagadoATiempo = new HashMap<>();
        for (Pago p : pagoRepository.consultaDinamica(-1, "", "REGISTRADO")) {
            Cuota c = p.getCuota();
            if (p.getFechaPago() != null
                    && !p.getFechaPago().toLocalDate().isAfter(c.getFechaVencimiento())) {
                pagadoATiempo.merge(c.getIdCuota(), p.getMonto(), BigDecimal::add);
            }
        }

        // Cuotas ya vencidas (las canceladas por rescisión no cuentan), por inquilino y en orden
        Map<Integer, List<Cuota>> vencidasPorInquilino = cuotaRepository
                .consultaDinamica(-1, "", "").stream()
                .filter(c -> !"CANCELADA".equals(c.getEstado()))
                .filter(c -> c.getFechaVencimiento().isBefore(hoy))
                .sorted(Comparator.comparing(Cuota::getFechaVencimiento))
                .collect(Collectors.groupingBy(
                        c -> c.getContrato().getInquilino().getIdInquilino(),
                        Collectors.toList()));

        List<Muestra> muestras = new ArrayList<>();
        for (List<Cuota> cuotas : vencidasPorInquilino.values()) {
            for (int i = 0; i < cuotas.size(); i++) {
                Cuota actual = cuotas.get(i);
                List<Cuota> anteriores = cuotas.subList(0, i).stream()
                        .filter(c -> c.getFechaVencimiento().isBefore(actual.getFechaVencimiento()))
                        .toList();
                muestras.add(new Muestra(
                        caracteristicas(anteriores, actual.getMonto(), pagadoATiempo),
                        atrasada(actual, pagadoATiempo)));
            }
        }

        NaiveBayesMorosidad modelo = new NaiveBayesMorosidad();
        modelo.entrenar(muestras);

        return new Datos(hoy, vencidasPorInquilino, pagadoATiempo, modelo);
    }

    // ---------- características ----------

    static boolean atrasada(Cuota cuota, Map<Integer, BigDecimal> pagadoATiempo) {
        return pagadoATiempo.getOrDefault(cuota.getIdCuota(), BigDecimal.ZERO)
                .compareTo(cuota.getMonto()) < 0;
    }

    static Map<String, String> caracteristicas(
            List<Cuota> anteriores, BigDecimal monto, Map<Integer, BigDecimal> pagadoATiempo) {

        Map<String, String> f = new LinkedHashMap<>();

        if (anteriores.isEmpty()) {
            f.put("historial", "SIN_HISTORIAL");
            f.put("ultimaCuota", "SIN_HISTORIAL");
        } else {
            long atrasos = anteriores.stream().filter(c -> atrasada(c, pagadoATiempo)).count();
            double ratio = (double) atrasos / anteriores.size();
            f.put("historial", atrasos == 0 ? "PUNTUAL"
                    : ratio < 0.34 ? "ALGUN_ATRASO" : "ATRASOS_FRECUENTES");
            f.put("ultimaCuota", atrasada(anteriores.get(anteriores.size() - 1), pagadoATiempo)
                    ? "ATRASADA" : "A_TIEMPO");
        }

        f.put("monto", monto.compareTo(MONTO_MEDIO) < 0 ? "BAJO"
                : monto.compareTo(MONTO_ALTO) < 0 ? "MEDIO" : "ALTO");

        return f;
    }

    // ---------- predicción ----------

    private RiesgoMorosidadDto evaluar(Contrato contrato, Datos datos) {

        List<Cuota> historial = datos.vencidasPorInquilino.getOrDefault(
                contrato.getInquilino().getIdInquilino(), List.of());

        Map<String, String> f = caracteristicas(historial, contrato.getMonto(), datos.pagadoATiempo);
        double p = datos.modelo.probabilidadMorosidad(f);
        String nivel = NaiveBayesMorosidad.nivel(p);

        return new RiesgoMorosidadDto(
                contrato.getIdContrato(),
                contrato.getInquilino().getNombres() + " " + contrato.getInquilino().getApellidos(),
                contrato.getInmueble().getDireccion(),
                contrato.getMonto(),
                Math.round(p * 1000) / 10.0,
                nivel,
                f,
                switch (nivel) {
                    case "ALTO" -> "Contactar al inquilino antes del vencimiento y revisar sus cuotas pendientes";
                    case "MEDIO" -> "Enviar un recordatorio de pago unos días antes del vencimiento";
                    default -> "Seguimiento normal";
                });
    }
}

package com.empresa.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;

import com.empresa.dto.RiesgoMorosidadDto;
import com.empresa.entity.Contrato;
import com.empresa.entity.Cuota;
import com.empresa.entity.Inmueble;
import com.empresa.entity.Inquilino;
import com.empresa.entity.Pago;
import com.empresa.repository.ContratoRepository;
import com.empresa.repository.CuotaRepository;
import com.empresa.repository.PagoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/** HU32 - Pruebas del servicio de riesgo de morosidad. */
@ExtendWith(MockitoExtension.class)
class RiesgoMorosidadServiceImplTest {

    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Lima"));

    @Mock private ContratoRepository contratoRepository;
    @Mock private CuotaRepository cuotaRepository;
    @Mock private PagoRepository pagoRepository;

    @InjectMocks private RiesgoMorosidadServiceImpl service;

    private Contrato moroso;
    private Contrato puntual;

    private Contrato contrato(int id, String nombre) {
        Inquilino q = new Inquilino();
        q.setIdInquilino(id);
        q.setNombres(nombre);
        q.setApellidos("Prueba");
        Inmueble i = new Inmueble();
        i.setDireccion("Av. " + nombre + " 123");
        Contrato c = new Contrato();
        c.setIdContrato(id);
        c.setInquilino(q);
        c.setInmueble(i);
        c.setMonto(new BigDecimal("1500.00"));
        c.setEstado("VIGENTE");
        return c;
    }

    /** 8 cuotas ya vencidas por contrato; el puntual pagó todas el día de vencimiento. */
    @BeforeEach
    void datos() {
        moroso = contrato(1, "Mario");
        puntual = contrato(2, "Paula");
        List<Cuota> cuotas = new ArrayList<>();
        List<Pago> pagos = new ArrayList<>();
        int id = 100;
        for (Contrato c : List.of(moroso, puntual)) {
            for (int m = 8; m >= 1; m--) {
                Cuota cu = new Cuota();
                cu.setIdCuota(id++);
                cu.setContrato(c);
                cu.setFechaVencimiento(HOY.minusMonths(m));
                cu.setMonto(c.getMonto());
                cu.setEstado(c == puntual ? "PAGADA" : "VENCIDA");
                cuotas.add(cu);
                if (c == puntual) {
                    Pago p = new Pago();
                    p.setCuota(cu);
                    p.setMonto(cu.getMonto());
                    p.setFechaPago(cu.getFechaVencimiento().atStartOfDay());
                    pagos.add(p);
                }
            }
        }
        lenient().when(contratoRepository.consultaDinamica(-1, -1, "VIGENTE")).thenReturn(List.of(puntual, moroso));
        lenient().when(cuotaRepository.consultaDinamica(-1, "", "")).thenReturn(cuotas);
        lenient().when(pagoRepository.consultaDinamica(-1, "", "REGISTRADO")).thenReturn(pagos);
    }

    @Test
    @DisplayName("HU32 - El inquilino con atrasos sale ALTO, el puntual BAJO, y la lista va de mayor a menor riesgo")
    @SuppressWarnings("unchecked")
    void evaluaContratosVigentes() {
        Map<String, Object> salida = service.evaluarContratosVigentes();
        List<RiesgoMorosidadDto> contratos = (List<RiesgoMorosidadDto>) salida.get("contratos");
        Map<String, Object> modelo = (Map<String, Object>) salida.get("modelo");

        assertEquals(16, modelo.get("cuotasEntrenamiento"));
        assertEquals(8, modelo.get("cuotasMorosas"));
        assertEquals(2, contratos.size());

        RiesgoMorosidadDto primero = contratos.get(0);
        RiesgoMorosidadDto segundo = contratos.get(1);
        assertEquals(1, primero.idContrato());
        assertEquals("ALTO", primero.nivel());
        assertEquals("ATRASOS_FRECUENTES", primero.factores().get("historial"));
        assertEquals("BAJO", segundo.nivel());
        assertEquals("PUNTUAL", segundo.factores().get("historial"));
        assertTrue(primero.probabilidad() > segundo.probabilidad());
    }

    @Test
    @DisplayName("HU32 - Un pago hecho después del vencimiento cuenta como atraso")
    void pagoTardioEsAtraso() {
        Cuota cu = new Cuota();
        cu.setIdCuota(1);
        cu.setMonto(new BigDecimal("1500.00"));

        assertTrue(RiesgoMorosidadServiceImpl.atrasada(cu, Map.of()));
        assertTrue(RiesgoMorosidadServiceImpl.atrasada(cu, Map.of(1, new BigDecimal("1000.00"))));
        assertEquals(false, RiesgoMorosidadServiceImpl.atrasada(cu, Map.of(1, new BigDecimal("1500.00"))));
    }

    @Test
    @DisplayName("HU32 - Contrato que no está vigente: 404")
    void contratoNoVigente_404() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.evaluarContrato(99));

        assertEquals(HttpStatus.NOT_FOUND.value(), ex.getStatusCode().value());
    }
}

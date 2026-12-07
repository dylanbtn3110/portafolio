package com.empresa.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.empresa.dto.ContratoRegistroDto;
import com.empresa.entity.Contrato;
import com.empresa.entity.Cuota;
import com.empresa.entity.Inmueble;
import com.empresa.entity.Inquilino;
import com.empresa.entity.Propietario;
import com.empresa.entity.TipoInmueble;
import com.empresa.repository.ContratoRepository;
import com.empresa.repository.CuotaRepository;
import com.empresa.repository.InmuebleRepository;
import com.empresa.repository.InquilinoRepository;
import com.empresa.repository.PagoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pruebas unitarias del bloque 3 (contratos):
 * HU08 registrar contrato y generar cuotas, HU18 finalizar / rescindir contrato.
 */
@ExtendWith(MockitoExtension.class)
class ContratoServiceImplTest {

    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Lima"));

    @Mock private ContratoRepository repository;
    @Mock private InmuebleRepository inmuebleRepository;
    @Mock private InquilinoRepository inquilinoRepository;
    @Mock private CuotaRepository cuotaRepository;
    @Mock private PagoRepository pagoRepository;

    @InjectMocks private ContratoServiceImpl service;

    // ---------- datos de prueba ----------

    private Inmueble inmueble(String estado) {
        Propietario propietario = new Propietario();
        propietario.setEstado("ACTIVO");
        TipoInmueble tipo = new TipoInmueble();
        tipo.setEstado("ACTIVO");
        Inmueble inmueble = new Inmueble();
        inmueble.setIdInmueble(10);
        inmueble.setEstado(estado);
        inmueble.setPropietario(propietario);
        inmueble.setIdTipoInmueble(tipo);
        return inmueble;
    }

    private Inquilino inquilino(String estado) {
        Inquilino inquilino = new Inquilino();
        inquilino.setIdInquilino(20);
        inquilino.setEstado(estado);
        return inquilino;
    }

    private ContratoRegistroDto dto(LocalDate inicio, LocalDate fin, String monto) {
        ContratoRegistroDto dto = new ContratoRegistroDto();
        dto.setIdInmueble(10);
        dto.setIdInquilino(20);
        dto.setFechaInicio(inicio);
        dto.setFechafinal(fin);
        dto.setMonto(new BigDecimal(monto));
        return dto;
    }

    private Contrato contratoVigente(LocalDate inicio, LocalDate fin) {
        Contrato contrato = new Contrato();
        contrato.setIdContrato(1);
        contrato.setFechaInicio(inicio);
        contrato.setFechafinal(fin);
        contrato.setMonto(new BigDecimal("1500.00"));
        contrato.setEstado("VIGENTE");
        return contrato;
    }

    private Cuota cuota(int id, LocalDate vencimiento) {
        Cuota cuota = new Cuota();
        cuota.setIdCuota(id);
        cuota.setFechaVencimiento(vencimiento);
        cuota.setMonto(new BigDecimal("1500.00"));
        cuota.setEstado("PENDIENTE");
        return cuota;
    }

    private static HttpStatus status(ResponseStatusException ex) {
        return HttpStatus.valueOf(ex.getStatusCode().value());
    }

    // ---------- HU08: registrar contrato ----------

    @Test
    @DisplayName("HU08 - Contrato válido: queda VIGENTE, genera una cuota por mes y el inmueble pasa a ALQUILADO")
    void registraContrato_valido_generaCuotas() {
        Inmueble inmueble = inmueble("DISPONIBLE");
        when(inmuebleRepository.buscarParaContrato(10)).thenReturn(Optional.of(inmueble));
        when(repository.existsByInmueble_IdInmuebleAndEstado(10, "VIGENTE")).thenReturn(false);
        when(inquilinoRepository.findById(20)).thenReturn(Optional.of(inquilino("ACTIVO")));
        when(repository.save(any(Contrato.class))).thenAnswer(inv -> inv.getArgument(0));

        LocalDate inicio = LocalDate.of(2027, 1, 15);
        Contrato contrato = service.registraContrato(dto(inicio, inicio.plusMonths(12), "1500.00"));

        assertEquals("VIGENTE", contrato.getEstado());
        assertEquals("ALQUILADO", inmueble.getEstado());

        ArgumentCaptor<Cuota> cuotas = ArgumentCaptor.forClass(Cuota.class);
        verify(cuotaRepository, times(12)).save(cuotas.capture());
        List<Cuota> generadas = cuotas.getAllValues();
        assertEquals("2027-01", generadas.get(0).getPeriodo());
        assertEquals(inicio, generadas.get(0).getFechaVencimiento());
        assertEquals("2027-12", generadas.get(11).getPeriodo());
        generadas.forEach(c -> {
            assertEquals("PENDIENTE", c.getEstado());
            assertEquals(new BigDecimal("1500.00"), c.getMonto());
        });
        verify(inmuebleRepository).save(inmueble);
    }

    @Test
    @DisplayName("HU08 - Inmueble ya alquilado: 409 y no se guarda nada")
    void registraContrato_inmuebleOcupado_409() {
        when(inmuebleRepository.buscarParaContrato(10)).thenReturn(Optional.of(inmueble("ALQUILADO")));

        LocalDate inicio = LocalDate.of(2027, 1, 15);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.registraContrato(dto(inicio, inicio.plusMonths(6), "1500.00")));

        assertEquals(HttpStatus.CONFLICT, status(ex));
        verify(repository, never()).save(any());
        verify(cuotaRepository, never()).save(any());
    }

    @Test
    @DisplayName("HU08 - Duración que no es de meses completos: 400")
    void registraContrato_duracionInvalida_400() {
        when(inmuebleRepository.buscarParaContrato(10)).thenReturn(Optional.of(inmueble("DISPONIBLE")));
        when(repository.existsByInmueble_IdInmuebleAndEstado(10, "VIGENTE")).thenReturn(false);
        when(inquilinoRepository.findById(20)).thenReturn(Optional.of(inquilino("ACTIVO")));

        LocalDate inicio = LocalDate.of(2027, 1, 15);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.registraContrato(dto(inicio, inicio.plusMonths(3).plusDays(5), "1500.00")));

        assertEquals(HttpStatus.BAD_REQUEST, status(ex));
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("HU08 - Monto con más de 2 decimales o fecha fin anterior: 400 sin consultar la BD")
    void registraContrato_datosInvalidos_400() {
        LocalDate inicio = LocalDate.of(2027, 1, 15);

        ResponseStatusException monto = assertThrows(ResponseStatusException.class,
                () -> service.registraContrato(dto(inicio, inicio.plusMonths(6), "1500.123")));
        ResponseStatusException fechas = assertThrows(ResponseStatusException.class,
                () -> service.registraContrato(dto(inicio, inicio.minusDays(1), "1500.00")));

        assertEquals(HttpStatus.BAD_REQUEST, status(monto));
        assertEquals(HttpStatus.BAD_REQUEST, status(fechas));
        verify(inmuebleRepository, never()).buscarParaContrato(anyInt());
    }

    @Test
    @DisplayName("HU08 - Inquilino inactivo: 400")
    void registraContrato_inquilinoInactivo_400() {
        when(inmuebleRepository.buscarParaContrato(10)).thenReturn(Optional.of(inmueble("DISPONIBLE")));
        when(repository.existsByInmueble_IdInmuebleAndEstado(10, "VIGENTE")).thenReturn(false);
        when(inquilinoRepository.findById(20)).thenReturn(Optional.of(inquilino("INACTIVO")));

        LocalDate inicio = LocalDate.of(2027, 1, 15);
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.registraContrato(dto(inicio, inicio.plusMonths(6), "1500.00")));

        assertEquals(HttpStatus.BAD_REQUEST, status(ex));
    }

    // ---------- HU18: finalizar / rescindir contrato ----------

    private void prepararCierre(Contrato contrato, Inmueble inmueble) {
        when(repository.buscarIdInmueble(1)).thenReturn(Optional.of(10));
        when(inmuebleRepository.buscarParaContrato(10)).thenReturn(Optional.of(inmueble));
        when(repository.buscarParaCerrar(1)).thenReturn(Optional.of(contrato));
    }

    @Test
    @DisplayName("HU18 - Finalizar antes de la fecha fin: 409")
    void finalizar_antesDeFecha_409() {
        prepararCierre(contratoVigente(HOY.minusMonths(1), HOY.plusMonths(3)), inmueble("ALQUILADO"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.finalizarContrato(1));

        assertEquals(HttpStatus.CONFLICT, status(ex));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("HU18 - Finalizar un contrato vencido: FINALIZADO y el inmueble vuelve a DISPONIBLE")
    void finalizar_vencido_liberaInmueble() {
        Contrato contrato = contratoVigente(HOY.minusMonths(12), HOY.minusDays(1));
        Inmueble inmueble = inmueble("ALQUILADO");
        prepararCierre(contrato, inmueble);
        when(repository.existsByInmueble_IdInmuebleAndEstadoAndIdContratoNot(10, "VIGENTE", 1))
                .thenReturn(false);

        service.finalizarContrato(1);

        assertEquals("FINALIZADO", contrato.getEstado());
        assertEquals("DISPONIBLE", inmueble.getEstado());
        verify(repository).saveAndFlush(contrato);
        verify(inmuebleRepository).save(inmueble);
    }

    @Test
    @DisplayName("HU18 - Rescindir: cancela solo las cuotas futuras y libera el inmueble")
    void rescindir_cancelaCuotasFuturas() {
        Contrato contrato = contratoVigente(HOY.minusMonths(1), HOY.plusMonths(2));
        Inmueble inmueble = inmueble("ALQUILADO");
        prepararCierre(contrato, inmueble);
        Cuota pasada = cuota(100, HOY.minusMonths(1));
        Cuota futura1 = cuota(101, HOY.plusMonths(1));
        Cuota futura2 = cuota(102, HOY.plusMonths(2));
        when(cuotaRepository.buscarParaRescision(1)).thenReturn(List.of(pasada, futura1, futura2));
        when(pagoRepository.totalPagado(anyInt())).thenReturn(BigDecimal.ZERO);
        when(repository.existsByInmueble_IdInmuebleAndEstadoAndIdContratoNot(10, "VIGENTE", 1))
                .thenReturn(false);

        service.rescindirContrato(1);

        assertEquals("RESCINDIDO", contrato.getEstado());
        assertEquals("PENDIENTE", pasada.getEstado());
        assertEquals("CANCELADA", futura1.getEstado());
        assertEquals("CANCELADA", futura2.getEstado());
        assertEquals("DISPONIBLE", inmueble.getEstado());
    }

    @Test
    @DisplayName("HU18 - Rescindir con pagos adelantados en cuotas futuras: 409")
    void rescindir_conPagoAdelantado_409() {
        Contrato contrato = contratoVigente(HOY.minusMonths(1), HOY.plusMonths(2));
        prepararCierre(contrato, inmueble("ALQUILADO"));
        when(cuotaRepository.buscarParaRescision(1)).thenReturn(List.of(cuota(101, HOY.plusMonths(1))));
        when(pagoRepository.totalPagado(101)).thenReturn(new BigDecimal("500.00"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.rescindirContrato(1));

        assertEquals(HttpStatus.CONFLICT, status(ex));
        assertEquals("VIGENTE", contrato.getEstado());
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("HU18 - Cerrar un contrato que ya no está vigente: 409")
    void cerrar_noVigente_409() {
        Contrato contrato = contratoVigente(HOY.minusMonths(12), HOY.minusDays(1));
        contrato.setEstado("FINALIZADO");
        prepararCierre(contrato, inmueble("DISPONIBLE"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.finalizarContrato(1));

        assertEquals(HttpStatus.CONFLICT, status(ex));
    }

    @Test
    @DisplayName("HU18 - Contrato inexistente: 404")
    void cerrar_inexistente_404() {
        when(repository.buscarIdInmueble(99)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.rescindirContrato(99));

        assertEquals(HttpStatus.NOT_FOUND, status(ex));
        verify(cuotaRepository, never()).buscarParaRescision(anyInt());
        verify(inmuebleRepository, never()).save(any());
        verify(repository, never()).existsByInmueble_IdInmuebleAndEstado(anyInt(), anyString());
    }
}

package com.empresa.serviceimpl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.empresa.dto.PagoRegistroDto;
import com.empresa.entity.Cuota;
import com.empresa.entity.Pago;
import com.empresa.repository.CuotaRepository;
import com.empresa.repository.PagoRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Pruebas unitarias del bloque 3 (pagos):
 * HU09 registrar pago de cuota, HU19 anular pago.
 */
@ExtendWith(MockitoExtension.class)
class PagoServiceImplTest {

    private static final LocalDate HOY = LocalDate.now(ZoneId.of("America/Lima"));

    @Mock private PagoRepository repository;
    @Mock private CuotaRepository cuotaRepository;

    @InjectMocks private PagoServiceImpl service;

    private Cuota cuota(String estado, LocalDate vencimiento) {
        Cuota cuota = new Cuota();
        cuota.setIdCuota(5);
        cuota.setMonto(new BigDecimal("1500.00"));
        cuota.setFechaVencimiento(vencimiento);
        cuota.setEstado(estado);
        return cuota;
    }

    private PagoRegistroDto dto(String monto, String metodo) {
        PagoRegistroDto dto = new PagoRegistroDto();
        dto.setIdCuota(5);
        dto.setMonto(new BigDecimal(monto));
        dto.setMetodoPago(metodo);
        return dto;
    }

    private static HttpStatus status(ResponseStatusException ex) {
        return HttpStatus.valueOf(ex.getStatusCode().value());
    }

    // ---------- HU09: registrar pago ----------

    @Test
    @DisplayName("HU09 - Pago parcial de una cuota futura: REGISTRADO y la cuota pasa a PARCIAL")
    void registraPago_parcial() {
        Cuota cuota = cuota("PENDIENTE", HOY.plusDays(10));
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota));
        when(repository.totalPagado(5)).thenReturn(BigDecimal.ZERO);
        when(repository.save(any(Pago.class))).thenAnswer(inv -> inv.getArgument(0));

        Pago pago = service.registraPago(dto("500.00", " yape "));

        assertEquals("REGISTRADO", pago.getEstado());
        assertEquals("YAPE", pago.getMetodoPago());
        assertNotNull(pago.getFechaPago());
        assertEquals("PARCIAL", cuota.getEstado());
        verify(cuotaRepository).save(cuota);
    }

    @Test
    @DisplayName("HU09 - Pago que completa el saldo: la cuota pasa a PAGADA")
    void registraPago_completaSaldo() {
        Cuota cuota = cuota("PARCIAL", HOY.plusDays(10));
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota));
        when(repository.totalPagado(5)).thenReturn(new BigDecimal("500.00"));
        when(repository.save(any(Pago.class))).thenAnswer(inv -> inv.getArgument(0));

        service.registraPago(dto("1000.00", "EFECTIVO"));

        assertEquals("PAGADA", cuota.getEstado());
    }

    @Test
    @DisplayName("HU09 - Pago parcial de una cuota ya vencida: queda VENCIDA")
    void registraPago_parcialVencida() {
        Cuota cuota = cuota("VENCIDA", HOY.minusDays(5));
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota));
        when(repository.totalPagado(5)).thenReturn(BigDecimal.ZERO);
        when(repository.save(any(Pago.class))).thenAnswer(inv -> inv.getArgument(0));

        service.registraPago(dto("200.00", "TRANSFERENCIA"));

        assertEquals("VENCIDA", cuota.getEstado());
    }

    @Test
    @DisplayName("HU09 - Pago mayor al saldo pendiente: 400")
    void registraPago_superaSaldo_400() {
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota("PARCIAL", HOY.plusDays(10))));
        when(repository.totalPagado(5)).thenReturn(new BigDecimal("1000.00"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.registraPago(dto("600.00", "EFECTIVO")));

        assertEquals(HttpStatus.BAD_REQUEST, status(ex));
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("HU09 - Cuota ya pagada: 409")
    void registraPago_cuotaPagada_409() {
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota("PAGADA", HOY.plusDays(10))));
        when(repository.totalPagado(5)).thenReturn(new BigDecimal("1500.00"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.registraPago(dto("100.00", "EFECTIVO")));

        assertEquals(HttpStatus.CONFLICT, status(ex));
    }

    @Test
    @DisplayName("HU09 - Cuota cancelada por rescisión: 409")
    void registraPago_cuotaCancelada_409() {
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota("CANCELADA", HOY.plusDays(10))));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.registraPago(dto("100.00", "EFECTIVO")));

        assertEquals(HttpStatus.CONFLICT, status(ex));
        verify(repository, never()).save(any());
    }

    @Test
    @DisplayName("HU09 - Monto inválido o sin método de pago: 400 sin consultar la BD")
    void registraPago_datosInvalidos_400() {
        ResponseStatusException monto = assertThrows(ResponseStatusException.class,
                () -> service.registraPago(dto("-10.00", "EFECTIVO")));
        ResponseStatusException metodo = assertThrows(ResponseStatusException.class,
                () -> service.registraPago(dto("100.00", "   ")));

        assertEquals(HttpStatus.BAD_REQUEST, status(monto));
        assertEquals(HttpStatus.BAD_REQUEST, status(metodo));
        verify(cuotaRepository, never()).buscarParaPago(any());
    }

    @Test
    @DisplayName("HU09 - Cuota inexistente: 404")
    void registraPago_cuotaInexistente_404() {
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.registraPago(dto("100.00", "EFECTIVO")));

        assertEquals(HttpStatus.NOT_FOUND, status(ex));
    }

    // ---------- HU19: anular pago ----------

    private Pago pago(String estado) {
        Pago pago = new Pago();
        pago.setIdPago(7);
        pago.setMonto(new BigDecimal("1500.00"));
        pago.setEstado(estado);
        return pago;
    }

    @Test
    @DisplayName("HU19 - Anular el único pago: ANULADO y la cuota vuelve a PENDIENTE")
    void anularPago_recalculaCuota() {
        Cuota cuota = cuota("PAGADA", HOY.plusDays(10));
        Pago pago = pago("REGISTRADO");
        when(repository.buscarIdCuota(7)).thenReturn(Optional.of(5));
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota));
        when(repository.buscarParaAnular(7)).thenReturn(Optional.of(pago));
        when(repository.totalPagado(5)).thenReturn(BigDecimal.ZERO);

        service.anularPago(7);

        assertEquals("ANULADO", pago.getEstado());
        assertEquals("PENDIENTE", cuota.getEstado());
        verify(repository).saveAndFlush(pago);
        verify(cuotaRepository).save(cuota);
    }

    @Test
    @DisplayName("HU19 - Anular un pago con otros pagos vigentes: la cuota queda PARCIAL")
    void anularPago_quedaParcial() {
        Cuota cuota = cuota("PAGADA", HOY.plusDays(10));
        when(repository.buscarIdCuota(7)).thenReturn(Optional.of(5));
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota));
        when(repository.buscarParaAnular(7)).thenReturn(Optional.of(pago("REGISTRADO")));
        when(repository.totalPagado(5)).thenReturn(new BigDecimal("700.00"));

        service.anularPago(7);

        assertEquals("PARCIAL", cuota.getEstado());
    }

    @Test
    @DisplayName("HU19 - Anular un pago ya anulado: 409")
    void anularPago_yaAnulado_409() {
        when(repository.buscarIdCuota(7)).thenReturn(Optional.of(5));
        when(cuotaRepository.buscarParaPago(5)).thenReturn(Optional.of(cuota("PENDIENTE", HOY.plusDays(10))));
        when(repository.buscarParaAnular(7)).thenReturn(Optional.of(pago("ANULADO")));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.anularPago(7));

        assertEquals(HttpStatus.CONFLICT, status(ex));
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    @DisplayName("HU19 - Pago inexistente: 404")
    void anularPago_inexistente_404() {
        when(repository.buscarIdCuota(99)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.anularPago(99));

        assertEquals(HttpStatus.NOT_FOUND, status(ex));
    }
}

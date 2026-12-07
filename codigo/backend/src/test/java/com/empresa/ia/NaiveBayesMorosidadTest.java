package com.empresa.ia;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.empresa.ia.NaiveBayesMorosidad.Muestra;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** HU32 - Pruebas del clasificador Naive Bayes de morosidad. */
class NaiveBayesMorosidadTest {

    private static Map<String, String> f(String historial, String ultima, String monto) {
        return Map.of("historial", historial, "ultimaCuota", ultima, "monto", monto);
    }

    @Test
    @DisplayName("HU32 - Sin datos de entrenamiento la probabilidad es 50 %")
    void sinDatos_probabilidadNeutra() {
        NaiveBayesMorosidad modelo = new NaiveBayesMorosidad();
        modelo.entrenar(List.of());

        assertEquals(0.5, modelo.probabilidadMorosidad(f("PUNTUAL", "A_TIEMPO", "BAJO")), 1e-9);
    }

    @Test
    @DisplayName("HU32 - Aprende que los atrasos frecuentes predicen morosidad")
    void aprendePatron() {
        List<Muestra> muestras = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            muestras.add(new Muestra(f("ATRASOS_FRECUENTES", "ATRASADA", "MEDIO"), true));
            muestras.add(new Muestra(f("PUNTUAL", "A_TIEMPO", "MEDIO"), false));
        }
        NaiveBayesMorosidad modelo = new NaiveBayesMorosidad();
        modelo.entrenar(muestras);

        double riesgoso = modelo.probabilidadMorosidad(f("ATRASOS_FRECUENTES", "ATRASADA", "MEDIO"));
        double puntual = modelo.probabilidadMorosidad(f("PUNTUAL", "A_TIEMPO", "MEDIO"));

        assertTrue(riesgoso > 0.9, "riesgoso = " + riesgoso);
        assertTrue(puntual < 0.1, "puntual = " + puntual);
        assertEquals(40, modelo.getTotalMuestras());
        assertEquals(20, modelo.getMuestras(NaiveBayesMorosidad.MOROSA));
    }

    @Test
    @DisplayName("HU32 - Una combinación nunca vista no da 0 ni 1 (suavizado de Laplace)")
    void suavizadoLaplace() {
        NaiveBayesMorosidad modelo = new NaiveBayesMorosidad();
        modelo.entrenar(List.of(
                new Muestra(f("PUNTUAL", "A_TIEMPO", "BAJO"), false),
                new Muestra(f("ALGUN_ATRASO", "ATRASADA", "BAJO"), true)));

        double p = modelo.probabilidadMorosidad(f("SIN_HISTORIAL", "SIN_HISTORIAL", "ALTO"));

        assertTrue(p > 0 && p < 1);
    }

    @Test
    @DisplayName("HU32 - Niveles: BAJO < 35 %, MEDIO < 65 %, ALTO desde 65 %")
    void niveles() {
        assertEquals("BAJO", NaiveBayesMorosidad.nivel(0.10));
        assertEquals("MEDIO", NaiveBayesMorosidad.nivel(0.35));
        assertEquals("MEDIO", NaiveBayesMorosidad.nivel(0.64));
        assertEquals("ALTO", NaiveBayesMorosidad.nivel(0.65));
    }
}

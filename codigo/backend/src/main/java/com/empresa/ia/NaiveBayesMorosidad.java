package com.empresa.ia;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * HU32 - Clasificador Naive Bayes de morosidad.
 *
 * Aprende de las cuotas ya vencidas: para cada una conoce sus características
 * (historial del inquilino, cómo pagó la cuota anterior, monto) y si terminó
 * pagándose a tiempo o no. Con eso estima P(MOROSA | características) para la
 * próxima cuota de un contrato vigente.
 *
 * Usa suavizado de Laplace para que una combinación no vista no dé probabilidad 0.
 */
public class NaiveBayesMorosidad {

    public static final String MOROSA = "MOROSA";
    public static final String PUNTUAL = "PUNTUAL";

    /** Valores posibles de cada característica (necesarios para el suavizado). */
    public static final Map<String, List<String>> VALORES = Map.of(
            "historial", List.of("SIN_HISTORIAL", "PUNTUAL", "ALGUN_ATRASO", "ATRASOS_FRECUENTES"),
            "ultimaCuota", List.of("SIN_HISTORIAL", "A_TIEMPO", "ATRASADA"),
            "monto", List.of("BAJO", "MEDIO", "ALTO"));

    /** Una cuota vencida usada para entrenar. */
    public record Muestra(Map<String, String> caracteristicas, boolean morosa) { }

    private final Map<String, Integer> totalPorClase = new HashMap<>();
    private final Map<String, Integer> conteos = new HashMap<>();
    private int total;

    public void entrenar(List<Muestra> muestras) {
        totalPorClase.clear();
        conteos.clear();
        total = 0;
        for (Muestra m : muestras) {
            String clase = m.morosa() ? MOROSA : PUNTUAL;
            totalPorClase.merge(clase, 1, Integer::sum);
            m.caracteristicas().forEach((k, v) -> conteos.merge(clase + "|" + k + "|" + v, 1, Integer::sum));
            total++;
        }
    }

    public int getTotalMuestras() {
        return total;
    }

    public int getMuestras(String clase) {
        return totalPorClase.getOrDefault(clase, 0);
    }

    /** Probabilidad (0 a 1) de que la próxima cuota no se pague a tiempo. */
    public double probabilidadMorosidad(Map<String, String> caracteristicas) {
        double logMorosa = logPosterior(MOROSA, caracteristicas);
        double logPuntual = logPosterior(PUNTUAL, caracteristicas);
        double max = Math.max(logMorosa, logPuntual);
        double pm = Math.exp(logMorosa - max);
        double pp = Math.exp(logPuntual - max);
        return pm / (pm + pp);
    }

    private double logPosterior(String clase, Map<String, String> caracteristicas) {
        int nClase = totalPorClase.getOrDefault(clase, 0);
        // P(clase) con Laplace: sin datos ambas clases valen 0.5
        double log = Math.log((nClase + 1.0) / (total + 2.0));
        for (Map.Entry<String, String> e : caracteristicas.entrySet()) {
            int valores = VALORES.getOrDefault(e.getKey(), List.of()).size();
            int n = conteos.getOrDefault(clase + "|" + e.getKey() + "|" + e.getValue(), 0);
            log += Math.log((n + 1.0) / (nClase + Math.max(valores, 1)));
        }
        return log;
    }

    /** BAJO menor a 35 %, MEDIO hasta 65 %, ALTO desde 65 %. */
    public static String nivel(double probabilidad) {
        if (probabilidad < 0.35) {
            return "BAJO";
        }
        return probabilidad < 0.65 ? "MEDIO" : "ALTO";
    }
}

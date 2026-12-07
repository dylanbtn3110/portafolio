package com.empresa.dto;

import java.math.BigDecimal;
import java.util.Map;

/** HU32 - Riesgo de morosidad estimado para un contrato vigente. */
public record RiesgoMorosidadDto(
        int idContrato,
        String inquilino,
        String inmueble,
        BigDecimal montoMensual,
        double probabilidad,
        String nivel,
        Map<String, String> factores,
        String recomendacion) {
}

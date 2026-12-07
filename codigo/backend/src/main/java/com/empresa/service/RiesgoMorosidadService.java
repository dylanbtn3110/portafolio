package com.empresa.service;

import com.empresa.dto.RiesgoMorosidadDto;
import java.util.Map;

public interface RiesgoMorosidadService {

    /** Modelo entrenado y riesgo de todos los contratos vigentes (mayor riesgo primero). */
    Map<String, Object> evaluarContratosVigentes();

    /** Riesgo de un contrato vigente. */
    RiesgoMorosidadDto evaluarContrato(int idContrato);
}

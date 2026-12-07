package com.empresa.controller;

import com.empresa.dto.RiesgoMorosidadDto;
import com.empresa.service.RiesgoMorosidadService;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** HU32 - Predicción de riesgo de morosidad con Naive Bayes. */
@RestController
@RequestMapping("/api/ia")
public class IaController {

    @Autowired
    private RiesgoMorosidadService service;

    @GetMapping("/riesgoMorosidad")
    public Map<String, Object> riesgoContratosVigentes() {

        return service.evaluarContratosVigentes();

    }

    @GetMapping("/riesgoMorosidad/{idContrato}")
    public RiesgoMorosidadDto riesgoContrato(@PathVariable int idContrato) {

        return service.evaluarContrato(idContrato);

    }
}

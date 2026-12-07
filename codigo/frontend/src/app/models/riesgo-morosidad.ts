// HU32 - Respuesta de la IA de riesgo de morosidad (GET /api/ia/riesgoMorosidad)

export interface RiesgoContrato {
  idContrato: number;
  inquilino: string;
  inmueble: string;
  montoMensual: number;
  probabilidad: number;          // porcentaje 0 - 100
  nivel: 'BAJO' | 'MEDIO' | 'ALTO';
  factores: Record<string, string>;
  recomendacion: string;
}

export interface ModeloRiesgo {
  algoritmo: string;
  cuotasEntrenamiento: number;
  cuotasMorosas: number;
  cuotasPuntuales: number;
  fechaEvaluacion: string;
}

export interface RiesgoMorosidad {
  modelo: ModeloRiesgo;
  contratos: RiesgoContrato[];
}

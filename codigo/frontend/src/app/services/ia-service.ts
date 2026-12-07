import { HttpClient } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable } from 'rxjs';
import { AppSettings } from '../app.settings';
import { RiesgoContrato, RiesgoMorosidad } from '../models/riesgo-morosidad';

// HU32 - IA de riesgo de morosidad
@Injectable({
  providedIn: 'root',
})
export class IaService {

  constructor(private http: HttpClient) {}

  riesgoContratosVigentes(): Observable<RiesgoMorosidad> {
    return this.http.get<RiesgoMorosidad>(
      AppSettings.API_ENDPOINT + '/ia/riesgoMorosidad'
    );
  }

  riesgoContrato(idContrato: number): Observable<RiesgoContrato> {
    return this.http.get<RiesgoContrato>(
      AppSettings.API_ENDPOINT + '/ia/riesgoMorosidad/' + idContrato
    );
  }
}

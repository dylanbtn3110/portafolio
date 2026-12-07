import { Component, OnInit, AfterViewInit, ViewChild, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';

import { MatFormFieldModule } from '@angular/material/form-field';
import { MatInputModule } from '@angular/material/input';
import { MatSelectModule } from '@angular/material/select';
import { MatButtonModule } from '@angular/material/button';
import { MatIconModule } from '@angular/material/icon';
import { MatCardModule } from '@angular/material/card';
import { MatTableModule, MatTableDataSource } from '@angular/material/table';
import { MatPaginatorModule, MatPaginator } from '@angular/material/paginator';
import { MatSortModule, MatSort } from '@angular/material/sort';
import { MatProgressBarModule } from '@angular/material/progress-bar';
import { MatTooltipModule } from '@angular/material/tooltip';

import { MenuComponent } from '../../menu/menu.component';
import { ModeloRiesgo, RiesgoContrato } from '../../models/riesgo-morosidad';
import { IaService } from '../../services/ia-service';

import { finalize } from 'rxjs';
import Swal from 'sweetalert2';

// HU32 - Pantalla de riesgo de morosidad (Naive Bayes)
@Component({
  selector: 'app-riesgo-morosidad',
  imports: [
    CommonModule,
    FormsModule,
    MatFormFieldModule,
    MatInputModule,
    MatSelectModule,
    MatButtonModule,
    MatIconModule,
    MatCardModule,
    MatTableModule,
    MatPaginatorModule,
    MatSortModule,
    MatProgressBarModule,
    MatTooltipModule,
    MenuComponent
  ],
  templateUrl: './riesgo-morosidad.html',
  styleUrl: './riesgo-morosidad.css'
})
export class RiesgoMorosidad implements OnInit, AfterViewInit {

  cargando = signal(false);

  modelo: ModeloRiesgo | null = null;
  todos: RiesgoContrato[] = [];
  nivel = '';
  textoFiltro = '';

  dataSource = new MatTableDataSource<RiesgoContrato>([]);

  displayedColumns = ['idContrato', 'inquilino', 'inmueble', 'montoMensual',
                      'probabilidad', 'nivel', 'factores', 'recomendacion'];

  @ViewChild(MatPaginator) paginator!: MatPaginator;
  @ViewChild(MatSort) sort!: MatSort;

  private readonly textos: Record<string, string> = {
    SIN_HISTORIAL: 'Sin historial',
    PUNTUAL: 'Puntual',
    ALGUN_ATRASO: 'Algún atraso',
    ATRASOS_FRECUENTES: 'Atrasos frecuentes',
    A_TIEMPO: 'A tiempo',
    ATRASADA: 'Atrasada',
    BAJO: 'Bajo',
    MEDIO: 'Medio',
    ALTO: 'Alto'
  };

  constructor(private service: IaService) {}

  ngOnInit(): void {
    this.dataSource.filterPredicate = (obj, filtro) =>
      JSON.stringify(obj).toLowerCase().includes(filtro);
    this.evaluar();
  }

  ngAfterViewInit(): void {
    this.dataSource.paginator = this.paginator;
    this.dataSource.sort = this.sort;
  }

  evaluar(): void {
    if (this.cargando()) return;
    this.cargando.set(true);

    this.service.riesgoContratosVigentes()
      .pipe(finalize(() => this.cargando.set(false)))
      .subscribe({
        next: data => {
          this.modelo = data.modelo;
          this.todos = data.contratos;
          this.aplicarNivel();
        },
        error: () => Swal.fire(
          'Error',
          'No se pudo calcular el riesgo de morosidad',
          'error'
        )
      });
  }

  aplicarNivel(): void {
    this.dataSource.data = this.nivel
      ? this.todos.filter(c => c.nivel === this.nivel)
      : this.todos;
    this.dataSource.paginator?.firstPage();
  }

  aplicarFiltroRapido(): void {
    this.dataSource.filter = this.textoFiltro.trim().toLowerCase();
    this.dataSource.paginator?.firstPage();
  }

  contar(nivel: string): number {
    return this.todos.filter(c => c.nivel === nivel).length;
  }

  texto(valor: string): string {
    return this.textos[valor] ?? valor;
  }

  titulo(columna: string): string {
    const titulos: Record<string, string> = {
      idContrato: 'Contrato',
      inquilino: 'Inquilino',
      inmueble: 'Inmueble',
      montoMensual: 'Monto',
      probabilidad: 'Riesgo',
      nivel: 'Nivel',
      factores: 'Factores',
      recomendacion: 'Recomendación'
    };
    return titulos[columna] ?? columna;
  }
}

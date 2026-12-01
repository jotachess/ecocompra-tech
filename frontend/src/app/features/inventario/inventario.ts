import { Component, OnInit, computed, inject, signal } from '@angular/core';
import { CurrencyPipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpErrorResponse } from '@angular/common/http';
import { Subscription, forkJoin, finalize } from 'rxjs';
import { InventarioService } from '../../core/services/inventario.service';
import { apiError } from '../../core/http-error';
import { EstadoStock, ProductoInventario, ResumenInventario } from '../../core/models';

/** Actividad 07: vista del servicio independiente de inventario. */
@Component({
  selector: 'app-inventario',
  imports: [CurrencyPipe, FormsModule],
  templateUrl: './inventario.html',
})
export class Inventario implements OnInit {
  private inventario = inject(InventarioService);
  private consulta?: Subscription;

  umbral = signal(5);
  soloAlertas = signal(false);
  resumen = signal<ResumenInventario | null>(null);
  productos = signal<ProductoInventario[]>([]);
  loading = signal(false);
  error = signal('');
  visibles = computed(() =>
    this.soloAlertas() ? this.productos().filter((p) => p.estado !== 'DISPONIBLE') : this.productos(),
  );

  ngOnInit() {
    this.cargar();
  }

  umbralValido() {
    const u = this.umbral();
    return Number.isInteger(u) && u >= 0 && u <= 1000;
  }

  cargar() {
    if (!this.umbralValido()) {
      this.error.set('El umbral debe ser un número entero entre 0 y 1000.');
      return;
    }
    this.consulta?.unsubscribe();
    this.error.set('');
    this.loading.set(true);
    const umbral = this.umbral();
    this.consulta = forkJoin({ r: this.inventario.resumen(umbral), p: this.inventario.productos(umbral) })
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe({
        next: ({ r, p }) => {
          this.resumen.set(r);
          this.productos.set(p);
        },
        error: (e: HttpErrorResponse) => {
          this.resumen.set(null);
          this.productos.set([]);
          this.error.set(apiError(e));
        },
      });
  }

  etiqueta(estado: EstadoStock) {
    return estado === 'SIN_STOCK' ? 'Sin stock' : estado === 'BAJO_STOCK' ? 'Stock bajo' : 'Disponible';
  }
}

import { Injectable, inject } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { API_URL, ProductoInventario, ResumenInventario } from '../models';

/** Consultas al servicio independiente de inventario a través del backend principal (Actividad 07). */
@Injectable({ providedIn: 'root' })
export class InventarioService {
  private readonly http = inject(HttpClient);
  private readonly url = `${API_URL}/inventario`;

  private params(umbral: number) {
    return new HttpParams().set('umbral', umbral);
  }
  resumen(umbral: number) {
    return this.http.get<ResumenInventario>(`${this.url}/resumen`, { params: this.params(umbral) });
  }
  productos(umbral: number) {
    return this.http.get<ProductoInventario[]>(`${this.url}/productos`, { params: this.params(umbral) });
  }
  alertas(umbral: number) {
    return this.http.get<ProductoInventario[]>(`${this.url}/alertas`, { params: this.params(umbral) });
  }
}

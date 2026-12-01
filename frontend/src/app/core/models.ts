export interface Categoria {
  idCategoria: number;
  nombre: string;
  descripcion?: string;
}
export interface Producto {
  idProducto: number;
  nombre: string;
  descripcion?: string;
  precio: number;
  stock: number;
  categoria: Categoria;
  reparabilidad?: string;
  consumoKwh?: number | null;
  condicionesConsumo?: string;
  vidaUtilAnios?: number | null;
  fuenteTecnica?: string;
}
export interface Cliente {
  idCliente: number;
  nombre: string;
  correo?: string | null;
  telefono?: string | null;
}
export interface Detalle {
  idDetalle: number;
  producto: Producto;
  cantidad: number;
  precioUnitario: number;
}
export interface Venta {
  idVenta: number;
  cliente: Cliente;
  fecha: string;
  detalles: Detalle[];
}
export interface Sesion {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  username: string;
  roles: string[];
}
// Actividad 07: la URL de la API se toma de public/config.js para poder cambiarla al desplegar
// (por ejemplo, en Tomcat) sin volver a compilar. Si no existe, se usa el backend local.
export const API_URL: string = (
  (globalThis as { ECOCOMPRA_API_URL?: string }).ECOCOMPRA_API_URL || 'http://localhost:8080/api'
).replace(/\/+$/, '');

export interface ProductoRequest {
  nombre: string;
  idCategoria: number;
  precio: number;
  stock: number;
  descripcion?: string | null;
  reparabilidad?: string | null;
  consumoKwh?: number | null;
  condicionesConsumo?: string | null;
  vidaUtilAnios?: number | null;
  fuenteTecnica?: string | null;
}
export interface ClienteRequest {
  nombre: string;
  correo?: string | null;
  telefono?: string | null;
}
export interface VentaRequest {
  idCliente: number;
  detalles: { idProducto: number; cantidad: number; precioUnitario?: number | null }[];
}

export type RolUsuario = 'ADMIN' | 'VENDEDOR';
export interface Usuario { id: number; username: string; rol: RolUsuario; activo: boolean; }
export interface UsuarioCreate { username: string; password: string; rol: RolUsuario; }
export interface UsuarioUpdate { rol: RolUsuario; activo: boolean; }

export interface Pagina<T> {
  content: T[]; number: number; size: number; totalElements: number;
  totalPages: number; first: boolean; last: boolean;
}

export type EstadoStock = 'SIN_STOCK' | 'BAJO_STOCK' | 'DISPONIBLE';
export interface ProductoInventario {
  idProducto: number; nombre: string; categoria: string; stock: number; precio: number; estado: EstadoStock;
}
export interface ResumenInventario {
  totalProductos: number; unidadesTotales: number; sinStock: number; bajoStock: number;
  umbral: number; valorInventario: number; generadoEn: string;
}

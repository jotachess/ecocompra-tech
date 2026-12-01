package com.ecocompra.inventario.api;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;

/** Contratos JSON publicados por el servicio de inventario. */
public final class InventarioDtos {
    private InventarioDtos() {}

    public enum EstadoStock { SIN_STOCK, BAJO_STOCK, DISPONIBLE }

    public record ProductoInventario(long idProducto, String nombre, String categoria, int stock,
                                     BigDecimal precio, EstadoStock estado) {}

    public record ResumenInventario(long totalProductos, long unidadesTotales, long sinStock, long bajoStock,
                                    int umbral, BigDecimal valorInventario,
                                    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime generadoEn) {}

    public record EstadoServicio(String servicio, String estado, String version) {}

    public record ErrorRespuesta(@JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime timestamp,
                                 int status, String error, String mensaje, String ruta) {}
}

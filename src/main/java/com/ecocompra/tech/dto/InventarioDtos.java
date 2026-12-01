package com.ecocompra.tech.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Contratos que el backend principal recibe del servicio independiente de inventario. */
public final class InventarioDtos {
    private InventarioDtos() {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ProductoInventario(long idProducto, String nombre, String categoria, int stock,
                                     BigDecimal precio, String estado) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ResumenInventario(long totalProductos, long unidadesTotales, long sinStock, long bajoStock,
                                    int umbral, BigDecimal valorInventario,
                                    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") LocalDateTime generadoEn) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record EstadoServicio(String servicio, String estado, String version) {}
}

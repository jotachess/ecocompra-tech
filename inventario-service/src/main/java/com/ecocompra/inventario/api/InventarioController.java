package com.ecocompra.inventario.api;

import java.util.List;
import org.springframework.web.bind.annotation.*;
import com.ecocompra.inventario.api.InventarioDtos.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/inventario")
@Tag(name = "Inventario", description = "Consultas de stock de solo lectura")
public class InventarioController {

    private final InventarioService inventario;

    public InventarioController(InventarioService inventario) {
        this.inventario = inventario;
    }

    @GetMapping("/estado")
    @SecurityRequirements
    @Operation(summary = "Comprobar que el servicio está activo (público)")
    public EstadoServicio estado() {
        return new EstadoServicio("inventario-service", "UP", "Actividad 07");
    }

    @GetMapping("/resumen")
    @Operation(summary = "Totales de inventario: productos, unidades, sin stock, stock bajo y valor")
    public ResumenInventario resumen(@Parameter(description = "Stock máximo considerado bajo (0 a 1000; por defecto 5)")
                                     @RequestParam(required = false) Integer umbral) {
        return inventario.resumen(umbral);
    }

    @GetMapping("/productos")
    @Operation(summary = "Stock de todos los productos, ordenado de menor a mayor")
    public List<ProductoInventario> productos(@RequestParam(required = false) Integer umbral) {
        return inventario.productos(umbral);
    }

    @GetMapping("/productos/{idProducto}")
    @Operation(summary = "Stock y estado de un producto")
    public ProductoInventario producto(@PathVariable long idProducto, @RequestParam(required = false) Integer umbral) {
        return inventario.producto(idProducto, umbral);
    }

    @GetMapping("/alertas")
    @Operation(summary = "Productos sin stock o con stock menor o igual al umbral")
    public List<ProductoInventario> alertas(@RequestParam(required = false) Integer umbral) {
        return inventario.alertas(umbral);
    }
}

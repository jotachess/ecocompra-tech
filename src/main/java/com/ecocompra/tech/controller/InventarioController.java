package com.ecocompra.tech.controller;

import java.util.List;
import org.springframework.web.bind.annotation.*;
import com.ecocompra.tech.dto.InventarioDtos.*;
import com.ecocompra.tech.integracion.InventarioClient;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Punto de acceso del sistema principal al servicio independiente de inventario.
 * Angular consulta estas rutas; el backend reenvía la consulta (con el mismo JWT) a inventario-service.
 */
@RestController
@RequestMapping("/api/inventario")
@Tag(name = "Inventario (servicio independiente)", description = "Consultas delegadas a inventario-service")
public class InventarioController {

    private final InventarioClient inventario;

    public InventarioController(InventarioClient inventario) {
        this.inventario = inventario;
    }

    @GetMapping("/estado")
    @Operation(summary = "Comprobar la comunicación con inventario-service")
    public EstadoServicio estado() {
        return inventario.estado();
    }

    @GetMapping("/resumen")
    @Operation(summary = "Resumen de stock calculado por inventario-service")
    public ResumenInventario resumen(@RequestParam(required = false) Integer umbral) {
        return inventario.resumen(umbral);
    }

    @GetMapping("/productos")
    @Operation(summary = "Stock y estado de cada producto")
    public List<ProductoInventario> productos(@RequestParam(required = false) Integer umbral) {
        return inventario.productos(umbral);
    }

    @GetMapping("/productos/{idProducto}")
    @Operation(summary = "Stock y estado de un producto")
    public ProductoInventario producto(@PathVariable long idProducto, @RequestParam(required = false) Integer umbral) {
        return inventario.producto(idProducto, umbral);
    }

    @GetMapping("/alertas")
    @Operation(summary = "Productos sin stock o con stock bajo")
    public List<ProductoInventario> alertas(@RequestParam(required = false) Integer umbral) {
        return inventario.alertas(umbral);
    }
}

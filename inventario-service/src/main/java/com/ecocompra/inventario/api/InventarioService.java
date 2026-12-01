package com.ecocompra.inventario.api;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.ecocompra.inventario.api.InventarioDtos.*;
import com.ecocompra.inventario.datos.InventarioRepository;
import com.ecocompra.inventario.datos.InventarioRepository.FilaProducto;

@Service
public class InventarioService {

    public static final int UMBRAL_MAXIMO = 1000;

    private final InventarioRepository repositorio;
    private final int umbralPorDefecto;

    public InventarioService(InventarioRepository repositorio,
                             @Value("${inventario.umbral-por-defecto:5}") int umbralPorDefecto) {
        this.repositorio = repositorio;
        this.umbralPorDefecto = umbralPorDefecto;
    }

    public int umbral(Integer solicitado) {
        int valor = solicitado == null ? umbralPorDefecto : solicitado;
        if (valor < 0 || valor > UMBRAL_MAXIMO) {
            throw new IllegalArgumentException("El umbral debe estar entre 0 y " + UMBRAL_MAXIMO + ".");
        }
        return valor;
    }

    public ResumenInventario resumen(Integer umbralSolicitado) {
        int umbral = umbral(umbralSolicitado);
        var t = repositorio.totales(umbral);
        return new ResumenInventario(t.totalProductos(), t.unidadesTotales(), t.sinStock(), t.bajoStock(),
                umbral, t.valorInventario(), LocalDateTime.now());
    }

    public List<ProductoInventario> productos(Integer umbralSolicitado) {
        int umbral = umbral(umbralSolicitado);
        return repositorio.listar().stream().map(f -> convertir(f, umbral)).toList();
    }

    public List<ProductoInventario> alertas(Integer umbralSolicitado) {
        int umbral = umbral(umbralSolicitado);
        return repositorio.conStockHasta(umbral).stream().map(f -> convertir(f, umbral)).toList();
    }

    public ProductoInventario producto(long idProducto, Integer umbralSolicitado) {
        int umbral = umbral(umbralSolicitado);
        if (idProducto < 1) {
            throw new IllegalArgumentException("El identificador del producto debe ser positivo.");
        }
        return repositorio.buscar(idProducto).map(f -> convertir(f, umbral))
                .orElseThrow(() -> new ProductoNoEncontradoException(idProducto));
    }

    static EstadoStock estado(int stock, int umbral) {
        if (stock <= 0) return EstadoStock.SIN_STOCK;
        if (stock <= umbral) return EstadoStock.BAJO_STOCK;
        return EstadoStock.DISPONIBLE;
    }

    private ProductoInventario convertir(FilaProducto f, int umbral) {
        return new ProductoInventario(f.idProducto(), f.nombre(), f.categoria(), f.stock(), f.precio(),
                estado(f.stock(), umbral));
    }

    public static class ProductoNoEncontradoException extends RuntimeException {
        public ProductoNoEncontradoException(long id) {
            super("No existe un producto con id " + id + ".");
        }
    }
}

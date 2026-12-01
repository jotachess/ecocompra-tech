package com.ecocompra.inventario.datos;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * Acceso de solo lectura a las tablas producto y categoria mediante consultas SQL nativas
 * con parámetros enlazados. El servicio nunca inserta, modifica ni elimina datos.
 */
@Repository
public class InventarioRepository {

    private static final String BASE = """
            SELECT p.id_producto, p.nombre, c.nombre AS categoria, p.stock, p.precio
            FROM producto p
            JOIN categoria c ON c.id_categoria = p.id_categoria
            """;

    private final NamedParameterJdbcTemplate jdbc;

    public InventarioRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record FilaProducto(long idProducto, String nombre, String categoria, int stock, BigDecimal precio) {}

    public record Totales(long totalProductos, long unidadesTotales, long sinStock, long bajoStock, BigDecimal valorInventario) {}

    public List<FilaProducto> listar() {
        return jdbc.query(BASE + " ORDER BY p.stock ASC, p.nombre ASC, p.id_producto ASC", Map.of(), this::fila);
    }

    public List<FilaProducto> conStockHasta(int umbral) {
        return jdbc.query(BASE + " WHERE p.stock <= :umbral ORDER BY p.stock ASC, p.nombre ASC, p.id_producto ASC",
                Map.of("umbral", umbral), this::fila);
    }

    public Optional<FilaProducto> buscar(long idProducto) {
        return jdbc.query(BASE + " WHERE p.id_producto = :id", Map.of("id", idProducto), this::fila)
                .stream().findFirst();
    }

    public Totales totales(int umbral) {
        String sql = """
                SELECT COUNT(*) AS total,
                       COALESCE(SUM(stock), 0) AS unidades,
                       COALESCE(SUM(CASE WHEN stock = 0 THEN 1 ELSE 0 END), 0) AS sin_stock,
                       COALESCE(SUM(CASE WHEN stock > 0 AND stock <= :umbral THEN 1 ELSE 0 END), 0) AS bajo_stock,
                       COALESCE(SUM(precio * stock), 0) AS valor
                FROM producto
                """;
        return jdbc.queryForObject(sql, Map.of("umbral", umbral), (rs, n) -> new Totales(
                rs.getLong("total"), rs.getLong("unidades"), rs.getLong("sin_stock"),
                rs.getLong("bajo_stock"), rs.getBigDecimal("valor")));
    }

    private FilaProducto fila(ResultSet rs, int n) throws SQLException {
        return new FilaProducto(rs.getLong("id_producto"), rs.getString("nombre"), rs.getString("categoria"),
                rs.getInt("stock"), rs.getBigDecimal("precio"));
    }
}

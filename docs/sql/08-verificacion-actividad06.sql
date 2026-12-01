-- Lecturas de control para el conjunto ficticio de Actividad 06.
SELECT id_producto,nombre,precio,stock FROM producto
WHERE nombre IN ('A06 Equipo 01','A06 Equipo 02') ORDER BY id_producto;
SELECT v.id_venta,d.id_detalle,d.id_producto,d.cantidad,d.precio_unitario
FROM venta v JOIN cliente c ON c.id_cliente=v.id_cliente
JOIN detalle_venta d ON d.id_venta=v.id_venta
WHERE c.correo='practica06@example.com' ORDER BY d.id_detalle;

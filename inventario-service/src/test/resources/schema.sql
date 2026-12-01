CREATE TABLE categoria (id_categoria BIGINT AUTO_INCREMENT PRIMARY KEY, nombre VARCHAR(120) NOT NULL);
CREATE TABLE producto (
    id_producto BIGINT AUTO_INCREMENT PRIMARY KEY,
    id_categoria BIGINT NOT NULL REFERENCES categoria(id_categoria),
    nombre VARCHAR(120) NOT NULL,
    precio DECIMAL(10,2) NOT NULL,
    stock INT NOT NULL
);

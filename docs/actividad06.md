# Actividad 06 — paginación JPQL Swagger y transacciones

La entrega parte de la Actividad 05 y se conserva en `actividad06/ecocompra-tech`. Añade paginación de catálogo en el servidor, filtros y navegación en Angular, Swagger/OpenAPI y pruebas explícitas de commit y rollback con varias líneas de venta.

## Ejecutar

Abra esta carpeta en VS Code. Desde la raíz que contiene pom.xml, ejecute en una terminal:

```powershell
.\scripts\iniciar-campo.ps1
```

En otra terminal desde la misma raíz:

```powershell
.\scripts\iniciar-frontend.ps1
```

Web: http://localhost:4200. Swagger: http://localhost:8080/swagger-ui/index.html. Contrato: http://localhost:8080/v3/api-docs. Las cuentas iniciales son `admin` y `vendedor`; las claves se generan en `.local/demo-config.json`. Requisitos: Java 21, Node compatible con Angular 22 y pnpm 11.25.0. No ejecute otras versiones en 8080 y 4200. Detenga los servidores con Ctrl+C en sus terminales.

El perfil campo utiliza H2 en disco en `.local/campo/ecocompra06.mv.db`. Demo sigue usando memoria. La conexión MySQL y los scripts previos se conservan; una base MySQL A03/A04 requiere la migración de usuarios de A05 antes de usar esta versión. Las nuevas pruebas se hicieron en H2, no en MySQL. Swagger se habilita para la práctica; la API conserva JWT y permisos.

## Endpoint paginado

`GET /api/productos/paginados?page=0&size=5&q=&sort=nombre&direction=asc`

- page: entre 0 y 1000000. size: de 1 a 50; por defecto 5.
- q: nombre, hasta 120 caracteres, sin distinguir mayúsculas. `%`, `_` y `!` se escapan para buscar texto literal.
- idCategoria: opcional y positivo; se combina con q.
- sort: idProducto, nombre, precio o stock. direction: asc o desc.
- Desempate estable por idProducto; evita duplicados entre páginas cuando el criterio principal empata y los datos no cambian entre consultas.

La respuesta tiene content, number, size, totalElements, totalPages, first y last. Una búsqueda vacía o una página posterior al final devuelve 200 con content vacío. Parámetros inválidos devuelven 400 y la ausencia de JWT, 401. Se mantiene GET /api/productos para los selectores e Inicio; Catálogo usa el endpoint nuevo.

## JPQL y rendimiento

ProductoRepository.buscarPagina aplica filtros con parámetros enlazados, JOIN FETCH de categoría en contenido y countQuery independiente. PageRequest hace la limitación y ordenación en la base; Angular recibe solo el contenido de una página. PaginaDto evita depender del JSON interno de PageImpl. El test de estadísticas confirma dos sentencias de producto (contenido y conteo) al recuperar cinco filas con categoría; no incluye autenticación ni equivale a un benchmark de latencia o carga.

En Angular se añadieron tamaño 5/10/20, primera/anterior/siguiente/última, filtros por nombre y categoría y orden. Aplicar filtros reinicia a página cero. Al borrar la única fila de la última página se vuelve a la última válida. Las consultas anteriores se cancelan y los controles se bloquean durante la carga. Se muestran el total y el estado vacío.

El ensayo a 390px detectó scroll global de 432px; se corrigieron Grid y la envoltura del menú. La medición final dio ancho y scrollWidth de 390px. La tabla conserva scroll interno cuando necesita espacio. Es una comprobación concreta de viewport, no una certificación de todos los dispositivos.

## Swagger y JWT

Se incorporó springdoc-openapi-starter-webmvc-ui 3.2.1, compatible con la línea Spring Boot 4.1 según https://springdoc.org/. Se anotaron el endpoint paginado y las reglas de ventas. El contrato incluye Bearer JWT y login sin requisito de token.

En Swagger, pruebe GET /api/productos/paginados sin autorizar: debe responder 401. Obtenga un JWT con POST /api/auth/login y las claves locales. En Authorize, pegue solo el token y pulse aplicar; ejecute de nuevo la paginación: debe responder 200. No capture el cuadro de credenciales, el JWT ni el Curl con Authorization. La evidencia entregada muestra parámetros y el área de respuesta sin esos secretos. La autorización no se guarda entre sesiones.

## Transacciones y rollback

Se conservaron las transacciones de VentaServiceImpl y los bloqueos de productos en orden de ID. Las nuevas pruebas fortalecen su verificación, sin introducir una transacción simulada.

1. Producto A con stock 10 y B con stock 0; venta de 2 A y 1 B. La primera línea podría descontar 2 A, pero la segunda falla. Se obtiene 409 y stock 10/0, sin venta ni detalles.
2. Se repone B a 5 y se envía la misma venta. Responde 201 y se confirma stock 8/4, una venta y dos detalles.
3. Se edita esa venta a 3 A y 99 B. La edición devuelve existencias y borra los detalles anteriores dentro de la transacción antes del fallo. Se obtiene 409; después quedan stock 8/4 y los mismos IDs, cantidades y precios originales de los detalles.
4. Se elimina la venta: 204, stock 10/5 y ninguna venta del cliente. Finalmente se retiran los productos, el cliente y la categoría ficticios.

En cada etapa se guardaron lecturas de API y consultas SQL directas en el mismo archivo H2. Los JSON antes/después se compararon. No hay pruebas de carga concurrente en esta entrega.

## Reproducir los tests

Backend y build:

```powershell
.\mvnw.cmd verify
cd frontend
pnpm install --frozen-lockfile
pnpm build
```

Prueba funcional, con ambos servidores activos y una base de práctica que conserve únicamente los tres productos iniciales de demostración, sin un conjunto previo llamado Practica A06:

```powershell
pnpm --dir tests/actividad06 install --frozen-lockfile
. .\scripts\entorno-local.ps1
node tests/actividad06/verificar.cjs
```

Requiere Microsoft Edge instalado y H2 descargado por Maven. Los resultados nuevos quedan en `.local/pruebas06`. La prueba genera datos ficticios, comprueba paginación, filtros, SQL, commit, rollback, Swagger 401/200 y vista de 390px, y limpia sus propios registros al terminar correctamente. Si se interrumpe, revise los IDs de su ejecución antes de repetir; no elimine datos ajenos. Las evidencias entregadas son una ejecución completa conservada en `evidencias/actividad06`.

Se registraron 106 pruebas backend (93 existentes y 13 nuevas), build Angular correcto sin advertencias y 24 comprobaciones funcionales correctas. Los tests nuevos están en Actividad06IntegrationTest. El script funcional ejecuta peticiones reales y consultas H2; no escribe tokens ni contraseñas en su traza.

Los scripts de `tests/funcionales` se conservan como referencia de A05. El recorrido funcional verificado para esta entrega es `tests/actividad06/verificar.cjs`.

La consulta manual `scripts/consultar-persistencia.ps1` usa `docs/sql/08-verificacion-actividad06.sql` sobre el archivo A06. Después de la limpieza devolverá cero filas; los logs de cada etapa conservan los estados anteriores.

## Entrega

El ZIP contiene fuentes, pruebas y lockfiles, scripts, SQL y capturas. Excluye .local, claves, tokens, base H2, .git, node_modules, target, dist y .angular. Los informes y fuentes anteriores se conservan. No se publicó automáticamente en GitHub. Para incorporarlo al repositorio compartido, revise los cambios en una rama de Actividad 06 antes del Pull Request.

# Actividad 07 — Servicios REST y SOAP y despliegue en una arquitectura distribuida

La entrega parte de la Actividad 06. Añade un **servicio independiente de consultas de inventario** (`inventario-service`), la comunicación entre el sistema principal y ese servicio, la documentación con Swagger/OpenAPI de ambos, el empaquetado **WAR** y el despliegue en **Apache Tomcat 11**.

![Arquitectura distribuida](diagramas/arquitectura-actividad07.png)

## 1. Componentes y características de REST y SOAP

**REST** (Representational State Transfer) es un estilo arquitectónico (Fielding, 2000). Sus componentes son:

- **Recursos** identificados por URI (`/api/inventario/productos/7`).
- **Métodos HTTP** con semántica fija: GET consulta, POST crea, PUT reemplaza, DELETE elimina.
- **Representaciones**, normalmente JSON, que se negocian con `Content-Type` y `Accept`.
- **Códigos de estado HTTP** (200, 201, 400, 401, 404, 409, 503…).
- **Restricciones**: cliente-servidor, ausencia de estado (cada solicitud lleva su JWT), caché, interfaz uniforme y sistema en capas.
- **Contrato opcional** descrito con OpenAPI/Swagger.

**SOAP** (Simple Object Access Protocol) es un protocolo de mensajería estandarizado por el W3C. Sus componentes son:

- **Sobre (Envelope)** XML que contiene un **Header** opcional (seguridad, transacciones, direccionamiento) y un **Body** con la operación o el **Fault** (error).
- **WSDL**: contrato XML que describe operaciones, mensajes, tipos (XSD) y el punto de acceso.
- **XSD**: esquema que tipa estrictamente cada mensaje.
- **Transporte** independiente: normalmente HTTP POST, aunque también admite SMTP o JMS.
- **Estándares WS-\***: WS-Security (firma y cifrado del mensaje), WS-ReliableMessaging y WS-AtomicTransaction.

## 2. Cuadro comparativo

| Criterio | REST | SOAP |
|---|---|---|
| Naturaleza | Estilo arquitectónico | Protocolo estandarizado (W3C) |
| Formato | JSON (también XML, texto, etc.) | Solo XML (sobre SOAP) |
| Contrato | Opcional: OpenAPI/Swagger | Obligatorio: WSDL + XSD |
| Transporte | HTTP | HTTP, SMTP, JMS… |
| Operaciones | Métodos HTTP sobre recursos | Operaciones definidas en el WSDL (casi siempre POST) |
| Errores | Códigos de estado HTTP + cuerpo JSON | Elemento `Fault` dentro del sobre |
| Seguridad | HTTPS, OAuth 2.0, JWT | WS-Security (a nivel de mensaje), además de HTTPS |
| Estado | Sin estado por diseño | Puede mantener estado o contexto (WS-\*) |
| Caché | Nativa en GET (HTTP) | No aplica a POST |
| Tamaño del mensaje y rendimiento | Ligero; menor procesamiento | Más pesado por el XML y los encabezados |
| Herramientas | Navegador, curl, Postman, Swagger UI | SoapUI, clientes generados desde el WSDL (JAX-WS) |
| Casos típicos | Web, móvil, microservicios, APIs públicas | Banca, gobierno, integraciones empresariales con transacciones y firma |
| En EcoCompra Tech | **Elegido**: Angular consume JSON y JWT ya funciona sobre HTTP | Solo se justificaría para integrarse con un sistema que lo exija (por ejemplo, facturación electrónica) |

**Decisión:** el sistema usa REST en todos los servicios. Los clientes son un navegador y otro servicio Java, los mensajes son pequeños y la seguridad con JWT ya está implementada. SOAP añadiría XML, contratos WSDL y librerías JAX-WS sin aportar beneficios para estas consultas.

## 3. Arquitectura actual y propuesta de separación en servicios

**Antes de la Actividad 07:** el backend era un **monolito modular**. Una sola aplicación Spring Boot contenía seguridad, catálogo, clientes, ventas y usuarios, con una base de datos compartida, y un frontend Angular separado.

**Propuesta de separación** (por capacidad de negocio):

| Servicio propuesto | Responsabilidad | Estado |
|---|---|---|
| **inventario-service** | Consultas de stock, alertas de stock bajo y valor del inventario (solo lectura) | **Implementado en esta actividad** |
| identidad-service | Login, emisión de JWT y administración de usuarios | Propuesto |
| catalogo-service | Categorías, productos y datos de sostenibilidad | Propuesto |
| ventas-service | Clientes y ventas transaccionales; actualiza el stock | Propuesto |
| API gateway (opcional) | Punto único de entrada, enrutamiento y CORS | Propuesto |

**Por qué se empezó por inventario:** es un servicio de **solo lectura**, consultado con frecuencia y sin transacciones propias. Puede separarse sin arriesgar la consistencia de las ventas, que siguen en el sistema principal con sus bloqueos pesimistas.

**Decisión de datos:** el servicio lee las tablas `producto` y `categoria` de la misma base, con un pool de conexiones de solo lectura (`hikari.read-only=true`), un usuario sin permisos de escritura y consultas SQL nativas. Es una forma de separación propia de CQRS (lecturas apartadas de las escrituras). Una evolución posterior le daría su propia base, sincronizada mediante eventos.

## 4. Servicio independiente de inventario

Proyecto Spring Boot aparte en `inventario-service/`, con su propio `pom.xml`, su configuración y sus pruebas.

| Método | Ruta | Descripción | Acceso |
|---|---|---|---|
| GET | `/api/inventario/estado` | Comprueba que el servicio está activo | Público |
| GET | `/api/inventario/resumen?umbral=5` | Total de productos y unidades, productos sin stock, stock bajo y valor del inventario | ADMIN, VENDEDOR |
| GET | `/api/inventario/productos?umbral=5` | Stock y estado (`SIN_STOCK`, `BAJO_STOCK`, `DISPONIBLE`) de cada producto | ADMIN, VENDEDOR |
| GET | `/api/inventario/productos/{id}` | Stock de un producto (404 si no existe) | ADMIN, VENDEDOR |
| GET | `/api/inventario/alertas?umbral=5` | Solo los productos sin stock o con stock bajo | ADMIN, VENDEDOR |

- `umbral` va de 0 a 1000; el valor por defecto es 5. Un valor inválido devuelve 400.
- Cualquier método distinto de GET responde 403: el servicio no modifica datos.
- **Seguridad:** valida el **mismo JWT** que emite el backend principal (HS256, emisor `ecocompra-tech`, audiencia `ecocompra-api`, roles). Por eso ambos usan el mismo `JWT_SECRET`.
- **Errores:** JSON uniforme sin trazas. Si la base no está disponible, devuelve 503.
- Paquetes: `api` (controlador, servicio, DTO y errores), `datos` (repositorio JDBC), `seguridad` y `config` (OpenAPI).

## 5. Comunicación entre el sistema principal y el servicio

El backend principal expone `/api/inventario/{estado|resumen|productos|productos/{id}|alertas}`. La clase `InventarioClient` (con `RestClient` de Spring):

1. Reenvía el JWT del usuario ya autenticado (`Authorization: Bearer …`).
2. Usa tiempos máximos de 2 s para conectar y 5 s para leer (`inventario.timeout-*`).
3. Traduce las respuestas remotas:
   - 400 y 404 se devuelven al cliente con el mensaje del servicio.
   - 401 y 403 del servicio se convierten en **502** (indican una configuración distinta, por ejemplo otro `JWT_SECRET`).
   - Un servicio apagado, un tiempo agotado o un error 5xx se convierten en **503**, con un mensaje claro y sin exponer detalles internos.
4. La URL del servicio se configura con `INVENTARIO_URL` (por defecto `http://localhost:8081`; en Tomcat, `http://localhost:8080/inventario-service`).

En Angular se agregó la pantalla **Inventario** (menú lateral). Muestra el resumen, las existencias por producto, el filtro de alertas y el umbral configurable. Si el servicio está apagado, aparece el mensaje del error 503 y el resto del sistema sigue funcionando.

## 6. Pruebas de integración

| Clase | Pruebas | Qué comprueba |
|---|---|---|
| `inventario-service/.../InventarioApiTest` | 12 | Estado público; 401 sin token y con firma, emisor, audiencia o vencimiento incorrectos; 403 con un rol desconocido y con métodos de escritura; totales y clasificación por umbral; orden por stock; 404; alertas; 400 con parámetros inválidos; contrato OpenAPI |
| `InventarioIntegracionTest` (principal) | 8 | Con un servidor HTTP simulado: reenvío del JWT y del umbral, resumen, alertas, 404 y 400 remotos, error 500 remoto que no se expone (503), credencial rechazada (502), estado y 401 sin token |
| `InventarioNoDisponibleTest` (principal) | 1 | Servicio apagado: 503 en inventario, mientras `/api/productos` sigue respondiendo 200 |

```powershell
.\mvnw.cmd verify
.\mvnw.cmd -f inventario-service\pom.xml verify
```

**Prueba de acceso entre componentes en ejecución** (local o en Tomcat), con 12 comprobaciones:

```powershell
.\tests\actividad07\verificar.ps1
.\tests\actividad07\verificar.ps1 -Api http://localhost:8080/ecocompra-tech -Inventario http://localhost:8080/inventario-service -Web http://localhost:8080/ecocompra-web/
```

El script inicia sesión con la cuenta admin local (sin imprimir la clave), prueba cada componente y la comunicación entre ellos, y guarda el resultado en `.local/pruebas07` sin tokens ni claves.

## 7. Documentación con Swagger/OpenAPI

| Servicio | Swagger UI (local) | Contrato |
|---|---|---|
| Sistema principal | http://localhost:8080/swagger-ui/index.html | `/v3/api-docs` |
| Inventario | http://localhost:8081/swagger-ui/index.html | `/v3/api-docs` |

Ambos declaran el esquema `bearerAuth`. Para probar: obtenga el token con `POST /api/auth/login` en el sistema principal, pulse **Authorize**, pegue solo el token y ejecute. El mismo token sirve en los dos Swagger.

## 8. Archivo desplegable

Los dos proyectos se empaquetan como **WAR ejecutable** (`<packaging>war</packaging>`):

- `spring-boot-starter-tomcat` con alcance `provided`: el WAR usa el Tomcat del servidor, pero conserva el embebido en `WEB-INF/lib-provided`.
- La clase principal extiende `SpringBootServletInitializer` (e implementa `WebApplicationInitializer` de forma directa, como pide Spring Boot para WebLogic).
- El mismo archivo sirve para Tomcat y para `java -jar`:

```powershell
.\mvnw.cmd package                                   # target\ecocompra-tech.war
.\mvnw.cmd -f inventario-service\pom.xml package     # inventario-service\target\inventario-service.war
```

## 9. Despliegue en Apache Tomcat 11

**Versión requerida:** Spring Boot 4 usa Jakarta Servlet 6.1, por lo que se necesita **Tomcat 11.0.x** con Java 21. Tomcat 9 (javax) y Tomcat 10.1 (Servlet 6.0) no arrancan estos WAR.

1. Descargue Tomcat 11 (zip para Windows) desde https://tomcat.apache.org/ y descomprímalo, por ejemplo en `C:\tomcat11`.
2. Detenga los servidores de desarrollo: Tomcat usa el puerto 8080.
3. Ejecute `.\scripts\iniciar-campo.ps1` al menos una vez (crea las claves locales) y luego, desde la raíz:

   ```powershell
   .\scripts\empaquetar-tomcat.ps1 -TomcatHome C:\tomcat11
   ```

   El script compila y prueba los dos WAR, compila Angular con `--base-href /ecocompra-web/`, escribe `config.js` con la URL `/ecocompra-tech/api` y copia todo a `webapps`. Además genera `bin\setenv.bat` con el perfil, `JWT_SECRET`, las claves iniciales, la base H2 en `.local/tomcat-datos`, `INVENTARIO_URL` y `CORS_ORIGINS`. **`setenv.bat` contiene claves: no lo comparta ni lo suba al repositorio.**
4. Inicie Tomcat: `C:\tomcat11\bin\startup.bat`. Los registros están en `C:\tomcat11\logs\catalina.*.log`.
5. Abra:

| Componente | URL |
|---|---|
| Frontend | http://localhost:8080/ecocompra-web/ |
| API principal | http://localhost:8080/ecocompra-tech/api/estado |
| Swagger principal | http://localhost:8080/ecocompra-tech/swagger-ui/index.html |
| Inventario | http://localhost:8080/inventario-service/api/inventario/estado |
| Swagger inventario | http://localhost:8080/inventario-service/swagger-ui/index.html |

6. Opcional: el **Manager** de Tomcat (`/manager/html`) muestra las tres aplicaciones. Requiere un usuario con el rol `manager-gui` en `conf\tomcat-users.xml`.

Para usar MySQL en lugar de H2, cambie en `setenv.bat` el perfil (elimine `SPRING_PROFILES_ACTIVE` o déjelo vacío) y defina `DB_USER`, `DB_PASSWORD`, `INVENTARIO_DB_URL=jdbc:mysql://localhost:3306/ecocompra_tech` y un usuario de solo lectura en `INVENTARIO_DB_USER` / `INVENTARIO_DB_PASSWORD`.

![Despliegue en Tomcat](diagramas/despliegue-tomcat.png)

## 10. Evaluación de WildFly y WebLogic

| Criterio | Apache Tomcat 11 | WildFly | Oracle WebLogic 15.1.1 |
|---|---|---|---|
| Tipo | Contenedor de servlets (Jakarta Servlet, JSP, WebSocket) | Servidor de aplicaciones Jakarta EE completo (Red Hat) | Servidor de aplicaciones Jakarta EE completo (Oracle) |
| Especificación | Servlet 6.1 (Jakarta EE 11) | Jakarta EE 11 en WildFly 40 o posterior | Jakarta EE 9.1 (Servlet 5.0) |
| Compatibilidad con Spring Boot 4 | **Sí** | Sí desde WildFly 40, con ajustes: excluir el logging del servidor (`jboss-deployment-structure.xml`) | **No**: Spring Boot 4 requiere Servlet 6.1 |
| Licencia y costo | Libre (Apache 2.0) | Libre (LGPL); soporte comercial con JBoss EAP | Comercial (licencia de Oracle) |
| Consumo de recursos | Bajo; arranque rápido | Medio | Alto |
| Administración | Archivos XML y Manager web sencillo | Consola web y CLI; dominios y clusters | Consola completa, clusters, alta disponibilidad |
| Servicios incluidos | Solo web | JPA, JTA, JMS, CDI, EJB… | Todo Jakarta EE, JMS, clusters, integración con Oracle DB |
| Uso recomendado | Aplicaciones Spring Boot que traen sus propias librerías | Aplicaciones Jakarta EE que usan los servicios del servidor | Grandes empresas con infraestructura Oracle |

**Conclusión:** se eligió **Tomcat 11** porque Spring Boot ya incluye JPA, transacciones y seguridad, y solo necesita un contenedor de servlets ligero y gratuito. WildFly sería viable en su versión 40 o posterior, pero sus servicios Jakarta EE se duplicarían con los de Spring. WebLogic 15.1.1 no es compatible con esta versión de Spring Boot.

## 11. Verificación de la comunicación desplegada

Con Tomcat activo:

```powershell
.\tests\actividad07\verificar.ps1 -Api http://localhost:8080/ecocompra-tech -Inventario http://localhost:8080/inventario-service -Web http://localhost:8080/ecocompra-web/
```

Después, en el navegador: inicie sesión en `/ecocompra-web/`, abra **Inventario** y compare el stock con **Productos**. Registre una venta y vuelva a Inventario: el stock y las alertas deben actualizarse. Detenga solo `inventario-service` desde el Manager y compruebe que Inventario muestra el mensaje de servicio no disponible mientras el resto sigue funcionando.

## Ejecución local de desarrollo (tres terminales)

```powershell
.\scripts\iniciar-campo.ps1        # backend principal  :8080
.\scripts\iniciar-inventario.ps1   # inventario-service :8081
.\scripts\iniciar-frontend.ps1     # Angular            :4200
```

## Evidencias que se deben capturar

1. Diagramas: `docs/diagramas/arquitectura-actividad07.png` y `despliegue-tomcat.png`.
2. Servicios implementados: Swagger de inventario y del sistema principal (sin mostrar el token).
3. Pantalla Inventario en Angular, y el mensaje cuando el servicio está apagado.
4. Configuración del servidor: carpeta `webapps` con los tres despliegues, Manager de Tomcat y `catalina.log` con el arranque. **No capture `setenv.bat`.**
5. Pruebas de acceso: salida de `verificar.ps1` (local y Tomcat) y de `mvnw verify` de los dos proyectos.

## Límites

- El servicio comparte la base de datos (en solo lectura) en lugar de tener una propia.
- El servicio de inventario no comprueba la versión del token (`tokenVersion`); esa validación la hace el sistema principal antes de reenviar la consulta. Si se llama directamente, un token revocado sigue siendo válido hasta su vencimiento (30 minutos).
- No se configuró HTTPS en Tomcat. En producción se habilita un conector TLS (`conf\server.xml`) con un certificado.
- No se incluyen pruebas de carga.

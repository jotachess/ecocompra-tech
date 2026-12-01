# EcoCompra Tech — Actividad 06

Paginacion de productos en Spring Boot y Angular, filtros JPQL, Swagger/OpenAPI y pruebas reales de commit y rollback.

Desde la raiz, en dos terminales:

```powershell
.\scripts\iniciar-campo.ps1
```

```powershell
.\scripts\iniciar-frontend.ps1
```

Web: http://localhost:4200. Swagger: http://localhost:8080/swagger-ui/index.html. Credenciales locales en .local/demo-config.json. Java 21, Node compatible con Angular 22 y pnpm 11.25.0 son requisitos. No ejecute otras versiones en los mismos puertos.

La guia [docs/actividad06.md](docs/actividad06.md) detalla el contrato paginado, los perfiles, los tests y la reproduccion de las evidencias. El perfil campo usa H2 en disco ecocompra06; la configuracion MySQL se conserva. Las pruebas nuevas se ejecutaron en H2.

```powershell
.\mvnw.cmd verify
pnpm --dir tests/actividad06 install --frozen-lockfile
. .\scripts\entorno-local.ps1
node tests/actividad06/verificar.cjs
```

La prueba funcional requiere los dos servidores activos y Microsoft Edge instalado. Guarda sus resultados nuevos en .local/pruebas06. Las evidencias de la entrega estan en evidencias/actividad06. No se comparten claves, base local ni dependencias. El proyecto no se publico automaticamente en GitHub.

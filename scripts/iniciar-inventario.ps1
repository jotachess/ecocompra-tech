# Actividad 07: inicia el servicio independiente de inventario en http://localhost:8081.
# Requiere que iniciar-campo.ps1 se haya ejecutado al menos una vez (crea las claves y la base H2).
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'entorno-local.ps1')
$taskRoot = Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $taskRoot
$taskConfigPath = Join-Path $taskRoot '.local/demo-config.json'
if (-not (Test-Path -LiteralPath $taskConfigPath)) {
    Write-Error 'No existe .local/demo-config.json. Ejecute primero .\scripts\iniciar-campo.ps1.'
}
$taskConfig = Get-Content -LiteralPath $taskConfigPath -Raw | ConvertFrom-Json
# Mismo secreto JWT que el backend principal: el servicio valida el token que este reenvia.
$env:JWT_SECRET = $taskConfig.JwtSecret
$taskDb = (Join-Path $taskRoot '.local/campo/ecocompra06').Replace('\', '/')
$env:INVENTARIO_DB_URL = "jdbc:h2:file:$taskDb;MODE=MySQL;AUTO_SERVER=TRUE;IFEXISTS=TRUE"
Write-Output 'Servicio de inventario: http://localhost:8081/api/inventario/estado'
Write-Output 'Swagger del servicio:   http://localhost:8081/swagger-ui/index.html'
Write-Output 'Lee la base H2 del perfil campo en modo de solo lectura.'
& .\mvnw.cmd -f inventario-service\pom.xml spring-boot:run '-Dspring-boot.run.profiles=campo'
exit $LASTEXITCODE

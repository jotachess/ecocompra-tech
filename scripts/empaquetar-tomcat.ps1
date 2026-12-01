# Actividad 07: genera los archivos desplegables para Apache Tomcat 11.
#   .\scripts\empaquetar-tomcat.ps1                          -> solo prepara .local\tomcat
#   .\scripts\empaquetar-tomcat.ps1 -TomcatHome C:\tomcat11  -> ademas copia todo a Tomcat
#   -SinPruebas                                               -> omite las pruebas de Maven
param(
    [string]$TomcatHome = '',
    [switch]$SinPruebas
)
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'entorno-local.ps1')
$taskRoot = Split-Path $PSScriptRoot -Parent
Set-Location -LiteralPath $taskRoot

$taskConfigPath = Join-Path $taskRoot '.local/demo-config.json'
if (-not (Test-Path -LiteralPath $taskConfigPath)) {
    Write-Error 'No existe .local/demo-config.json. Ejecute primero .\scripts\iniciar-campo.ps1 una vez.'
}
$taskConfig = Get-Content -LiteralPath $taskConfigPath -Raw | ConvertFrom-Json
$taskMvnArgs = @('-B', 'clean', 'package')
if ($SinPruebas) { $taskMvnArgs += '-DskipTests' }

Write-Output '1/4 Backend principal -> target\ecocompra-tech.war'
& .\mvnw.cmd @taskMvnArgs
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Output '2/4 Servicio de inventario -> inventario-service\target\inventario-service.war'
& .\mvnw.cmd -f inventario-service\pom.xml @taskMvnArgs
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

Write-Output '3/4 Frontend Angular con base /ecocompra-web/'
Push-Location (Join-Path $taskRoot 'frontend')
try {
    & pnpm.cmd install --frozen-lockfile
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    & pnpm.cmd exec ng build --base-href /ecocompra-web/
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
} finally { Pop-Location }

Write-Output '4/4 Carpeta de despliegue .local\tomcat'
$taskOut = Join-Path $taskRoot '.local/tomcat'
if (Test-Path -LiteralPath $taskOut) { Remove-Item -LiteralPath $taskOut -Recurse -Force }
$taskWebapps = Join-Path $taskOut 'webapps'
$taskBin = Join-Path $taskOut 'bin'
$taskDatos = Join-Path $taskRoot '.local/tomcat-datos'
New-Item -ItemType Directory -Force -Path $taskWebapps, $taskBin, $taskDatos | Out-Null
Copy-Item -LiteralPath (Join-Path $taskRoot 'target/ecocompra-tech.war') -Destination $taskWebapps
Copy-Item -LiteralPath (Join-Path $taskRoot 'inventario-service/target/inventario-service.war') -Destination $taskWebapps
$taskWeb = Join-Path $taskWebapps 'ecocompra-web'
Copy-Item -LiteralPath (Join-Path $taskRoot 'frontend/dist/frontend/browser') -Destination $taskWeb -Recurse
$taskUtf8 = New-Object System.Text.UTF8Encoding($false)
[IO.File]::WriteAllText((Join-Path $taskWeb 'config.js'),
    "window.ECOCOMPRA_API_URL = '/ecocompra-tech/api';`r`n", $taskUtf8)

# Tomcat necesita JAVA_HOME: se toma la ruta real del Java 21 con el que se compilo.
$taskJavaHome = $env:JAVA_HOME
if (-not $taskJavaHome) {
    # cmd /c une stderr y stdout sin que PowerShell 5.1 lo trate como error.
    $taskProps = & cmd.exe /c 'java -XshowSettings:properties -version 2>&1'
    $taskLinea = $taskProps | Where-Object { $_ -match '^\s*java\.home\s*=' } | Select-Object -First 1
    if ($taskLinea) { $taskJavaHome = ($taskLinea -split '=', 2)[1].Trim() }
}
if (-not $taskJavaHome) { Write-Error 'No se encontro Java 21. Instale un JDK 21 o defina JAVA_HOME.' }

# Variables de entorno que Tomcat lee al iniciar (bin\setenv.bat). Contiene secretos: no compartir.
$taskDb = (Join-Path $taskDatos 'ecocompra').Replace('\', '/')
$taskSetenv = @(
    '@echo off',
    'rem Generado por scripts\empaquetar-tomcat.ps1 (Actividad 07). Contiene claves locales: no compartir.',
    "set `"JAVA_HOME=$taskJavaHome`"",
    'set "SPRING_PROFILES_ACTIVE=campo"',
    "set `"JWT_SECRET=$($taskConfig.JwtSecret)`"",
    "set `"ADMIN_PASSWORD=$($taskConfig.AdminPassword)`"",
    "set `"VENDEDOR_PASSWORD=$($taskConfig.VendedorPassword)`"",
    "set `"ECOCOMPRA_DB_URL=jdbc:h2:file:$taskDb;MODE=MySQL;AUTO_SERVER=TRUE`"",
    "set `"INVENTARIO_DB_URL=jdbc:h2:file:$taskDb;MODE=MySQL;AUTO_SERVER=TRUE;IFEXISTS=TRUE`"",
    'set "INVENTARIO_URL=http://localhost:8080/inventario-service"',
    'set "CORS_ORIGINS=http://localhost:8080,http://localhost:4200"'
) -join "`r`n"
[IO.File]::WriteAllText((Join-Path $taskBin 'setenv.bat'), $taskSetenv + "`r`n", $taskUtf8)

if ($TomcatHome) {
    $taskTomcatWebapps = Join-Path $TomcatHome 'webapps'
    if (-not (Test-Path -LiteralPath (Join-Path $TomcatHome 'bin/catalina.bat'))) {
        Write-Error "No se encontro Tomcat en $TomcatHome (falta bin\catalina.bat)."
    }
    foreach ($taskApp in 'ecocompra-tech', 'inventario-service', 'ecocompra-web') {
        foreach ($taskOld in (Join-Path $taskTomcatWebapps $taskApp), (Join-Path $taskTomcatWebapps "$taskApp.war")) {
            if (Test-Path -LiteralPath $taskOld) { Remove-Item -LiteralPath $taskOld -Recurse -Force }
        }
    }
    Copy-Item -Path (Join-Path $taskWebapps '*') -Destination $taskTomcatWebapps -Recurse -Force
    Copy-Item -LiteralPath (Join-Path $taskBin 'setenv.bat') -Destination (Join-Path $TomcatHome 'bin') -Force
    Write-Output "Copiado a $TomcatHome. Reinicie Tomcat: bin\shutdown.bat y luego bin\startup.bat"
} else {
    Write-Output 'Copie .local\tomcat\webapps\* a <Tomcat>\webapps y .local\tomcat\bin\setenv.bat a <Tomcat>\bin.'
}
Write-Output ''
Write-Output 'Con Tomcat iniciado (puerto 8080; detenga antes los servidores de desarrollo):'
Write-Output '  Web:                 http://localhost:8080/ecocompra-web/'
Write-Output '  API principal:       http://localhost:8080/ecocompra-tech/api/estado'
Write-Output '  Swagger principal:   http://localhost:8080/ecocompra-tech/swagger-ui/index.html'
Write-Output '  Inventario:          http://localhost:8080/inventario-service/api/inventario/estado'
Write-Output '  Swagger inventario:  http://localhost:8080/inventario-service/swagger-ui/index.html'

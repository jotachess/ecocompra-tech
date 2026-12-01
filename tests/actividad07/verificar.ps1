# Actividad 07: pruebas de acceso entre los componentes desplegados.
# Local (por defecto):  .\tests\actividad07\verificar.ps1
# Tomcat:               .\tests\actividad07\verificar.ps1 -Api http://localhost:8080/ecocompra-tech -Inventario http://localhost:8080/inventario-service -Web http://localhost:8080/ecocompra-web/
param(
    [string]$Api = 'http://localhost:8080',
    [string]$Inventario = 'http://localhost:8081',
    [string]$Web = 'http://localhost:4200/'
)
$ErrorActionPreference = 'Stop'
$taskRoot = Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$taskConfig = Get-Content -LiteralPath (Join-Path $taskRoot '.local/demo-config.json') -Raw | ConvertFrom-Json
$taskResultados = New-Object System.Collections.Generic.List[object]

function Invoke-Prueba([string]$Id, [string]$Descripcion, [string]$Url, [int]$Esperado, [hashtable]$Headers = @{}) {
    $codigo = 0; $detalle = ''
    try {
        $r = Invoke-WebRequest -Uri $Url -Headers $Headers -UseBasicParsing -TimeoutSec 15
        $codigo = [int]$r.StatusCode; $detalle = $r.Content
    } catch [System.Net.WebException] {
        if ($_.Exception.Response) { $codigo = [int]$_.Exception.Response.StatusCode } else { $detalle = $_.Exception.Message }
    } catch {
        if ($_.Exception.Response) { $codigo = [int]$_.Exception.Response.StatusCode } else { $detalle = $_.Exception.Message }
    }
    $ok = $codigo -eq $Esperado
    if ($detalle.Length -gt 90) { $detalle = $detalle.Substring(0, 90) + '...' }
    $taskResultados.Add([pscustomobject]@{ Id = $Id; Prueba = $Descripcion; Esperado = $Esperado; Obtenido = $codigo; Resultado = $(if ($ok) { 'Correcto' } else { 'FALLO' }); Respuesta = $detalle })
}

# Login en el backend principal (la clave no se imprime).
$login = @{ username = 'admin'; password = $taskConfig.AdminPassword } | ConvertTo-Json
$token = (Invoke-RestMethod -Method Post -Uri "$Api/api/auth/login" -ContentType 'application/json' -Body $login).accessToken
$auth = @{ Authorization = "Bearer $token" }

Invoke-Prueba 'I01' 'Frontend publicado' $Web 200
Invoke-Prueba 'I02' 'Backend principal activo' "$Api/api/estado" 200
Invoke-Prueba 'I03' 'Servicio de inventario activo (publico)' "$Inventario/api/inventario/estado" 200
Invoke-Prueba 'I04' 'Inventario directo sin token' "$Inventario/api/inventario/resumen" 401
Invoke-Prueba 'I05' 'Inventario directo con JWT del backend' "$Inventario/api/inventario/resumen" 200 $auth
Invoke-Prueba 'I06' 'Backend -> inventario: estado' "$Api/api/inventario/estado" 200 $auth
Invoke-Prueba 'I07' 'Backend -> inventario: resumen' "$Api/api/inventario/resumen?umbral=5" 200 $auth
Invoke-Prueba 'I08' 'Backend -> inventario: alertas' "$Api/api/inventario/alertas" 200 $auth
Invoke-Prueba 'I09' 'Backend -> inventario: umbral invalido' "$Api/api/inventario/resumen?umbral=-1" 400 $auth
Invoke-Prueba 'I10' 'Backend -> inventario sin token' "$Api/api/inventario/resumen" 401
Invoke-Prueba 'I11' 'Swagger del backend' "$Api/v3/api-docs" 200
Invoke-Prueba 'I12' 'Swagger del inventario' "$Inventario/v3/api-docs" 200

$taskResultados | Format-Table Id, Prueba, Esperado, Obtenido, Resultado -AutoSize
$taskSalida = Join-Path $taskRoot '.local/pruebas07'
New-Item -ItemType Directory -Force -Path $taskSalida | Out-Null
$taskArchivo = Join-Path $taskSalida ("resultados-" + (Get-Date -Format 'yyyyMMdd-HHmmss') + '.json')
$taskResultados | ConvertTo-Json | Set-Content -LiteralPath $taskArchivo -Encoding utf8
Write-Output "Resultados guardados en $taskArchivo (sin tokens ni claves)."
if ($taskResultados | Where-Object { $_.Resultado -ne 'Correcto' }) { exit 1 }

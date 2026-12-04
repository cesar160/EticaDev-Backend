# Ejecutar desde PowerShell: powershell -ExecutionPolicy Bypass -File .\scripts\iniciar-backend-groq-local.ps1
# No guarda la clave en archivos ni la incluye en los argumentos de docker.
$ErrorActionPreference = 'Stop'

$repo = (Resolve-Path (Join-Path $PSScriptRoot '..')).Path
$config = docker inspect eticadev-api --format '{{json .Config.Env}}'
if ($LASTEXITCODE -ne 0) { throw 'No se encontró el contenedor local eticadev-api.' }

$existing = @{}
foreach ($entry in ($config | ConvertFrom-Json)) {
    $separator = $entry.IndexOf('=')
    if ($separator -gt 0) {
        $existing[$entry.Substring(0, $separator)] = $entry.Substring($separator + 1)
    }
}
$required = @('ETICADEV_DB_URL', 'ETICADEV_DB_USER', 'ETICADEV_DB_PASSWORD', 'SPRING_PROFILES_ACTIVE')
foreach ($name in $required) {
    if (-not $existing.ContainsKey($name)) { throw "El contenedor no tiene la variable necesaria $name." }
}

$previous = @{}
foreach ($name in ($required + 'GROQ_API_KEY')) {
    $previous[$name] = [Environment]::GetEnvironmentVariable($name, 'Process')
}

try {
    $secure = Read-Host 'Pega la clave de prueba de Groq (entrada oculta)' -AsSecureString
    $key = [System.Net.NetworkCredential]::new('', $secure).Password
    if ([string]::IsNullOrWhiteSpace($key)) { throw 'No se ingresó una clave.' }

    foreach ($name in $required) {
        [Environment]::SetEnvironmentVariable($name, $existing[$name], 'Process')
    }
    [Environment]::SetEnvironmentVariable('GROQ_API_KEY', $key, 'Process')
    $key = $null
    $secure.Dispose()

    $backup = 'eticadev-api-antes-groq-' + (Get-Date -Format 'yyyyMMddHHmmss')
    docker stop eticadev-api | Out-Null
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo detener eticadev-api; no se cambió el contenedor.' }
    docker rename eticadev-api $backup
    if ($LASTEXITCODE -ne 0) { throw 'No se pudo renombrar el contenedor anterior.' }

    docker run -d --name eticadev-api --network eticadev-net -p 8080:8080 `
        -v "${repo}:/workspace" -v eticadev-m2:/root/.m2 -w /workspace `
        -e ETICADEV_DB_URL -e ETICADEV_DB_USER -e ETICADEV_DB_PASSWORD `
        -e SPRING_PROFILES_ACTIVE -e GROQ_API_KEY `
        maven:3.9-eclipse-temurin-21 mvn -B spring-boot:run | Out-Null
    if ($LASTEXITCODE -ne 0) {
        Write-Warning "No arrancó el contenedor nuevo. El anterior sigue disponible como $backup."
        throw 'No se pudo iniciar eticadev-api.'
    }
    Write-Host "Contenedor nuevo iniciado; el anterior se conservó como $backup."
    Write-Host 'Maven aún debe compilar y arrancar Spring. Espera a ver "Started EticaDevApplication" con: docker logs -f eticadev-api'
    Write-Host 'Después verifica http://localhost:8080/actuator/health y recarga Expo Go.'
} finally {
    foreach ($name in ($required + 'GROQ_API_KEY')) {
        [Environment]::SetEnvironmentVariable($name, $previous[$name], 'Process')
    }
}

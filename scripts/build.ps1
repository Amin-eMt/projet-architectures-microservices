$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$services = @('discovery-service', 'customer-service', 'ebank-service', 'credit-service', 'analytics-service', 'gateway-service', 'ebank-bot')
foreach ($service in $services) {
    Write-Host "Compilation de $service"
    & "$projectRoot\mvnw.cmd" -f "$projectRoot\$service\pom.xml" -q -DskipTests package
    if ($LASTEXITCODE -ne 0) { throw "Échec Maven : $service" }
}
Push-Location "$projectRoot\frontend"
try {
    npm ci
    if ($LASTEXITCODE -ne 0) { throw 'Échec npm ci' }
    npm run build
    if ($LASTEXITCODE -ne 0) { throw 'Échec Angular' }
} finally { Pop-Location }

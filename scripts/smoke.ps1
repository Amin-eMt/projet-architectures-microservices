$ErrorActionPreference = 'Stop'
$gateway = 'http://localhost:18099'
$issuer = 'http://localhost:8088/realms/ebank'

$ready = $false
for ($attempt = 1; $attempt -le 60; $attempt++) {
    try {
        $null = Invoke-WebRequest -Uri "$issuer/.well-known/openid-configuration" -TimeoutSec 3
        $null = Invoke-WebRequest -Uri "$gateway/actuator/health" -TimeoutSec 3
        $null = Invoke-WebRequest -Uri "$gateway/credit-service/actuator/health" -TimeoutSec 3
        $null = Invoke-WebRequest -Uri "$gateway/ebank-service/actuator/health" -TimeoutSec 3
        $null = Invoke-WebRequest -Uri "$gateway/analytics-service/actuator/health" -TimeoutSec 3
        $ready = $true
        break
    } catch {
        Start-Sleep -Seconds 3
    }
}
if (!$ready) { throw 'Keycloak ou les services ne répondent pas après 3 minutes' }

function Get-Token($username, $password) {
    (Invoke-RestMethod -Method Post -Uri "$issuer/protocol/openid-connect/token" -ContentType 'application/x-www-form-urlencoded' -Body @{
        grant_type = 'password'; client_id = 'ebank-angular'; username = $username; password = $password
    }).access_token
}
function Api($token, $method, $path, $body = $null) {
    $args = @{ Uri = "$gateway$path"; Method = $method; Headers = @{ Authorization = "Bearer $token" }; ContentType = 'application/json' }
    if ($null -ne $body) { $args.Body = ($body | ConvertTo-Json -Compress) }
    Invoke-RestMethod @args
}
function Assert-Forbidden($token, $method, $path, $body = $null) {
    try { $null = Api $token $method $path $body; throw "Accès autorisé à tort : $path" }
    catch {
        if ($_.Exception.Response.StatusCode.value__ -ne 403) { throw }
    }
}

$client1 = Get-Token 'client1' 'client123'
$client2 = Get-Token 'client2' 'client123'
$adviser = Get-Token 'conseiller' 'conseiller123'
$credit = Api $client1 'Post' '/credit-service/credits' @{ amount = 1500; months = 12 }
if (!$credit.reference -or $credit.status -ne 'PENDING') { throw 'Dépôt de crédit incorrect' }
Assert-Forbidden $client2 'Get' "/credit-service/credits/$($credit.reference)"
Assert-Forbidden $client1 'Get' '/credit-service/credits/stats'
Assert-Forbidden $client1 'Patch' "/credit-service/credits/$($credit.reference)/decision" @{ status = 'ACCEPTED'; reason = 'Test' }
$decided = Api $adviser 'Patch' "/credit-service/credits/$($credit.reference)/decision" @{ status = 'ACCEPTED'; reason = 'Test fictif' }
if ($decided.status -ne 'ACCEPTED') { throw 'Décision non enregistrée' }
$mine = Api $client1 'Get' '/ebank-service/accounts/mine'
if (@($mine | Where-Object id -eq 'DEMO-CLIENT-1').Count -ne 1) { throw 'Compte client absent' }
if (@($mine | Where-Object id -eq 'DEMO-CLIENT-2').Count -ne 0) { throw 'Compte tiers visible' }

$null = Api $adviser 'Post' '/ebank-service/accounts/DEMO-CLIENT-1/operations' @{ type = 'DEBIT'; amount = 100 }
$null = Api $adviser 'Post' '/ebank-service/accounts/DEMO-CLIENT-1/operations' @{ type = 'CREDIT'; amount = 50 }
$month = (Get-Date).ToUniversalTime().ToString('yyyy-MM')
$null = Api $adviser 'Post' "/ebank-service/statements/jobs/$month"
$null = Api $adviser 'Post' "/ebank-service/statements/jobs/$month"
$statements = Api $client1 'Get' '/ebank-service/accounts/DEMO-CLIENT-1/statements'
if (@($statements | Where-Object month -eq $month).Count -ne 1) { throw 'Relevé absent ou dupliqué' }
Assert-Forbidden $client2 'Get' '/ebank-service/accounts/DEMO-CLIENT-1/statements'
$items = Api $client1 'Get' "/ebank-service/accounts/DEMO-CLIENT-1/statements/$month/operations"
if (@($items).Count -lt 2) { throw 'Opérations du relevé absentes' }
$statement = @($statements | Where-Object month -eq $month)[0]
if ($statement.operationCount -ne @($items).Count) { throw 'Nombre operations du releve incoherent' }
Assert-Forbidden $client2 'Get' "/ebank-service/accounts/DEMO-CLIENT-1/statements/$month/operations"
Start-Sleep -Seconds 10
$analytics = Api $adviser 'Get' '/analytics-service/analytics/accounts'
if (!$analytics."DEMO-CLIENT-1|$month") { throw 'Indicateurs Kafka absents' }
Write-Host "OK : crédit, accès, décision, relevé unique et Kafka ($($credit.reference))"

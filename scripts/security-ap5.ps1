$ErrorActionPreference = 'Stop'
$issuer = 'http://localhost:8088/realms/ebank'
$gateway = 'http://localhost:18099'
$tokenUrl = "$issuer/protocol/openid-connect/token"

function Request-Token($fields) {
    Invoke-RestMethod -Method Post -Uri $tokenUrl -ContentType 'application/x-www-form-urlencoded' -Body $fields
}

function Read-JwtPayload([string]$token) {
    $part = $token.Split('.')[1].Replace('-', '+').Replace('_', '/')
    $part = $part.PadRight($part.Length + (4 - $part.Length % 4) % 4, '=')
    [System.Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($part)) | ConvertFrom-Json
}

function Assert-Status([string]$path, [string]$token, [int]$expected) {
    $headers = @{}
    if ($token) { $headers.Authorization = "Bearer $token" }
    $response = Invoke-WebRequest -Uri "$gateway$path" -Headers $headers -SkipHttpErrorCheck -TimeoutSec 15
    if ([int]$response.StatusCode -ne $expected) {
        throw "GET $path : attendu $expected, obtenu $($response.StatusCode)"
    }
}

$ready = $false
for ($attempt = 1; $attempt -le 60; $attempt++) {
    try {
        $null = Invoke-WebRequest -Uri "$issuer/.well-known/openid-configuration" -TimeoutSec 3
        $null = Invoke-WebRequest -Uri "$gateway/credit-service/actuator/health" -TimeoutSec 3
        $ready = $true
        break
    } catch { Start-Sleep -Seconds 3 }
}
if (!$ready) { throw 'Keycloak ou la passerelle ne repond pas' }

$passwordGrant = Request-Token @{
    grant_type = 'password'; client_id = 'ebank-angular'; username = 'client1'; password = 'client123'
}
if (!$passwordGrant.access_token -or !$passwordGrant.refresh_token) { throw 'Flux mot de passe incomplet' }
$access = Read-JwtPayload $passwordGrant.access_token
$refresh = Read-JwtPayload $passwordGrant.refresh_token
if ($access.iss -ne $issuer -or $access.realm_access.roles -notcontains 'CLIENT') { throw 'Claims du client incorrects' }
if ($refresh.sub -ne $access.sub -or $refresh.exp -le $refresh.iat) { throw 'Refresh Token incorrect' }
Write-Host "Password grant : access typ=$($access.typ), role=CLIENT, expires_in=$($passwordGrant.expires_in)s"
Write-Host "Refresh Token : typ=$($refresh.typ), refresh_expires_in=$($passwordGrant.refresh_expires_in)s"

$renewed = Request-Token @{ grant_type = 'refresh_token'; client_id = 'ebank-angular'; refresh_token = $passwordGrant.refresh_token }
$renewedAccess = Read-JwtPayload $renewed.access_token
if ($renewedAccess.sub -ne $access.sub) { throw 'Identite perdue au renouvellement' }
Write-Host 'Refresh grant : nouveau jeton valide'

$serviceGrant = Request-Token @{
    grant_type = 'client_credentials'; client_id = 'ebank-postman'; client_secret = 'ebank-demo-secret'
}
$serviceAccess = Read-JwtPayload $serviceGrant.access_token
if (!$serviceAccess.preferred_username.StartsWith('service-account-')) { throw 'Jeton de service attendu' }
Write-Host "Client credentials : $($serviceAccess.preferred_username), expires_in=$($serviceGrant.expires_in)s"

$adviserGrant = Request-Token @{
    grant_type = 'password'; client_id = 'ebank-angular'; username = 'conseiller'; password = 'conseiller123'
}
Assert-Status '/credit-service/credits/mine' '' 401
Assert-Status '/credit-service/credits/mine' $passwordGrant.access_token 200
Assert-Status '/credit-service/credits/stats' $passwordGrant.access_token 403
Assert-Status '/credit-service/credits/stats' $serviceGrant.access_token 403
Assert-Status '/credit-service/credits/stats' $adviserGrant.access_token 200
Write-Host 'Droits API : 401 sans jeton, 403 client/service, 200 conseiller'

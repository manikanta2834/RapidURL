param(
    [string]$BaseUrl = "http://localhost:8080"
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Net.Http

function Invoke-NoRedirectGet([string]$Url) {
    $handler = New-Object System.Net.Http.HttpClientHandler
    $handler.AllowAutoRedirect = $false
    $client = New-Object System.Net.Http.HttpClient($handler)
    try {
        $resp = $client.GetAsync($Url).GetAwaiter().GetResult()
        return [int]$resp.StatusCode
    } finally {
        $client.Dispose()
        $handler.Dispose()
    }
}

function Wait-ContainerHealthy([string]$Name, [int]$TimeoutSeconds = 45) {
    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        $health = docker inspect --format "{{.State.Health.Status}}" $Name 2>$null
        if ($health -eq "healthy") {
            return
        }
        Start-Sleep -Seconds 2
    }
    throw "Timed out waiting for $Name to become healthy"
}

Write-Host "1. Creating test short URL..."
$body = '{"longUrl":"https://github.com/manikanta2834/RapidURL","ttlDays":1}'
$created = Invoke-RestMethod -Method Post -Uri "$BaseUrl/api/v1/urls" -ContentType "application/json" -Body $body
$code = $created.code
Write-Host "   Created /$code"

Write-Host "2. Chaos Drill A: Stopping rapidurl-app-2 and sending 20 redirects..."
docker stop rapidurl-app-2 | Out-Null
try {
    for ($i = 1; $i -le 20; $i++) {
        $status = Invoke-NoRedirectGet "$BaseUrl/$code"
        if ($status -ne 302) {
            throw "Redirect $i failed during app-2 outage: HTTP $status"
        }
    }
    Write-Host "   PASS: 20/20 redirects returned 302 while app-2 was down."
} finally {
    docker start rapidurl-app-2 | Out-Null
    Wait-ContainerHealthy "rapidurl-app-2"
}

Write-Host "3. Chaos Drill B: Stopping rapidurl-redis and verifying PostgreSQL fallback..."
docker stop rapidurl-redis | Out-Null
try {
    $fallbackStatus = Invoke-NoRedirectGet "$BaseUrl/$code"
    if ($fallbackStatus -ne 302) {
        throw "Fallback redirect failed during Redis outage: HTTP $fallbackStatus"
    }
    Write-Host "   PASS: Redirect returned 302 via PostgreSQL fallback while Redis was down."
} finally {
    docker start rapidurl-redis | Out-Null
    Wait-ContainerHealthy "rapidurl-redis"
}

$recoveredStatus = Invoke-NoRedirectGet "$BaseUrl/$code"
if ($recoveredStatus -ne 302) {
    throw "Post-recovery redirect failed: HTTP $recoveredStatus"
}
Write-Host "All chaos drills and recovery checks passed!"

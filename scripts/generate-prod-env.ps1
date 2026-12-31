param(
    [string]$OutputPath = "$PSScriptRoot\..\.env.prod",
    [string]$BaseUrl = "https://short.example.com",
    [switch]$Force
)

$ErrorActionPreference = "Stop"

if ((Test-Path $OutputPath) -and -not $Force) {
    throw "Refusing to overwrite existing $OutputPath. Re-run with -Force to replace it."
}

function New-UrlSafeSecret([int]$ByteCount = 32) {
    $bytes = New-Object byte[] $ByteCount
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try {
        $rng.GetBytes($bytes)
    } finally {
        $rng.Dispose()
    }
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_')
}

$jwtSecret = New-UrlSafeSecret 36
$postgresPassword = New-UrlSafeSecret 24
$redisPassword = New-UrlSafeSecret 24
$ipHashSalt = New-UrlSafeSecret 24
$webhookSecret = New-UrlSafeSecret 24
$grafanaPassword = New-UrlSafeSecret 18

$content = @"
# Generated production environment (do NOT commit)
SPRING_PROFILES_ACTIVE=docker,prod
APP_BASE_URL=$BaseUrl
AUTH_COOKIE_SECURE=true
APP_CACHE_TTL_MINUTES=60
APP_NEGATIVE_CACHE_TTL_SECONDS=60

POSTGRES_DB=shortener
POSTGRES_USER=shortener
POSTGRES_PASSWORD=$postgresPassword
POSTGRES_HOST=postgres
POSTGRES_PORT=5432
POSTGRES_HOST_PORT=5433

REDIS_HOST=redis
REDIS_PORT=6379
REDIS_PASSWORD=$redisPassword

RATE_LIMIT_CREATE_LIMIT=30
RATE_LIMIT_CREATE_WINDOW_SECONDS=60
RATE_LIMIT_REDIRECT_LIMIT=300
RATE_LIMIT_REDIRECT_WINDOW_SECONDS=60
RATE_LIMIT_AUTH_LIMIT=10
RATE_LIMIT_AUTH_WINDOW_SECONDS=60

TRUSTED_PROXY_CIDRS=127.0.0.1/32,::1/128,172.16.0.0/12,10.0.0.0/8
ANALYTICS_IP_HASH_SALT=$ipHashSalt

ANALYTICS_STREAM_KEY=stream:clicks
ANALYTICS_CONSUMER_GROUP=analytics-group
ANALYTICS_DLQ_STREAM_KEY=stream:clicks:dlq
ANALYTICS_BATCH_SIZE=100
WEBHOOK_SIGNING_SECRET=$webhookSecret

AI_ENABLED=true
GEMINI_API_KEY=
GEMINI_MODEL=gemini-3.5-flash-lite

JWT_SECRET=$jwtSecret
JWT_ACCESS_TTL_MINUTES=15
REFRESH_TOKEN_TTL_DAYS=7

GRAFANA_ADMIN_USER=admin
GRAFANA_ADMIN_PASSWORD=$grafanaPassword

CLOUDFLARE_TUNNEL_TOKEN=
"@

$parentDir = Split-Path -Parent $OutputPath
if ($parentDir) {
    New-Item -ItemType Directory -Force -Path $parentDir | Out-Null
}
[System.IO.File]::WriteAllText($OutputPath, $content, (New-Object System.Text.UTF8Encoding($false)))
Write-Host "Generated production env file at: $OutputPath"
Write-Host "Next: set CLOUDFLARE_TUNNEL_TOKEN (and optional GEMINI_API_KEY), then run:"
Write-Host "  docker compose --env-file .env.prod -f docker-compose.yml -f docker-compose.prod.yml up -d --build"

param(
    [string]$BackupDir = "$PSScriptRoot\..\backups",
    [int]$RetentionDays = 7,
    [string]$SyncDir = ""
)

$ErrorActionPreference = "Stop"
New-Item -ItemType Directory -Force -Path $BackupDir | Out-Null

$timestamp = Get-Date -Format "yyyyMMdd-HHmmss"
$outFile = Join-Path $BackupDir "rapidurl-$timestamp.sql"
$containerTmp = "/tmp/rapidurl-$timestamp.sql"

$dbUser = if ($env:POSTGRES_USER) { $env:POSTGRES_USER } else { "shortener" }
$dbName = if ($env:POSTGRES_DB) { $env:POSTGRES_DB } else { "shortener" }
$dbPass = $env:POSTGRES_PASSWORD

Write-Host "Backing up PostgreSQL database '$dbName' to $outFile..."
$execArgs = @("exec")
if ($dbPass) { $execArgs += @("-e", "PGPASSWORD=$dbPass") }
$execArgs += @("rapidurl-postgres", "pg_dump", "-U", $dbUser, "-d", $dbName, "--clean", "--if-exists", "-f", $containerTmp)

& docker @execArgs
if ($LASTEXITCODE -ne 0) {
    throw "pg_dump failed with exit code $LASTEXITCODE"
}

# Copy directly from container to avoid PowerShell 5.1 Out-File UTF-8 BOM corruption in psql
docker cp "rapidurl-postgres:$containerTmp" $outFile
docker exec rapidurl-postgres rm -f $containerTmp | Out-Null

$hash = (Get-FileHash -Path $outFile -Algorithm SHA256).Hash.ToLowerInvariant()
$shaFile = "$outFile.sha256"
[System.IO.File]::WriteAllText($shaFile, "$hash  $(Split-Path -Leaf $outFile)`n", (New-Object System.Text.UTF8Encoding($false)))

if ($SyncDir -and -not [string]::IsNullOrWhiteSpace($SyncDir)) {
    New-Item -ItemType Directory -Force -Path $SyncDir | Out-Null
    Copy-Item -Path $outFile -Destination $SyncDir -Force
    Copy-Item -Path $shaFile -Destination $SyncDir -Force
    $syncCutoff = (Get-Date).AddDays(-$RetentionDays)
    Get-ChildItem -Path $SyncDir -Filter "rapidurl-*.sql*" | Where-Object { $_.LastWriteTime -lt $syncCutoff } | Remove-Item -Force
}

$cutoff = (Get-Date).AddDays(-$RetentionDays)
Get-ChildItem -Path $BackupDir -Filter "rapidurl-*.sql*" | Where-Object { $_.LastWriteTime -lt $cutoff } | Remove-Item -Force

Write-Host "Backup complete: $outFile (sha256: $hash)"

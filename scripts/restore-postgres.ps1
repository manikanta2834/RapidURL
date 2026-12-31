param(
    [Parameter(Mandatory = $true)]
    [string]$BackupFile
)

$ErrorActionPreference = "Stop"
if (-not (Test-Path $BackupFile)) {
    throw "Backup file not found: $BackupFile"
}

$dbUser = if ($env:POSTGRES_USER) { $env:POSTGRES_USER } else { "shortener" }
$dbName = if ($env:POSTGRES_DB) { $env:POSTGRES_DB } else { "shortener" }
$dbPass = $env:POSTGRES_PASSWORD
$containerTmp = "/tmp/rapidurl-restore.sql"

Write-Host "Restoring PostgreSQL database '$dbName' from $BackupFile..."
docker cp $BackupFile "rapidurl-postgres:$containerTmp"

$execArgs = @("exec")
if ($dbPass) { $execArgs += @("-e", "PGPASSWORD=$dbPass") }
$execArgs += @("rapidurl-postgres", "psql", "-U", $dbUser, "-d", $dbName, "-v", "ON_ERROR_STOP=1", "-f", $containerTmp)

& docker @execArgs
$restoreExit = $LASTEXITCODE
docker exec rapidurl-postgres rm -f $containerTmp | Out-Null

if ($restoreExit -ne 0) {
    throw "psql restore failed with exit code $restoreExit"
}

Write-Host "Restore complete."

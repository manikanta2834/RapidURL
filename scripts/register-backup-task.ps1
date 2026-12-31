param(
    [string]$TaskName = "RapidURL-Postgres-Backup",
    [string]$ScheduleTime = "02:30",
    [int]$RetentionDays = 7,
    [string]$SyncDir = ""
)

$ErrorActionPreference = "Stop"
$backupScript = (Resolve-Path "$PSScriptRoot\backup-postgres.ps1").Path

$argList = "-NoProfile -NonInteractive -ExecutionPolicy Bypass -File `"$backupScript`" -RetentionDays $RetentionDays"
if ($SyncDir -and -not [string]::IsNullOrWhiteSpace($SyncDir)) {
    $argList += " -SyncDir `"$SyncDir`""
}

$action = New-ScheduledTaskAction -Execute "powershell.exe" -Argument $argList
$trigger = New-ScheduledTaskTrigger -Daily -At $ScheduleTime
$settings = New-ScheduledTaskSettingsSet -StartWhenAvailable -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries

Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings -Force | Out-Null
Write-Host "Registered daily scheduled backup task '$TaskName' at $ScheduleTime (RetentionDays=$RetentionDays)."

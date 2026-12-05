$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$SchedulerDir = Join-Path $RootDir "scheduler-api"
$AdminWebDir = Join-Path $RootDir "admin-web"

Write-Host "Starting SmartCampus Scheduler API and Admin Web in separate PowerShell windows..."

Start-Process powershell.exe -WorkingDirectory $SchedulerDir -ArgumentList @(
    "-NoExit",
    "-Command",
    "& .\.venv\Scripts\uvicorn.exe main:app --host 127.0.0.1 --port 8000 --reload"
)

Start-Process powershell.exe -WorkingDirectory $AdminWebDir -ArgumentList @(
    "-NoExit",
    "-Command",
    "`$env:PATH = 'C:\Program Files\nodejs;' + `$env:PATH; npm run dev"
)

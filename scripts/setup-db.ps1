param(
    [string]$MySqlBin = "C:\Program Files\MySQL\MySQL Server 9.3\bin\mysql.exe",
    [string]$Username = $env:DB_USERNAME
)

if (-not $Username) {
    $Username = Read-Host "Enter MySQL username (default: root)"
    if (-not $Username) { $Username = "root" }
}

if (-not (Test-Path $MySqlBin)) {
    $cmd = Get-Command mysql -ErrorAction SilentlyContinue
    if ($cmd) {
        $MySqlBin = $cmd.Source
    } else {
        Write-Error "mysql.exe not found. Please install MySQL or pass -MySqlBin path."
        exit 1
    }
}

$SchemaFile = Join-Path $PSScriptRoot "..\database\schema.sql"
if (-not (Test-Path $SchemaFile)) {
    Write-Error "Schema file not found at $SchemaFile"
    exit 1
}

Write-Host "Applying schema from $SchemaFile using user '$Username'..." -ForegroundColor Cyan
Get-Content $SchemaFile -Raw | & $MySqlBin -u $Username -p
if ($LASTEXITCODE -eq 0) {
    Write-Host "Database 'careerpilot_ai' initialized successfully." -ForegroundColor Green
} else {
    Write-Error "Failed to initialize database."
    exit $LASTEXITCODE
}


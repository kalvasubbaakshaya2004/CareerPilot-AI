$RootDir = Split-Path -Parent $PSScriptRoot
$EnvFile = Join-Path $RootDir ".env"

if (Test-Path $EnvFile) {
    Get-Content $EnvFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
            $parts = $line.Split("=", 2)
            $key = $parts[0].Trim()
            $val = $parts[1].Trim()
            [Environment]::SetEnvironmentVariable($key, $val, "Process")
        }
    }
}

$FrontendDir = Join-Path $RootDir "frontend"
$StreamlitExe = Join-Path $FrontendDir ".venv\Scripts\streamlit.exe"

if (-not (Test-Path $StreamlitExe)) {
    Write-Error "Streamlit virtual environment not found at $StreamlitExe. Run: python -m venv frontend\.venv; frontend\.venv\Scripts\pip install -r frontend\requirements.txt"
    exit 1
}

Push-Location $FrontendDir
try {
    & $StreamlitExe run app.py --server.port 8501
} finally {
    Pop-Location
}


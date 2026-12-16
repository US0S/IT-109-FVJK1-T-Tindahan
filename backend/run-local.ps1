$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot

$existingListener = @(Get-NetTCPConnection -LocalPort 3002 -State Listen -ErrorAction SilentlyContinue)
if ($existingListener.Count -gt 0) {
  $ownerId = $existingListener[0].OwningProcess
  try {
    $health = Invoke-WebRequest `
      -Uri 'http://127.0.0.1:3002/api/campus-events/published' `
      -UseBasicParsing `
      -TimeoutSec 5 `
      -ErrorAction Stop
  }
  catch {
    throw "Port 3002 is occupied by PID $ownerId, but the backend health check failed: $($_.Exception.Message)"
  }

  if ($health.StatusCode -eq 200) {
    Write-Host 'Backend is already running on http://127.0.0.1:3002; using the existing instance.'
    return
  }

  throw "Port 3002 is occupied by PID $ownerId, but it is not responding as the backend."
}

$envFile = Join-Path (Split-Path -Parent $PSScriptRoot) '.env'
if (Test-Path -LiteralPath $envFile) {
  foreach ($line in Get-Content -LiteralPath $envFile) {
    $trimmedLine = $line.Trim()
    if ([string]::IsNullOrWhiteSpace($trimmedLine) -or $trimmedLine.StartsWith('#')) {
      continue
    }

    if ($trimmedLine -match '^([A-Za-z_][A-Za-z0-9_]*)\s*=\s*(.*)$') {
      $name = $matches[1]
      $value = $matches[2].Trim()
      if ($value.Length -ge 2) {
        $first = $value.Substring(0, 1)
        $last = $value.Substring($value.Length - 1, 1)
        if (($first -eq '"' -and $last -eq '"') -or ($first -eq "'" -and $last -eq "'")) {
          $value = $value.Substring(1, $value.Length - 2)
        }
      }

      if ([string]::IsNullOrWhiteSpace([Environment]::GetEnvironmentVariable($name, 'Process'))) {
        [Environment]::SetEnvironmentVariable($name, $value, 'Process')
      }
    }
    else {
      throw "Invalid .env entry: $trimmedLine"
    }
  }
}

function Read-RequiredSecret {
  param([Parameter(Mandatory = $true)][string]$Prompt)

  $secureValue = Read-Host $Prompt -AsSecureString
  if ($secureValue.Length -eq 0) {
    throw "$Prompt cannot be empty."
  }

  $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secureValue)
  try {
    return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
  }
  finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
  }
}

function Test-Placeholder {
  param([string]$Value)

  return [string]::IsNullOrWhiteSpace($Value) -or $Value -match '^(replace-with|change-me|your-)'
}

if (Test-Placeholder $env:DB_PASSWORD) {
  $env:DB_PASSWORD = Read-RequiredSecret 'Local PostgreSQL password'
}

if ($env:SEED_DEMO_DATA -ine 'false') {
  if (Test-Placeholder $env:SEED_SUPER_ADMIN_PASSWORD) {
    $env:SEED_SUPER_ADMIN_PASSWORD = Read-RequiredSecret 'Demo super-admin password'
  }
  if (Test-Placeholder $env:SEED_ORGANIZER_PASSWORD) {
    $env:SEED_ORGANIZER_PASSWORD = Read-RequiredSecret 'Demo organizer password'
  }
  if (Test-Placeholder $env:SEED_ATTENDEE_PASSWORD) {
    $env:SEED_ATTENDEE_PASSWORD = Read-RequiredSecret 'Demo attendee password'
  }
}

if (Test-Placeholder $env:JWT_SECRET) {
  $secretBytes = New-Object byte[] 32
  $random = [Security.Cryptography.RandomNumberGenerator]::Create()
  try {
    $random.GetBytes($secretBytes)
  }
  finally {
    $random.Dispose()
  }
  $env:JWT_SECRET = [Convert]::ToBase64String($secretBytes)
}
elseif ([Text.Encoding]::UTF8.GetByteCount($env:JWT_SECRET) -lt 32) {
  throw 'JWT_SECRET must be at least 32 UTF-8 bytes. Update it in .env.'
}

& .\mvnw.cmd spring-boot:run

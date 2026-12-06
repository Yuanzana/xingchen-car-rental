# 一键启动本地开发环境（Windows PowerShell）
# 用法（在项目根目录）： powershell -ExecutionPolicy Bypass -File scripts\dev-up.ps1
# 说明：脚本内不写死中文路径，全部基于 $PSScriptRoot 推导，避免编码问题

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot

# 某些终端里同时存在 HTTPS_PROXY 和 https_proxy（大小写重复），
# 会让 Start-Process 报 "已添加项。字典中的关键字..."，这里先清掉重复项
foreach ($name in 'https_proxy','HTTPS_PROXY','http_proxy','HTTP_PROXY') {
    Remove-Item "Env:$name" -ErrorAction SilentlyContinue
}

function Test-Port($port) {
    return [bool](Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue)
}

Write-Host "[1/3] Redis (docker) ..."
Push-Location $root
docker compose -f docker-compose.infra.yml up -d
Pop-Location

if (-not (Test-Port 3306)) {
    Write-Host "WARN: MySQL 3306 is not listening. Start the MySQL service first."
}

Write-Host "[2/3] Backend (8080) ..."
if (Test-Port 8080) {
    Write-Host "  already running"
} else {
    $jar = Join-Path $root 'backend\target\car-rental-backend-0.1.0.jar'
    if (-not (Test-Path $jar)) {
        Write-Host "  building jar ..."
        Push-Location (Join-Path $root 'backend')
        mvn -B -DskipTests package
        Pop-Location
    }
    Start-Process -FilePath 'java' -ArgumentList '-jar', "`"$jar`"" `
        -WorkingDirectory (Join-Path $root 'backend') `
        -RedirectStandardOutput (Join-Path $root 'backend\app.log') `
        -RedirectStandardError (Join-Path $root 'backend\app.err.log') `
        -WindowStyle Hidden
    Write-Host "  started, log: backend\app.log"
}

Write-Host "[3/3] AI service (8000) ..."
if (Test-Port 8000) {
    Write-Host "  already running"
} else {
    $ai = Join-Path $root 'ai-service'
    Start-Process -FilePath 'python' -ArgumentList '-m', 'uvicorn', 'app.main:app', '--host', '127.0.0.1', '--port', '8000' `
        -WorkingDirectory $ai `
        -RedirectStandardOutput (Join-Path $ai 'ai.log') `
        -RedirectStandardError (Join-Path $ai 'ai.err.log') `
        -WindowStyle Hidden
    Write-Host "  started, log: ai-service\ai.log"
}

Write-Host ""
Write-Host "Waiting for health checks ..."
Start-Sleep -Seconds 12
try { (Invoke-WebRequest http://localhost:8080/api/health -UseBasicParsing -TimeoutSec 5).Content } catch { Write-Host "backend not ready" }
try { (Invoke-WebRequest http://127.0.0.1:8000/v1/health -UseBasicParsing -TimeoutSec 5).Content } catch { Write-Host "ai-service not ready" }

Write-Host ""
Write-Host "Frontend: cd frontend; npm run dev  ->  http://localhost:5173"

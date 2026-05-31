# ============================================================
#  AI Chatbot Platform — Local Startup Script (No Docker)
#  Run this from the project root directory
# ============================================================
#  Services started:
#    1. NLP Service  → http://localhost:8000
#    2. Backend      → http://localhost:8080
#    3. Frontend     → http://localhost:3000
# ============================================================

$ErrorActionPreference = "Continue"
$ROOT = $PSScriptRoot

# ── ANSI colours ─────────────────────────────────────────────
function Write-Step  { param($msg) Write-Host "`n🔷 $msg" -ForegroundColor Cyan }
function Write-Ok    { param($msg) Write-Host "   ✅ $msg" -ForegroundColor Green }
function Write-Warn  { param($msg) Write-Host "   ⚠️  $msg" -ForegroundColor Yellow }
function Write-Fail  { param($msg) Write-Host "   ❌ $msg" -ForegroundColor Red }

# ── Locate Java 21 bundled with VS Code redhat.java extension ──
function Find-Java {
    $vscode = "$env:USERPROFILE\.vscode\extensions"
    $candidates = @(
        "redhat.java-1.54.0-win32-x64",
        "redhat.java-1.53.0-win32-x64",
        "redhat.java-1.52.0-win32-x64",
        "redhat.java-1.51.0-win32-x64"
    )
    foreach ($c in $candidates) {
        $jre = Get-ChildItem "$vscode\$c\jre" -ErrorAction SilentlyContinue | Select-Object -First 1
        if ($jre) {
            $java = "$($jre.FullName)\bin\java.exe"
            if (Test-Path $java) { return $java }
        }
    }
    # Fallback: search all redhat.java extensions
    $found = Get-ChildItem "$vscode\redhat.java-*\jre\*\bin\java.exe" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($found) { return $found.FullName }
    return $null
}

Write-Host ""
Write-Host "╔══════════════════════════════════════════════╗" -ForegroundColor Magenta
Write-Host "║    AI Chatbot Platform — Local Launcher      ║" -ForegroundColor Magenta
Write-Host "╚══════════════════════════════════════════════╝" -ForegroundColor Magenta

# ── 1. Check Java ─────────────────────────────────────────────
Write-Step "Locating Java 21..."
$JAVA = Find-Java
if (-not $JAVA) {
    Write-Fail "Java 21 not found. Install VS Code + redhat.java extension, or set JAVA_HOME."
    exit 1
}
Write-Ok "Java: $JAVA"

# ── 2. Check Python ───────────────────────────────────────────
Write-Step "Checking Python..."
$PY = (Get-Command python -ErrorAction SilentlyContinue)?.Source
if (-not $PY) { Write-Fail "Python not found on PATH."; exit 1 }
$pyVersion = & python --version 2>&1
Write-Ok "Python: $pyVersion"

# ── 3. Check Node / npm ───────────────────────────────────────
Write-Step "Checking Node.js..."
$NODE_VERSION = cmd /c "node --version" 2>&1
$NPM_VERSION  = cmd /c "npm --version" 2>&1
Write-Ok "Node $NODE_VERSION  |  npm $NPM_VERSION"

# ── 4. Install Python deps if needed ──────────────────────────
Write-Step "Checking Python NLP dependencies..."
$spacyOk = (python -c "import spacy; spacy.load('en_core_web_md')" 2>&1) -notmatch "error|Error|No module"
if (-not $spacyOk) {
    Write-Warn "Installing spaCy + model (one-time, ~50MB)..."
    pip install spacy --quiet
    python -m spacy download en_core_web_md
}
Write-Ok "spaCy + en_core_web_md ready"

# ── 5. Install npm packages if needed ─────────────────────────
Write-Step "Checking frontend dependencies..."
if (-not (Test-Path "$ROOT\frontend\node_modules")) {
    Write-Warn "Running npm install (first time only)..."
    cmd /c "cd /d `"$ROOT\frontend`" && npm install --silent"
}
Write-Ok "Frontend node_modules ready"

# ── 6. Build backend JAR ──────────────────────────────────────
Write-Step "Building Spring Boot backend JAR..."
$MVN_JAR  = "$ROOT\backend\.mvn\wrapper\maven-wrapper.jar"
$MVN_BASE = "$ROOT\backend"
& $JAVA "-Dmaven.multiModuleProjectDirectory=$MVN_BASE" -cp $MVN_JAR `
    org.apache.maven.wrapper.MavenWrapperMain `
    "-f" "$MVN_BASE\pom.xml" "package" "-DskipTests" "-q" "--no-transfer-progress"
if ($LASTEXITCODE -ne 0) { Write-Fail "Maven build failed!"; exit 1 }
$JAR_FILE = Get-ChildItem "$ROOT\backend\target\*.jar" | Where-Object { $_.Name -notmatch "sources|javadoc" } | Select-Object -First 1
Write-Ok "JAR built: $($JAR_FILE.Name)"

# ── 7. Start NLP Service ──────────────────────────────────────
Write-Step "Starting NLP Service (FastAPI) on port 8000..."
$nlpLog = "$ROOT\logs\nlp.log"
New-Item -ItemType Directory -Path "$ROOT\logs" -Force | Out-Null
$nlpProc = Start-Process python `
    -ArgumentList "-m uvicorn main:app --host 127.0.0.1 --port 8000 --log-level warning" `
    -WorkingDirectory "$ROOT\nlp-service" `
    -RedirectStandardOutput $nlpLog `
    -RedirectStandardError "$ROOT\logs\nlp-err.log" `
    -PassThru -WindowStyle Hidden
Write-Ok "NLP Service PID $($nlpProc.Id) | Log: logs\nlp.log"

# ── 8. Start Backend ──────────────────────────────────────────
Write-Step "Starting Spring Boot Backend on port 8080..."
$backendLog = "$ROOT\logs\backend.log"
# Create data dir for H2 file DB
New-Item -ItemType Directory -Path "$ROOT\backend\data" -Force | Out-Null
$backendProc = Start-Process $JAVA `
    -ArgumentList "-jar `"$($JAR_FILE.FullName)`" --spring.profiles.active=local" `
    -WorkingDirectory "$ROOT\backend" `
    -RedirectStandardOutput $backendLog `
    -RedirectStandardError "$ROOT\logs\backend-err.log" `
    -PassThru -WindowStyle Hidden
Write-Ok "Backend PID $($backendProc.Id) | Log: logs\backend.log"

# ── 9. Start Frontend Dev Server ──────────────────────────────
Write-Step "Starting React Frontend on port 3000..."
$frontendLog = "$ROOT\logs\frontend.log"
$frontendProc = Start-Process cmd `
    -ArgumentList "/c npm run dev -- --port 3000" `
    -WorkingDirectory "$ROOT\frontend" `
    -RedirectStandardOutput $frontendLog `
    -RedirectStandardError "$ROOT\logs\frontend-err.log" `
    -PassThru -WindowStyle Hidden
Write-Ok "Frontend PID $($frontendProc.Id) | Log: logs\frontend.log"

# ── 10. Wait for services to be ready ─────────────────────────
Write-Step "Waiting for all services to become healthy..."
$maxWait = 60   # seconds
$interval = 3

function Wait-Service {
    param($name, $url, $maxWait, $interval)
    $elapsed = 0
    while ($elapsed -lt $maxWait) {
        try {
            $r = Invoke-WebRequest -Uri $url -UseBasicParsing -TimeoutSec 2 -ErrorAction Stop
            if ($r.StatusCode -eq 200) { return $true }
        } catch {}
        Start-Sleep -Seconds $interval
        $elapsed += $interval
        Write-Host "   ⏳ Waiting for $name... ($elapsed s)" -ForegroundColor Gray
    }
    return $false
}

$nlpReady     = Wait-Service "NLP Service" "http://localhost:8000/health" $maxWait $interval
$backendReady = Wait-Service "Backend"     "http://localhost:8080/actuator/health" $maxWait $interval
$frontendReady= Wait-Service "Frontend"   "http://localhost:3000" $maxWait $interval

# ── 11. Summary ───────────────────────────────────────────────
Write-Host ""
Write-Host "╔══════════════════════════════════════════════╗" -ForegroundColor $(if ($nlpReady -and $backendReady -and $frontendReady) { "Green" } else { "Yellow" })
Write-Host "║              SERVICE STATUS                  ║"
Write-Host "╠══════════════════════════════════════════════╣"
Write-Host "║  NLP Service  → http://localhost:8000   $(if ($nlpReady)     {'✅'} else {'❌'})  ║"
Write-Host "║  Backend API  → http://localhost:8080   $(if ($backendReady) {'✅'} else {'❌'})  ║"
Write-Host "║  Frontend UI  → http://localhost:3000   $(if ($frontendReady){'✅'} else {'❌'})  ║"
Write-Host "║  H2 Console   → http://localhost:8080/h2-console     ║"
Write-Host "╚══════════════════════════════════════════════╝"

if ($nlpReady -and $backendReady -and $frontendReady) {
    Write-Host "`n🚀 All systems GO! Open http://localhost:3000 in your browser." -ForegroundColor Green
    Write-Host "   PIDs: NLP=$($nlpProc.Id)  Backend=$($backendProc.Id)  Frontend=$($frontendProc.Id)" -ForegroundColor Gray
    Write-Host "   Logs: $ROOT\logs\" -ForegroundColor Gray
    Write-Host "   Press Ctrl+C or run .\stop-local.ps1 to stop all services.`n" -ForegroundColor Gray
    # Open browser automatically
    Start-Process "http://localhost:3000"
} else {
    Write-Warn "Some services failed to start. Check log files in: $ROOT\logs\"
    if (-not $nlpReady)     { Write-Fail "NLP: check logs\nlp-err.log" }
    if (-not $backendReady) { Write-Fail "Backend: check logs\backend-err.log" }
    if (-not $frontendReady){ Write-Fail "Frontend: check logs\frontend-err.log" }
}

# Keep the script alive so user can Ctrl+C
Write-Host "Press any key to stop all services..." -ForegroundColor Yellow
$null = $Host.UI.RawUI.ReadKey("NoEcho,IncludeKeyDown")
$nlpProc.Kill()
$backendProc.Kill()
$frontendProc.Kill()
Write-Host "All services stopped." -ForegroundColor Cyan

# Stop all local AI Chatbot services
Write-Host "Stopping all AI Chatbot Platform services..." -ForegroundColor Cyan

# Kill by port
@(8000, 8080, 3000) | ForEach-Object {
    $port = $_
    $conn = netstat -ano | Select-String ":$port " | Select-Object -First 1
    if ($conn) {
        $pid_ = ($conn -split "\s+")[-1]
        try { Stop-Process -Id $pid_ -Force -ErrorAction SilentlyContinue; Write-Host "  Stopped process on port $port (PID $pid_)" -ForegroundColor Green }
        catch { Write-Host "  Could not stop port $port" -ForegroundColor Yellow }
    }
}

Write-Host "Done." -ForegroundColor Green

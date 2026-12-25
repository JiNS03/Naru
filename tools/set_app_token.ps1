# 앱 토큰(APP_TOKEN)을 새로 만들어 프록시와 local.properties 에 똑같이 넣고, 프록시를 한 번 불러 확인한다.
# 토큰은 화면에 출력하지 않는다.
#
# 사용법 (저장소 폴더에서):
#   powershell -ExecutionPolicy Bypass -File tools\set_app_token.ps1
#     바로 바꾼다. 옛 토큰을 넣은 앱(이미 배포한 APK)은 그 순간부터 버스 정보를 못 받는다. 배포 전에만 쓴다.
#
# 배포한 뒤 토큰을 바꿀 때 (기존 사용자 앱이 멈추지 않게 두 단계로):
#   1) ... set_app_token.ps1 -Next
#        새 토큰을 프록시의 APP_TOKEN_NEXT 와 local.properties 에 넣는다. 프록시는 옛 토큰과 새 토큰을 둘 다 받는다.
#        이 상태로 새 버전 APK 를 만들어 배포한다.
#   2) 사용자들이 업데이트한 뒤 (몇 주 뒤): ... set_app_token.ps1 -Promote
#        local.properties 의 새 토큰을 APP_TOKEN 으로 옮기고 APP_TOKEN_NEXT 를 지운다. 이때부터 옛 토큰은 거절된다.
param([switch]$Next, [switch]$Promote)

$ErrorActionPreference = "Stop"
$root = Resolve-Path (Join-Path $PSScriptRoot "..")
$proxyUrl = "https://daejeon-transit-proxy.naru-transit.workers.dev/"

trap {
    Write-Host ""
    Write-Host "오류로 멈췄어요: $($_.Exception.Message)" -ForegroundColor Red
    Read-Host "엔터를 누르면 창이 닫혀요"
    exit 1
}

if ($Promote) {
    $props = Join-Path $root "local.properties"
    $line = Get-Content $props | Where-Object { $_ -match '^proxy\.appToken=' } | Select-Object -First 1
    if (-not $line) { throw "local.properties 에 proxy.appToken 이 없어요" }
    $token = $line.Substring("proxy.appToken=".Length).Trim()
    Push-Location (Join-Path $root "proxy")
    try {
        Write-Host "1/2 새 토큰을 APP_TOKEN 으로 옮기는 중…"
        $token | npx wrangler secret put APP_TOKEN | Out-Host
        Write-Host "2/2 APP_TOKEN_NEXT 지우는 중…"
        npx wrangler secret delete APP_TOKEN_NEXT --force | Out-Host
    } finally { Pop-Location }
    Remove-Variable token, line
    Write-Host "끝났어요. 이제 옛 토큰은 거절돼요." -ForegroundColor Green
    Read-Host "엔터를 누르면 창이 닫혀요"
    exit 0
}

# 1. 새 토큰 (보안용 난수 32바이트 → 64자)
$bytes = New-Object byte[] 32
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$token = ($bytes | ForEach-Object { $_.ToString("x2") }) -join ""

# 2. 프록시에 등록
Write-Host "1/3 프록시에 토큰 등록 중…"
Push-Location (Join-Path $root "proxy")
$secretName = if ($Next) { "APP_TOKEN_NEXT" } else { "APP_TOKEN" }
try { $token | npx wrangler secret put $secretName | Out-Host } finally { Pop-Location }

# 3. local.properties 에 같은 값 (기존 proxy 줄은 지우고 다시 씀)
Write-Host "2/3 local.properties 갱신 중…"
$props = Join-Path $root "local.properties"
$lines = @(Get-Content $props | Where-Object { $_ -notmatch '^proxy\.(baseUrl|appToken)=' })
$lines += "proxy.baseUrl=$proxyUrl"
$lines += "proxy.appToken=$token"
[IO.File]::WriteAllLines($props, $lines)

# 4. 확인 (반영에 몇 초 걸릴 수 있어 잠깐 기다린다)
Write-Host "3/3 프록시 확인 중…"
Start-Sleep -Seconds 5
try {
    $r = Invoke-RestMethod "${proxyUrl}arrivals?stopId=43210" -Headers @{ "X-App-Token" = $token }
    Write-Host ""
    Write-Host "성공! 정류장: $($r.stopName), 도착 예정 버스 $(@($r.arrivals).Count)대" -ForegroundColor Green
    Write-Host "Claude에게 '프록시 됐어'라고 알려 주세요."
} catch {
    $resp = $_.Exception.Response
    $body = if ($resp) { (New-Object IO.StreamReader($resp.GetResponseStream())).ReadToEnd() } else { $_.Exception.Message }
    Write-Host ""
    Write-Host "확인 실패: $body" -ForegroundColor Yellow
    Write-Host "이 줄을 Claude에게 보내 주세요."
}
Remove-Variable token, bytes
Read-Host "엔터를 누르면 창이 닫혀요"

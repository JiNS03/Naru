# 대전 버스 API 4종의 실제 응답을 받아 proxy/test/fixtures/ 에 저장한다 (T05~T08 테스트용).
# 인증키는 입력받아 요청에만 쓰고, 저장하는 파일에서는 REDACTED 로 지운다. 키를 이 파일에 적지 말 것.
#
# 사용법 (저장소 폴더에서, 직접 연 PowerShell 창에서):
#   powershell -ExecutionPolicy Bypass -File tools\fetch_bus_samples.ps1
#
# 근거: 공공데이터포털 15157920(arrive), 15157895(stationinfo), 15157896(busRouteInfo), 15157881(busposinfo)
#       상세 페이지의 오퍼레이션·요청변수 (2026-12-05 확인)

$ErrorActionPreference = "Stop"
$base = "https://apis.data.go.kr/6300000"
$outDir = Join-Path $PSScriptRoot "..\proxy\test\fixtures"
New-Item -ItemType Directory -Force $outDir | Out-Null
$utf8 = New-Object System.Text.UTF8Encoding $false

trap {
    Write-Host ""
    Write-Host "오류로 멈췄어요: $($_.Exception.Message)" -ForegroundColor Red
    Read-Host "엔터를 누르면 창이 닫혀요"
    exit 1
}

# 키를 붙여 넣을 때 딸려 온 줄바꿈·공백 때문에 다음 입력이 건너뛰어지지 않도록 다듬고, 빈 값이면 다시 묻는다.
do { $key = (Read-Host "공공데이터포털 일반 인증키(Decoding)").Trim() } while (-not $key)
do {
    $ars = (Read-Host "정류장 표지판의 5자리 번호(ARS)").Trim()
    if ($ars -notmatch '^\d{5}$') { Write-Host "숫자 5자리로 넣어 주세요 (입력: '$ars')" -ForegroundColor Yellow }
} while ($ars -notmatch '^\d{5}$')
$encKey = [uri]::EscapeDataString($key)

function Save-Sample([string]$name, [string]$path, [hashtable]$params) {
    $query = ($params.GetEnumerator() | ForEach-Object { "$($_.Key)=$([uri]::EscapeDataString([string]$_.Value))" }) -join "&"
    $url = "$base/$path`?serviceKey=$encKey&$query"
    $tmp = [System.IO.Path]::GetTempFileName()
    try {
        Invoke-WebRequest -Uri $url -UseBasicParsing -OutFile $tmp -TimeoutSec 20
        $text = [System.IO.File]::ReadAllText($tmp, $utf8)
    } catch {
        $text = "<!-- 요청 실패: $($_.Exception.Message) -->"
    } finally {
        Remove-Item $tmp -ErrorAction SilentlyContinue
    }
    $text = $text.Replace($key, "REDACTED").Replace($encKey, "REDACTED")
    $file = Join-Path $outDir $name
    [System.IO.File]::WriteAllText($file, $text, $utf8)
    $preview = ($text -replace '\s+', ' ')
    if ($preview.Length -gt 160) { $preview = $preview.Substring(0, 160) + "…" }
    Write-Host "저장: proxy\test\fixtures\$name"
    Write-Host "      $preview"
    return $text
}

# 1. 표지판 번호로 도착정보, 정류소정보
$arr = Save-Sample "arrivals-by-ars.xml" "arrive/getArrInfoByUid" @{ arsId = $ars }
$st  = Save-Sample "station-by-ars.xml" "stationinfo/getStationByUid" @{ arsId = $ars }

# 2. 응답에서 7자리 정류소ID를 찾으면 그걸로도 도착정보를 받는다 (프록시가 지금 쓰는 방식)
$stopId = $null
foreach ($t in @($st, $arr)) {
    $m = [regex]::Match($t, '<BUS_NODE_ID>\s*(\d{7})\s*<')
    if ($m.Success) { $stopId = $m.Groups[1].Value; break }
}
if ($stopId) {
    Write-Host "7자리 정류소ID: $stopId"
    Save-Sample "arrivals-real.xml" "arrive/getArrInfoByStopID" @{ BusStopID = $stopId } | Out-Null
} else {
    Write-Host "응답에서 7자리 정류소ID를 찾지 못했어요. arrivals-by-ars.xml 로 진행합니다."
}

# 3. 전체 노선 목록, 그리고 첫 노선의 경유 정류소와 버스 위치
$routes = Save-Sample "routes-all.xml" "busRouteInfo/getRouteInfoAll" @{ reqPage = "1" }
$rm = [regex]::Match($routes, '<ROUTE_CD>\s*(\d+)\s*<')
if ($rm.Success) {
    $routeId = $rm.Groups[1].Value
    Write-Host "예시 노선ID: $routeId"
    Save-Sample "route-stops.xml" "busRouteInfo/getStaionByRoute" @{ busRouteId = $routeId } | Out-Null
    Save-Sample "bus-positions.xml" "busposinfo/getBusPosByRtid" @{ busRouteId = $routeId } | Out-Null
} else {
    Write-Host "노선 목록에서 노선ID를 찾지 못했어요. 노선·위치 응답은 건너뜁니다."
}

# 4. 오류 응답 예시: 일부러 틀린 키로 한 번 요청
$realKey = $key; $realEnc = $encKey
$key = "INVALID_KEY_FOR_TEST"; $encKey = $key
Save-Sample "arrivals-bad-key.xml" "arrive/getArrInfoByUid" @{ arsId = $ars } | Out-Null
$key = $realKey; $encKey = $realEnc

Remove-Variable key, encKey, realKey, realEnc
$leak = Select-String -Path (Join-Path $outDir "*.xml") -Pattern "serviceKey=" -SimpleMatch
if ($leak) { Write-Warning "파일에 serviceKey 가 남아 있어요. 커밋하기 전에 확인하세요: $($leak.Path -join ', ')" }
Write-Host "끝. 받은 파일을 Claude에게 알려 주세요 (키는 보내지 마세요)."
Read-Host "엔터를 누르면 창이 닫혀요"

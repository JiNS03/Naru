# 대전 버스 전체 노선과 노선별 경유 정류장을 받아 data/bus/raw/ 에 저장한다 (T06~T08 앱 내장 데이터용).
# 받은 뒤 tools/bus_network_to_json.py 로 app/src/main/assets/bus_network.json 을 만든다.
# 인증키는 입력받아 요청에만 쓰고, 저장 파일에서는 REDACTED 로 지운다. raw 폴더는 git 에 올리지 않는다.
#
# 사용법 (저장소 폴더에서, 직접 연 PowerShell 창에서):
#   powershell -ExecutionPolicy Bypass -File tools\fetch_bus_network.ps1
#
# 근거: 공공데이터포털 15157896 노선정보조회 getRouteInfoAll(reqPage), getStaionByRouteAll(reqPage)

$ErrorActionPreference = "Stop"
$base = "https://apis.data.go.kr/6300000/busRouteInfo"
$outDir = Join-Path $PSScriptRoot "..\data\bus\raw"
New-Item -ItemType Directory -Force $outDir | Out-Null
Get-ChildItem $outDir -Filter *.xml | Remove-Item
$utf8 = New-Object System.Text.UTF8Encoding $false

trap {
    Write-Host ""
    Write-Host "오류로 멈췄어요: $($_.Exception.Message)" -ForegroundColor Red
    Read-Host "엔터를 누르면 창이 닫혀요"
    exit 1
}

do { $key = (Read-Host "공공데이터포털 일반 인증키(Decoding)").Trim() } while (-not $key)
$encKey = [uri]::EscapeDataString($key)

function Get-Page([string]$op, [int]$page) {
    $url = "$base/$op`?serviceKey=$encKey&reqPage=$page"
    $tmp = [System.IO.Path]::GetTempFileName()
    try {
        for ($try = 1; $try -le 3; $try++) {
            try {
                Invoke-WebRequest -Uri $url -UseBasicParsing -OutFile $tmp -TimeoutSec 30
                break
            } catch {
                if ($try -eq 3) { throw }
                Start-Sleep -Seconds 2
            }
        }
        $text = [System.IO.File]::ReadAllText($tmp, $utf8)
    } finally {
        Remove-Item $tmp -ErrorAction SilentlyContinue
    }
    $text = $text.Replace($key, "REDACTED").Replace($encKey, "REDACTED")
    if ($text -notmatch '<headerCd>0</headerCd>') {
        $head = ($text -replace '\s+', ' ')
        if ($head.Length -gt 200) { $head = $head.Substring(0, 200) }
        throw "$op $page 페이지 응답이 정상이 아니에요: $head"
    }
    [System.IO.File]::WriteAllText((Join-Path $outDir ("{0}-{1:D3}.xml" -f $op, $page)), $text, $utf8)
    return $text
}

function Get-AllPages([string]$op, [string]$label) {
    $first = Get-Page $op 1
    $pages = [int]([regex]::Match($first, '<itemPageCnt>(\d+)</itemPageCnt>').Groups[1].Value)
    $count = [regex]::Match($first, '<itemCnt>(\d+)</itemCnt>').Groups[1].Value
    Write-Host "$label : 전체 $count 건, $pages 페이지"
    for ($p = 2; $p -le $pages; $p++) {
        Write-Progress -Activity $label -Status "$p / $pages" -PercentComplete ($p * 100 / $pages)
        Get-Page $op $p | Out-Null
        Start-Sleep -Milliseconds 150   # 원본 서버에 무리를 주지 않게
    }
    Write-Progress -Activity $label -Completed
}

Get-AllPages "getRouteInfoAll" "노선 목록"
Get-AllPages "getStaionByRouteAll" "노선별 경유 정류장"

Remove-Variable key, encKey
$leak = Select-String -Path (Join-Path $outDir "*.xml") -Pattern "serviceKey=" -SimpleMatch
if ($leak) { Write-Warning "파일에 serviceKey 가 남아 있어요: $($leak.Path -join ', ')" }
$n = (Get-ChildItem $outDir -Filter *.xml).Count
Write-Host ""
Write-Host "끝. data\bus\raw 에 $n 개 파일을 저장했어요. Claude에게 '노선 데이터 받았어'라고 알려 주세요." -ForegroundColor Green
Read-Host "엔터를 누르면 창이 닫혀요"

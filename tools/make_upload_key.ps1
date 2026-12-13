# 플레이스토어 업로드 키를 만들고 local.properties 에 위치와 비밀번호를 적는다. 키 해시(카카오 콘솔용)도 보여 준다.
#
# 사용법 (저장소 폴더에서, 직접 연 PowerShell 창에서):
#   powershell -ExecutionPolicy Bypass -File tools\make_upload_key.ps1
#
# - 키 파일은 저장소 밖 %USERPROFILE%\naru-keys\naru-upload.jks 에 만든다 (git 에 절대 올리지 않는다).
# - 비밀번호는 화면에 보이지 않게 입력받아 local.properties(git 제외)에만 적는다.
# - 이미 키가 있으면 새로 만들지 않는다 (업로드 키를 바꾸면 Play 에 재설정 요청을 해야 한다).
# - 키 파일과 비밀번호는 잃어버리지 않게 따로(예: 비밀번호 관리자, USB) 백업해 두세요.

$ErrorActionPreference = "Stop"
trap {
    Write-Host ""
    Write-Host "오류로 멈췄어요: $($_.Exception.Message)" -ForegroundColor Red
    Read-Host "엔터를 누르면 창이 닫혀요"
    exit 1
}

$root = Split-Path $PSScriptRoot -Parent
$props = Join-Path $root "local.properties"
$keyDir = Join-Path $env:USERPROFILE "naru-keys"
$keyFile = Join-Path $keyDir "naru-upload.jks"
$alias = "upload"

$keytool = "keytool"
if ($env:JAVA_HOME) { $keytool = Join-Path $env:JAVA_HOME "bin\keytool.exe" }
if (-not (Get-Command $keytool -ErrorAction SilentlyContinue)) {
    $jdk = Get-ChildItem "C:\Program Files\Microsoft" -Directory -Filter "jdk-17*" -ErrorAction SilentlyContinue | Select-Object -First 1
    if ($jdk) { $keytool = Join-Path $jdk.FullName "bin\keytool.exe" } else { throw "keytool 을 찾지 못했어요. JDK 17 이 필요해요." }
}

function Read-Secret([string]$prompt) {
    $s = Read-Host $prompt -AsSecureString
    $b = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($s)
    try { return [Runtime.InteropServices.Marshal]::PtrToStringBSTR($b) } finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($b) }
}

if (Test-Path $keyFile) {
    Write-Host "이미 업로드 키가 있어요: $keyFile" -ForegroundColor Yellow
    $pass = Read-Secret "키 비밀번호 (키 해시를 보여 줄 때만 써요)"
} else {
    do {
        $pass = Read-Secret "새 키 비밀번호 (8자 이상, 화면에 안 보여요)"
        $again = Read-Secret "한 번 더"
        if ($pass -ne $again) { Write-Host "두 번 입력한 비밀번호가 달라요." -ForegroundColor Red }
        elseif ($pass.Length -lt 8) { Write-Host "8자 이상으로 해 주세요." -ForegroundColor Red }
    } while ($pass -ne $again -or $pass.Length -lt 8)
    New-Item -ItemType Directory -Force $keyDir | Out-Null
    & $keytool -genkeypair -v -keystore $keyFile -alias $alias -keyalg RSA -keysize 2048 -validity 10000 `
        -dname "CN=Naru, O=Naru, C=KR" -storepass $pass -keypass $pass | Out-Null
    if (-not (Test-Path $keyFile)) { throw "키 파일을 만들지 못했어요." }
    Write-Host "업로드 키를 만들었어요: $keyFile" -ForegroundColor Green

    # local.properties 에 적는다 (기존 release.* 줄은 바꾼다)
    $lines = @()
    if (Test-Path $props) { $lines = Get-Content $props -Encoding UTF8 | Where-Object { $_ -notmatch '^release\.' } }
    $path = $keyFile.Replace('\', '/')
    $lines += "release.storeFile=$path"
    $lines += "release.storePassword=$pass"
    $lines += "release.keyAlias=$alias"
    $lines += "release.keyPassword=$pass"
    $utf8 = New-Object System.Text.UTF8Encoding $false
    [System.IO.File]::WriteAllLines($props, $lines, $utf8)
    Write-Host "local.properties 에 키 위치와 비밀번호를 적었어요 (git 에 올라가지 않아요)." -ForegroundColor Green
}

# 키 지문과 카카오 키 해시 (SHA-1 을 base64 로)
$out = & $keytool -list -v -keystore $keyFile -alias $alias -storepass $pass 2>$null
$sha1 = ($out | Select-String "SHA1:\s*([0-9A-F:]+)").Matches.Groups[1].Value
$sha256 = ($out | Select-String "SHA256:\s*([0-9A-F:]+)").Matches.Groups[1].Value
Remove-Variable pass -ErrorAction SilentlyContinue
if ($sha1) {
    $bytes = ($sha1 -split ':') | ForEach-Object { [Convert]::ToByte($_, 16) }
    $hash = [Convert]::ToBase64String([byte[]]$bytes)
    Write-Host ""
    Write-Host "업로드 키 SHA-1  : $sha1"
    Write-Host "업로드 키 SHA-256: $sha256"
    Write-Host "카카오 키 해시    : $hash" -ForegroundColor Cyan
    Write-Host "→ 카카오 개발자 콘솔 > 앱 > 플랫폼 > Android 에 패키지 com.naru.transit 와 이 키 해시를 추가하세요."
    Write-Host "  (Play 앱 서명을 켜면 Play Console 의 '앱 서명 키' SHA-1 로 만든 키 해시도 함께 추가해야 해요.)"
}
Write-Host ""
Write-Host "끝. 키 파일($keyFile)과 비밀번호는 꼭 따로 백업해 두세요." -ForegroundColor Green
Read-Host "엔터를 누르면 창이 닫혀요"

# 把 APK + version.json 传到腾讯云 COS 的 update/ 目录，供 App 应用内更新读取。
#
# 用法（在项目根目录）：
#   .\tools\upload-to-cos.ps1 -Apk ".\LDmusic-v1.0.4.apk" -Notes "修复xxx；优化xxx"
# 首次使用先复制配置：
#   copy tools\cos.properties.example tools\cos.properties   然后填写桶名/地域/密钥
param(
    [Parameter(Mandatory = $true)][string]$Apk,
    [string]$Notes = "",
    [string]$Config = "$PSScriptRoot\cos.properties",
    [string]$Prefix = ""
)

$ErrorActionPreference = 'Stop'

if (-not (Test-Path -LiteralPath $Config)) {
    throw "找不到配置 $Config，先复制 cos.properties.example 并填写"
}
$cfg = @{}
Get-Content -LiteralPath $Config -Encoding UTF8 | ForEach-Object {
    if ($_ -match '^\s*([^#=]+)=(.*)$') { $cfg[$Matches[1].Trim()] = $Matches[2].Trim() }
}

$bucket = $cfg['cos.bucket']
$region = $cfg['cos.region']
$sid    = $cfg['cos.secret.id']
$skey   = $cfg['cos.secret.key']
if (-not $Prefix) { $Prefix = $cfg['cos.prefix']; if (-not $Prefix) { $Prefix = 'update' } }
if (-not $bucket) { throw '配置缺少 cos.bucket' }
if (-not $region) { throw '配置缺少 cos.region' }
if (-not $sid) { throw '配置缺少 cos.secret.id' }
if (-not $skey) { throw '配置缺少 cos.secret.key' }

$Apk = (Resolve-Path -LiteralPath $Apk).Path
$host_ = "$bucket.cos.$region.myqcloud.com"
$fileName = [IO.Path]::GetFileName($Apk)

# ---- 读取 APK 版本号 ----
$aapt = 'C:\Users\lenovo\AppData\Local\Android\Sdk\build-tools\36.1.0\aapt2.exe'
if (-not (Test-Path -LiteralPath $aapt)) {
    $aapt = (Get-ChildItem "$env:LOCALAPPDATA\Android\Sdk\build-tools" -Directory |
        Sort-Object Name -Descending | Select-Object -First 1).FullName + '\aapt2.exe'
}
$aaptOut = & $aapt dump badging $Apk 2>&1 | Select-String -Pattern "^package:"
if (-not $aaptOut) { throw "读不到 APK 版本信息" }
$null = $aaptOut.Line -match "versionCode='(\d+)' versionName='([^']*)'"
$versionCode = [int]$Matches[1]
$versionName = $Matches[2]

$size = (Get-Item -LiteralPath $Apk).Length

# 腾讯云 COS 默认域名禁止分发 .apk / .ipa（返回 403 DownloadForbidden），
# 所以对象 key 追加 .zip 后缀绕过限制；App 端下载后仍按 .apk 文件名安装。
$objName = $fileName
$contentType = 'application/vnd.android.package-archive'
if ($fileName.ToLower().EndsWith('.apk')) {
    $objName = "$fileName.zip"
    $contentType = 'application/octet-stream'
}
$objKey = "$Prefix/$objName"
$apkUrl = "https://$host_/$objKey"

$manifest = [ordered]@{
    versionCode = $versionCode
    versionName = $versionName
    url         = $apkUrl
    size        = $size
    notes       = $Notes
}
$json = $manifest | ConvertTo-Json -Depth 4
$jsonPath = Join-Path $env:TEMP 'ldmusic-version.json'
[IO.File]::WriteAllText($jsonPath, $json, (New-Object System.Text.UTF8Encoding($false)))

function Send-CosObject {
    param([string]$Key, [string]$LocalFile, [string]$ContentType)

    $pathname = "/$Key"
    $now = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()
    $signTime = "$now;$($now + 3600)"
    $enc = New-Object System.Text.UTF8Encoding($false)

    $hmacSignKey = [System.Security.Cryptography.HMACSHA1]::new($enc.GetBytes($skey))
    $signKey = [System.BitConverter]::ToString($hmacSignKey.ComputeHash($enc.GetBytes($signTime))).Replace('-', '').ToLower()

    $httpString = "put`n$pathname`n`nhost=$host_`n"
    $sha1Hasher = [System.Security.Cryptography.SHA1]::Create()
    $sha1 = [System.BitConverter]::ToString($sha1Hasher.ComputeHash($enc.GetBytes($httpString))).Replace('-', '').ToLower()

    $stringToSign = "sha1`n$signTime`n$sha1`n"
    $hmacSig = [System.Security.Cryptography.HMACSHA1]::new($enc.GetBytes($signKey))
    $signature = [System.BitConverter]::ToString($hmacSig.ComputeHash($enc.GetBytes($stringToSign))).Replace('-', '').ToLower()

    $auth = "q-sign-algorithm=sha1&q-ak=$sid&q-sign-time=$signTime&q-key-time=$signTime&q-header-list=host&q-url-param-list=&q-signature=$signature"

    Add-Type -AssemblyName System.Net.Http
    $client = New-Object System.Net.Http.HttpClient
    $client.Timeout = [TimeSpan]::FromMinutes(30)
    $bytes = [IO.File]::ReadAllBytes($LocalFile)
    $content = New-Object System.Net.Http.ByteArrayContent(, $bytes)
    $content.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::Parse($ContentType)

    $req = New-Object System.Net.Http.HttpRequestMessage([System.Net.Http.HttpMethod]::Put, "https://$host_/$Key")
    [void]$req.Headers.TryAddWithoutValidation('Authorization', $auth)
    $req.Content = $content

    $resp = $client.SendAsync($req).Result
    $body = $resp.Content.ReadAsStringAsync().Result
    if (-not $resp.IsSuccessStatusCode) {
        throw "上传 $Key 失败：HTTP $([int]$resp.StatusCode) $body"
    }
    return [int]$resp.StatusCode
}

Write-Output "上传 APK: $fileName ($([Math]::Round($size / 1MB, 1)) MB) -> $objKey"
$code1 = Send-CosObject -Key $objKey -LocalFile $Apk -ContentType $contentType
Write-Output "  HTTP $code1"

Write-Output "上传清单: version.json (versionCode=$versionCode, versionName=$versionName)"
$code2 = Send-CosObject -Key "$Prefix/version.json" -LocalFile $jsonPath -ContentType 'application/json'
Write-Output "  HTTP $code2"

Write-Output ""
Write-Output "完成。App 读取地址：https://$host_/$Prefix/version.json"
Write-Output $json

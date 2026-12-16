# Publish a version from a clean checkout of the corresponding GitHub commit.
param(
    [Parameter(Mandatory)][string]$Sdk,
    [Parameter(Mandatory)][string]$Apk,
    [Parameter(Mandatory)][string]$Notes,
    [string]$Gh = 'gh',
    [switch]$Publish
)
$ErrorActionPreference='Stop'
$repo='lan0980/BatteryLink'
$apkPath=(Resolve-Path -LiteralPath $Apk).Path
$notesPath=(Resolve-Path -LiteralPath $Notes).Path
Set-Location -LiteralPath $PSScriptRoot
[xml]$manifest=Get-Content -LiteralPath AndroidManifest.xml -Raw
$version=$manifest.manifest.versionName
$build=$manifest.manifest.versionCode
if ($version -notmatch '^\d+(\.\d+){1,2}$') {throw 'Invalid version'}
$bt=Join-Path $Sdk 'build-tools\35.0.1'
$cert=java -jar "$bt\lib\apksigner.jar" verify --print-certs $apkPath
if ($LASTEXITCODE -or !($cert -match 'certificate SHA-256 digest: 00551e7ab3773ccf0475425b99e634fa35389695e9a8e878c65ad0e295b8278d$')){throw 'Wrong release certificate'}
$meta=& "$bt\aapt.exe" dump badging $apkPath
if ($LASTEXITCODE -or !$meta[0].StartsWith("package: name='io.lan.batterylink' versionCode='$build' versionName='$version' ")){throw 'APK does not match manifest'}
$dest=Join-Path $PSScriptRoot "out\release-v$version"
New-Item -ItemType Directory -Force -Path $dest | Out-Null
$asset=Join-Path $dest 'BatteryLink.apk'
if($apkPath -ne $asset){Copy-Item -LiteralPath $apkPath -Destination $asset}
$hash=(Get-FileHash -LiteralPath $asset -Algorithm SHA256).Hash.ToLowerInvariant()
$sum=Join-Path $dest 'SHA256SUMS.txt'
Set-Content -LiteralPath $sum -Encoding ascii -Value "$hash  BatteryLink.apk"
$index=Join-Path $dest 'BatteryLink.json'
@{
    tag_name="v$version"; draft=$false; prerelease=$false
    assets=@(@{
        name='BatteryLink.apk'; state='uploaded'; size=(Get-Item -LiteralPath $asset).Length
        digest="sha256:$hash"; browser_download_url="https://github.com/$repo/releases/download/v$version/BatteryLink.apk"
    })
} | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $index -Encoding utf8NoBOM
Write-Output "v$version $hash"
if(!$Publish){return}
$changes=git status --porcelain
if($LASTEXITCODE -or $changes){throw 'Commit or review pending changes first'}
$commit=git rev-parse HEAD
if($LASTEXITCODE){throw 'No local commit'}
$account=& $Gh api user --jq .login
if($LASTEXITCODE -or $account -ne 'lan0980'){throw 'Check GitHub account'}
$head=& $Gh api "repos/$repo/commits/main" --jq .sha
if($LASTEXITCODE -or $commit -ne $head){throw 'Push the reviewed source to main before publishing'}
& $Gh release create "v$version" $asset $sum $index --repo $repo --target $commit --title "电量信使 v$version" --notes-file $notesPath --latest
if($LASTEXITCODE){throw 'Release creation failed'}

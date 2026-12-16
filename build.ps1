param(
    [Parameter(Mandatory)][string]$Sdk,
    [Parameter(Mandatory)][string]$Keys
)
$ErrorActionPreference='Stop'
Set-Location -LiteralPath $PSScriptRoot
$qr = Join-Path $PSScriptRoot 'lib\zxing-core-3.5.3.jar'
if ((Get-FileHash -LiteralPath $qr).Hash -ne '8D8064C1636FDAEF7189DD9055C7D59950A8940A12F2293956446EC3C109FD82') { throw 'ZXing checksum' }
$bt = Join-Path $Sdk 'build-tools\35.0.1'
$jar = Join-Path $Sdk 'android-35\android.jar'
if (!(Test-Path -LiteralPath $jar)) { $jar = Join-Path $Sdk 'platforms\android-35\android.jar' }
function Invoke-BuildStep([string]$Tool) {
    & $Tool @args
    if ($LASTEXITCODE -ne 0) {throw "$Tool exited with $LASTEXITCODE"}
}
$dir = Join-Path $PSScriptRoot ("out\" + (Get-Date -Format 'yyyyMMdd-HHmmss-fff'))
New-Item -ItemType Directory -Force -Path "$dir\classes","$dir\gen","$dir\dex","$dir\tests",$Keys | Out-Null
Invoke-BuildStep javac -encoding UTF-8 '-Xlint:-options' --release 8 -d "$dir\tests" src/Wire.java tests/Checks.java
Invoke-BuildStep java -cp "$dir\tests" io.lan.batterylink.Checks
Invoke-BuildStep javac -encoding UTF-8 '-Xlint:-options' --release 8 -cp "$dir\tests;$qr" -d "$dir\tests" src/Pair.java tests/PairChecks.java
Invoke-BuildStep java -cp "$dir\tests;$qr" io.lan.batterylink.PairChecks
Invoke-BuildStep "$bt\aapt2.exe" compile --dir res -o "$dir\res.zip"
Invoke-BuildStep "$bt\aapt2.exe" link -o "$dir\base.apk" --manifest AndroidManifest.xml -I $jar -A assets --java "$dir\gen" "$dir\res.zip"
$sourceFiles = (Get-ChildItem -Path 'src',"$dir\gen" -Filter '*.java' -Recurse).FullName
Invoke-BuildStep javac -encoding UTF-8 -source 8 -target 8 '-Xlint:-options' -bootclasspath $jar -classpath "$bt\core-lambda-stubs.jar;$qr" -d "$dir\classes" @sourceFiles
Invoke-BuildStep jar cf "$dir\app.jar" -C "$dir\classes" .
Invoke-BuildStep java -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib $jar --output "$dir\dex" "$dir\app.jar" $qr
Invoke-BuildStep jar uf "$dir\base.apk" -C "$dir\dex" classes.dex
Invoke-BuildStep "$bt\zipalign.exe" -f 4 "$dir\base.apk" "$dir\aligned.apk"
$priv = Join-Path $Keys 'release.p12'
$pass = Join-Path $Keys 'secret.dpapi'
if (!(Test-Path -LiteralPath $pass) -and !(Test-Path -LiteralPath $priv)) {
    $buf = New-Object byte[] 32
    [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($buf)
    ConvertTo-SecureString ([Convert]::ToBase64String($buf)) -AsPlainText -Force | ConvertFrom-SecureString | Set-Content -LiteralPath $pass
}
$env:BATTERYLINK_KS=([System.Net.NetworkCredential]::new('',(Get-Content -LiteralPath $pass | ConvertTo-SecureString))).Password
try {
    if (!(Test-Path -LiteralPath $priv)) {
        Invoke-BuildStep keytool -genkeypair -alias battery -keyalg RSA -keysize 3072 -validity 10000 -keystore $priv -storetype PKCS12 '-storepass:env' BATTERYLINK_KS -dname 'CN=BatteryLink'
    }
    Invoke-BuildStep java -jar "$bt\lib\apksigner.jar" sign --ks $priv --ks-pass env:BATTERYLINK_KS --out "$dir\BatteryLink.apk" "$dir\aligned.apk"
} finally { $env:BATTERYLINK_KS=$null }
Invoke-BuildStep java -jar "$bt\lib\apksigner.jar" verify --verbose "$dir\BatteryLink.apk"
Copy-Item -LiteralPath "$dir\BatteryLink.apk" -Destination 'out\BatteryLink.apk' -Force
Get-FileHash -LiteralPath 'out\BatteryLink.apk'

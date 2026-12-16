# Exercise actual peer processing and preference migration with in-memory Android substitutes.
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$out=Join-Path $root 'out\scenario'
New-Item -ItemType Directory -Path $out -Force | Out-Null
$monitor=Get-Content -LiteralPath "$root\src\Monitor.java" -Raw -Encoding utf8
$devices=Get-Content -LiteralPath "$root\src\Devices.java" -Raw -Encoding utf8
$fixture=Get-Content -LiteralPath "$PSScriptRoot\Scenario.java.in" -Raw -Encoding utf8
$migrate=$devices.Substring($devices.IndexOf('static SharedPreferences prefs'),$devices.IndexOf('static Report sample')-$devices.IndexOf('static SharedPreferences prefs'))
$body=$monitor.Substring($monitor.IndexOf('private synchronized boolean reserve'),$monitor.IndexOf('private void queue')-$monitor.IndexOf('private synchronized boolean reserve'))
$send=$monitor.Substring($monitor.IndexOf('private void send(boolean'),$monitor.IndexOf('private final class Peer')-$monitor.IndexOf('private void send(boolean'))
$body+=$send.Replace('private void send(boolean','void send(boolean').Replace('System.currentTimeMillis()','simTime').Replace('Devices.sample(this,','sample(').Replace('android.text.format.DateFormat.format("HH:mm:ss",r.time)','r.time')
$body+=$monitor.Substring($monitor.IndexOf('private final class Peer'))
$body=$body.Replace('private final class Peer','final class Peer').Replace('private synchronized boolean reserve','synchronized boolean reserve')
Set-Content -LiteralPath "$out\Scenario.java" -Encoding utf8NoBOM -Value ($fixture.Replace('/* MIGRATE */',$migrate)+$body)
javac -encoding UTF-8 -d $out "$root\src\Wire.java" "$root\src\Plan.java" "$out\Scenario.java"
if($LASTEXITCODE){throw 'Compile failed'}
java -cp $out io.lan.batterylink.Scenario
if($LASTEXITCODE){throw 'Scenario failed'}
$main=Get-Content -LiteralPath "$root\src\Main.java" -Raw -Encoding utf8
$actions=$main.Substring($main.IndexOf('protected void onActivityResult'),$main.IndexOf('void request(String id)')-$main.IndexOf('protected void onActivityResult'))
$pair=Get-Content -LiteralPath "$root\src\PairFlow.java" -Raw -Encoding utf8
$pair=$pair.Substring($pair.IndexOf('final class PairFlow'))
$pair=$pair.Substring(0,$pair.IndexOf('void show(String title'))+'void show(String t,LinearLayout w,String n,Runnable c){dialog=new AlertDialog();}'+$pair.Substring($pair.IndexOf('void deadline()'))
$pair=$pair.Replace('ExecutorService tasks=Executors.newCachedThreadPool()', 'QueueTasks tasks=new QueueTasks()')
$test=Get-Content -LiteralPath "$PSScriptRoot\PairScenario.java.in" -Raw -Encoding utf8
$qr=Join-Path $root 'lib\zxing-core-3.5.3.jar'
Set-Content -LiteralPath "$out\PairScenario.java" -Encoding utf8NoBOM -Value ($test.Replace('/* MAIN */',$actions)+$pair)
javac -encoding UTF-8 -cp "$out;$qr" -d $out "$root\src\Pair.java" "$out\PairScenario.java"
if($LASTEXITCODE){throw 'Pairing scenario compile failed'}
java -cp "$out;$qr" io.lan.batterylink.PairScenario
if($LASTEXITCODE){throw 'Pairing scenario failed'}

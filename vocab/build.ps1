param(

    [string]$Sdk = "",

    [string]$Jdk = ""

)

$ErrorActionPreference = 'Stop'



$root   = $PSScriptRoot

$shared = Join-Path (Split-Path $root -Parent) 'android-build'   # 复用计划表的构建工具与签名

if (-not $Sdk) { $Sdk = Join-Path $shared 'tools\android-sdk' }


if (-not $Jdk) {

    $jdkDir = Get-ChildItem (Join-Path $shared 'tools\jdk17') -Directory -ErrorAction SilentlyContinue | Select-Object -First 1

    if ($jdkDir) { $Jdk = $jdkDir.FullName }

}

if (-not (Test-Path $Jdk)) { throw "JDK not found. Put it under android-build\tools\jdk17\ or pass -Jdk." }

if (-not (Test-Path (Join-Path $Sdk 'platforms\android-34\android.jar'))) { throw "Android SDK platform-34 not found. Pass -Sdk." }

# d8.bat / apksigner.bat 依赖 JAVA_HOME，这里显式指给它们
$env:JAVA_HOME = $Jdk
$env:PATH = (Join-Path $Jdk 'bin') + ';' + $env:PATH



$javac     = Join-Path $Jdk 'bin\javac.exe'

$keytool   = Join-Path $Jdk 'bin\keytool.exe'

$bt        = Join-Path $Sdk 'build-tools\34.0.0'

$aapt2     = Join-Path $bt 'aapt2.exe'

$d8        = Join-Path $bt 'd8.bat'

$zipalign  = Join-Path $bt 'zipalign.exe'

$apksigner = Join-Path $bt 'apksigner.bat'

$androidJar = Join-Path $Sdk 'platforms\android-34\android.jar'



$app   = Join-Path $root 'app'

$build = Join-Path $root 'build'

$out   = $root

$apkName = 'Vocab.apk'

$htmlName = 'vocab.html'



if (Test-Path $build) { Remove-Item -Recurse -Force $build }

New-Item -ItemType Directory -Force -Path "$build\gen", "$build\classes", "$build\dex" | Out-Null



Write-Host "== 1/8 compile resources (aapt2 compile) =="

& $aapt2 compile --dir "$app\res" -o "$build\res.zip"

if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }



Write-Host "== 2/8 link resources (aapt2 link) =="

& $aapt2 link -o "$build\base.apk" -I $androidJar --manifest "$app\AndroidManifest.xml" -R "$build\res.zip" -A "$app\assets" --java "$build\gen" --min-sdk-version 24 --target-sdk-version 34 --auto-add-overlay

if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }



Write-Host "== 3/8 compile java (javac) =="

$javaFiles = @(Get-ChildItem "$app\src" -Recurse -Filter *.java | ForEach-Object { $_.FullName })

& $javac -encoding UTF-8 --release 8 -classpath $androidJar -d "$build\classes" "$build\gen\com\dsh\vocab\R.java" @javaFiles

if ($LASTEXITCODE -ne 0) { throw "javac failed" }



Write-Host "== 4/8 dex (d8) =="

$classFiles = @(Get-ChildItem "$build\classes" -Recurse -Filter *.class | ForEach-Object { $_.FullName })

$d8Args = @('--release', '--min-api', '24', '--lib', $androidJar, '--output', "$build\dex") + $classFiles

& $d8 @d8Args

if ($LASTEXITCODE -ne 0) { throw "d8 failed" }



Write-Host "== 5/8 assemble apk (add classes.dex) =="
Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::Open("$build\base.apk", [System.IO.Compression.ZipArchiveMode]::Update)
[System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip, "$build\dex\classes.dex", "classes.dex", [System.IO.Compression.CompressionLevel]::NoCompression) | Out-Null

# aapt2 在 Windows 上会把 assets 子目录的分隔符写成反斜杠（assets/wordbooks\x.csv），
# 安卓的 AssetManager 读不到这种条目。统一改成正斜杠再打包。
$fixed = 0
foreach ($e in @($zip.Entries)) {
    if ($e.FullName.Contains('\')) {
        $newName = $e.FullName.Replace('\', '/')
        $ms = New-Object System.IO.MemoryStream
        $in = $e.Open()
        $in.CopyTo($ms)
        $in.Close()
        $bytes = $ms.ToArray()
        $ms.Close()
        $ne = $zip.CreateEntry($newName, [System.IO.Compression.CompressionLevel]::Optimal)
        $os = $ne.Open()
        $os.Write($bytes, 0, $bytes.Length)
        $os.Close()
        $e.Delete()
        $fixed++
        Write-Host "    fixed: $newName"
    }
}
if ($fixed -gt 0) { Write-Host "    $fixed entries renamed" }
$zip.Dispose()

Write-Host "== 6/8 zipalign =="

& $zipalign -f 4 "$build\base.apk" "$build\aligned.apk"

if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }



Write-Host "== 7/8 sign (复用它计划表的签名) =="

$keystore = Join-Path $shared 'signing\release.jks'

if (-not (Test-Path $keystore)) {

    New-Item -ItemType Directory -Force -Path (Split-Path $keystore -Parent) | Out-Null

    & $keytool -genkeypair -keystore $keystore -alias schedule -keyalg RSA -keysize 2048 -validity 10000 -storepass schedule123 -keypass schedule123 -dname "CN=Plan Schedule, OU=Personal, O=Personal, L=Shanghai, ST=Shanghai, C=CN" | Out-Null

}

& $apksigner sign --ks $keystore --ks-pass pass:schedule123 --key-pass pass:schedule123 --ks-key-alias schedule --out "$build\signed.apk" "$build\aligned.apk"

if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed" }

Copy-Item "$build\signed.apk" "$out\$apkName" -Force



Write-Host "== 8/8 verify =="

& $apksigner verify --print-certs "$build\signed.apk" | Select-String "Signer #1 certificate DN|SHA-256"

& $aapt2 dump badging "$out\$apkName" 2>$null | Select-String "package:|launchable-activity|application-label|uses-permission"



$size = [math]::Round((Get-Item "$out\$apkName").Length / 1KB, 1)

Write-Host "`nDONE -> $out\$apkName  ($size KB)"



# 同时生成电脑网页版（同一份页面，浏览器双击打开即用）

Copy-Item "$app\assets\index.html" "$out\$htmlName" -Force

Write-Host "WEB  -> $out\$htmlName"


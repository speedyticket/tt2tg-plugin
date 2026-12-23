param([switch]$Test,[switch]$LiveTest)
if ($LiveTest) { $Test = $true }
$ErrorActionPreference = 'Stop'
Set-Location $PSScriptRoot
New-Item -ItemType Directory -Force .tools | Out-Null
$jdk = (Get-ChildItem .tools -Directory -Filter 'jdk-21*' | Select-Object -First 1).FullName
if (!$jdk) { $jdk = $env:JAVA_HOME }
if (!$jdk) { throw 'Set JAVA_HOME to JDK 21' }
function Invoke-JdkTool($tool, [string[]]$arguments) {
    & "$jdk/bin/$tool.exe" @arguments
    if ($LASTEXITCODE) { throw "$tool failed" }
}
$hashes = @{
    'android35.jar'='4566663C3876E022B4FA4CED8C8697C4AB1688267F090114FD92D027B32E619B'
    'd8.jar'='58366F77067207C39A17D469DE7B05701D2877212A9C55201BCB0AF43E59E903'
    'json.jar'='3CF6CD6892E32E2B4C1C39E0F52F5248A2F5B37646FDFBB79A66B46B618414ED'
}
$sources = @{
    'android35.jar'='https://raw.githubusercontent.com/Sable/android-platforms/master/android-35/android.jar'
    'd8.jar'='https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.7.18/r8-8.7.18.jar'
    'json.jar'='https://repo.maven.apache.org/maven2/org/json/json/20240303/json-20240303.jar'
}
foreach ($name in $hashes.Keys) {
    if ($name -eq 'json.jar' -and !$Test) { continue }
    if (!(Test-Path ".tools/$name")) {
        Invoke-WebRequest -Uri $sources[$name] -OutFile ".tools/$name.part"
        if ((Get-FileHash ".tools/$name.part").Hash -ne $hashes[$name]) { throw "Invalid download: $name" }
        Rename-Item -LiteralPath ".tools/$name.part" -NewName $name
    }
    if ((Get-FileHash ".tools/$name").Hash -ne $hashes[$name]) { throw "Unexpected $name" }
}
$b = "build/$([guid]::NewGuid().ToString('N'))"
New-Item -ItemType Directory -Force "$b/api","$b/app","$b/dex",dist | Out-Null
$platform = '.tools/android35.jar'
$flags = @('-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-g:none')
Invoke-JdkTool javac ($flags + @('-classpath',$platform,'-d',"$b/api") + (Get-ChildItem api/*.java).FullName)
Invoke-JdkTool javac ($flags + @('-classpath',"$platform;$b/api",'-d',"$b/app") + (Get-ChildItem src/*.java).FullName)
if ($Test) {
    $cp = "$b/app;$b/api;.tools/json.jar;$platform"
    Invoke-JdkTool javac (@('-encoding','UTF-8','-cp',$cp,'-d',"$b/test") + (Get-ChildItem checks/*.java).FullName)
    Invoke-JdkTool java @('-ea','-cp',"$b/test;$cp",'dev.tt2tg.Check')
    if ($LiveTest) {
        Invoke-JdkTool java @('-Djava.net.useSystemProxies=true','-Dstderr.encoding=UTF-8','-ea','-cp',"$b/test;$cp",'dev.tt2tg.LiveMedia')
    }
}
Invoke-JdkTool java (@('-cp','.tools/d8.jar','com.android.tools.r8.D8','--release','--min-api','29','--lib',$platform,'--classpath',"$b/api",'--output',"$b/dex") + (Get-ChildItem "$b/app" -Recurse -Filter *.class | Sort-Object FullName).FullName)
if ((Get-ChildItem "$b/dex" -Filter *.dex).Count -ne 1) {throw 'Expected one dex'}
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::Open("$PWD/$b/TT2TG.mtp",'Create')
try {
    foreach ($pair in @(@('manifest.json',65536),@("$b/dex/classes.dex",16777216),@('icon.png',1048576))) {
        $file = Get-Item $pair[0]
        if ($file.Length -gt $pair[1]) {throw 'Oversized entry'}
        $entry = $zip.CreateEntry($file.Name)
        $entry.LastWriteTime = [DateTimeOffset]::Parse('2025-01-01T00:00:00Z')
        $stream = $entry.Open()
        try { $stream.Write([IO.File]::ReadAllBytes($file.FullName),0,$file.Length) } finally { $stream.Dispose() }
    }
} finally { $zip.Dispose() }
Copy-Item "$b/TT2TG.mtp" dist/TT2TG.mtp -Force
Get-FileHash dist/TT2TG.mtp | Select-Object -ExpandProperty Hash

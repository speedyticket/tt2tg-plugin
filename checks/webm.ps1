param([string]$FFmpeg="ffmpeg")
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
$b=(Get-ChildItem build -Directory | Where-Object {Test-Path "$($_.FullName)/test/dev/tt2tg/Check.class"} | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
if (!$b) { throw 'Run build.ps1 -Test first' }
$jdk=(Get-ChildItem .tools -Directory -Filter 'jdk-21*'|Select-Object -First 1).FullName
if(!$jdk){$jdk=$env:JAVA_HOME}
& $FFmpeg -v error -y -f lavfi -i "testsrc2=size=512x256:rate=10:duration=1" -c:v libvpx-vp9 -b:v 200k "$b/color.ivf"
if($LASTEXITCODE){throw 'Color encode failed'}
& $FFmpeg -v error -y -f lavfi -i "nullsrc=s=512x256:r=10:d=1,geq=lum='if(lt(X,256),0,255)':cb=128:cr=128" -c:v libvpx-vp9 -lossless 1 "$b/alpha.ivf"
if($LASTEXITCODE){throw 'Alpha encode failed'}
& "$jdk/bin/java.exe" -ea -cp "$b/test;$b/app;$b/api;.tools/json.jar;.tools/android35.jar" dev.tt2tg.Check "$b/color.ivf" "$b/alpha.ivf" "$b/test.webm"
if($LASTEXITCODE){throw 'Mux failed'}
& $FFmpeg -v error -y -c:v libvpx-vp9 -i "$b/test.webm" -vf alphaextract -pix_fmt gray -f rawvideo "$b/alpha.raw"
if($LASTEXITCODE){throw 'Decode failed'}
$data=[IO.File]::ReadAllBytes("$b/alpha.raw")
if($data.Length -ne 1310720){throw 'Frame count'}
for($i=0;$i -lt $data.Length;$i+=512){if($data[$i] -gt 3 -or $data[$i+511] -lt 252){throw 'Lost alpha'}}
'OK: 10 VP9 frames, 512x256, transparent and opaque halves'

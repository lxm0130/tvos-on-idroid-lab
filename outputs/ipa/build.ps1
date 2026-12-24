$ErrorActionPreference='Stop'
if(!$env:JAVA_HOME){throw 'Set JAVA_HOME to JDK 21'}
$j="$env:JAVA_HOME\bin"
$sdk="$env:LOCALAPPDATA\Android\Sdk"
$bt="$sdk\build-tools\36.0.0"
$jar="$sdk\platforms\android-36\android.jar"
$src="outputs\ipa"
$w="work\apkbuild"
if(Test-Path $w){Remove-Item -Recurse -Force "$w\classes","$w\dex","$w\assets" -ErrorAction SilentlyContinue}
New-Item -Force -ItemType Directory "$w\classes","$w\dex","$w\assets" | Out-Null

# Optional: compile TVDropInstall with Zig 0.14.1 and embed in assets/
$zig=(Get-Command zig -ErrorAction SilentlyContinue).Source
if(!$zig){
  $cand="$env:LOCALAPPDATA\Programs\zig-0.14.1\zig.exe"
  if(Test-Path $cand){$zig=$cand}
}
if($zig){
  Write-Host "Compiling TVDropInstall with Zig: $zig"
  & $zig clang -target arm64-apple-tvos27.0 -O2 -c "$src\installer.c" -o "$w\drop.o"
  if($LASTEXITCODE){exit 1}
  & $zig build-exe "$w\drop.o" -target aarch64-tvos.27.0 -L "$src" -lc -femit-bin="$src\TVDropInstall" -O ReleaseSmall --entitlements "$src\inst.plist"
  if($LASTEXITCODE){exit 1}
  Copy-Item -Force "$src\TVDropInstall" "$w\assets\TVDropInstall"
} elseif(Test-Path "$src\TVDropInstall"){
  Write-Host "Zig not found; embedding existing $src\TVDropInstall"
  Copy-Item -Force "$src\TVDropInstall" "$w\assets\TVDropInstall"
} else {
  Write-Host "WARNING: TVDropInstall not built (Zig not found)"
}

& "$j\javac.exe" -encoding UTF-8 --release 8 -cp $jar -d "$w\classes" `
  "$src\Main.java" "$src\IpaPayload.java" "$src\AdbClient.java" "$src\Bplist.java"
if($LASTEXITCODE){exit 1}
& "$j\jar.exe" cf "$w\classes.jar" -C "$w\classes" .
& "$j\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --lib $jar --min-api 28 --output "$w\dex" "$w\classes.jar"
if($LASTEXITCODE){exit 1}
& "$bt\aapt2.exe" link -I $jar --manifest "$src\AndroidManifest.xml" -A "$w\assets" -o "$w\base.apk"
if($LASTEXITCODE){exit 1}
& "$j\jar.exe" uf "$w\base.apk" -C "$w\dex" classes.dex
& "$bt\zipalign.exe" -f 4 "$w\base.apk" "$w\aligned.apk"
if(!(Test-Path "$w\debug.jks")){
  & "$j\keytool.exe" -genkeypair -alias tvdrop -keyalg RSA -keysize 2048 -validity 3650 `
    -keystore "$w\debug.jks" -storepass android -keypass android -dname "CN=TV Drop Debug"
}
& "$j\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks "$w\debug.jks" --ks-pass pass:android --out "$src\TV-Drop.apk" "$w\aligned.apk"
& "$j\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose "$src\TV-Drop.apk"

#!/bin/bash
# Construction sans Gradle : aapt + javac + dx + zipalign + apksigner (outils Debian/Ubuntu)
set -e
cd "$(dirname "$0")"
AJ=/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf build && mkdir -p build/gen build/obj
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I $AJ
javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $AJ -classpath $AJ -d build/obj \
  $(find src build/gen -name '*.java') 2>&1 | grep -v -E "Picked up|warning|^Note:" || true
test -f build/obj/com/zerogen3/relay/RelayService.class
dalvik-exchange --dex --min-sdk-version=21 --output=build/classes.dex build/obj 2>&1 | grep -v "Picked up" || true
aapt package -f -M AndroidManifest.xml -S res -A assets -I $AJ -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
[ -f relay.jks ] || keytool -genkeypair -keystore relay.jks -storepass "$KSP" -keypass "$KSP" -alias relay \
  -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Zero Gen3 Relay" >/dev/null 2>&1
apksigner sign --ks relay.jks --ks-pass "pass:$KSP" --out build/ZeroGen3Relay.apk build/aligned.apk 2>&1 | grep -v "Picked up" || true
apksigner verify build/ZeroGen3Relay.apk 2>/dev/null && echo "APK OK : build/ZeroGen3Relay.apk"

#!/bin/bash
# Construction sans Gradle : aapt + javac + ProGuard (réduction de Bouncy Castle) + dx + zipalign + apksigner (outils Debian/Ubuntu)
# Bibliothèques (libs/) : Bouncy Castle 1.85 (bcprov, bcutil, bcpkix ; licence MIT). ProGuard 6.2.2 : paquet Debian/Ubuntu proguard-cli (GPL v2, outil de build)
set -e
cd "$(dirname "$0")"
AJ=/usr/lib/android-sdk/platforms/android-23/android.jar
PG=${PROGUARD_JAR:-/usr/share/java/proguard.jar}
[ -f "$PG" ] || { echo "ProGuard manquant : sudo apt install proguard-cli"; exit 1; }
# Page iPhone régénérée à chaque build : son numéro de version suit celui du relais (0.9.27)
python3 tools_page.py
rm -rf build && mkdir -p build/gen build/obj
aapt package -f -m -J build/gen -M AndroidManifest.xml -S res -I $AJ
BC=libs/bcprov-1.85.jar:libs/bcutil-1.85.jar:libs/bcpkix-1.85.jar
javac -nowarn -encoding UTF-8 -source 8 -target 8 -bootclasspath $AJ -classpath $AJ:$BC -d build/obj \
  $(find src build/gen -name '*.java') 2>&1 | grep -v -E "Picked up|warning|^Note:" || true
test -f build/obj/com/zerogen3/relay/RelayService.class
# Contrôle qualité bloquant (CONVENTIONS.md) : aucune nouvelle alerte par rapport à qa/baseline.txt
[ "${SKIP_QA:-0}" = 1 ] && echo "Contrôle qualité sauté (SKIP_QA=1)" || ./qa/qa.sh
# ProGuard : garde tout le code de l'appli, ne garde de Bouncy Castle que ce qui est utilisé (pas d'obfuscation ni d'optimisation)
F='(!META-INF/versions/**,!module-info.class,!META-INF/**.SF,!META-INF/**.RSA,!META-INF/**.DSA,!META-INF/MANIFEST.MF)'
java -jar "$PG" -injars build/obj -injars "libs/bcprov-1.85.jar$F" -injars "libs/bcutil-1.85.jar$F" -injars "libs/bcpkix-1.85.jar$F" \
  -outjars build/shrunk.jar -libraryjars $AJ -dontobfuscate -dontoptimize -dontpreverify -dontnote -dontwarn 'org.bouncycastle.**' -ignorewarnings \
  -keep 'class com.zerogen3.relay.** { *; }' >build/proguard.log 2>&1 || { tail -20 build/proguard.log; exit 1; }
dalvik-exchange --dex --min-sdk-version=26 --output=build/classes.dex build/shrunk.jar 2>&1 | grep -v "Picked up" || true
test -f build/classes.dex
aapt package -f -M AndroidManifest.xml -S res -A assets -I $AJ -F build/unsigned.apk
(cd build && aapt add unsigned.apk classes.dex >/dev/null)
zipalign -f 4 build/unsigned.apk build/aligned.apk
# Mot de passe du keystore : fichier local relay.jks.pass (jamais dans le zip sources, comme relay.jks)
if [ ! -f relay.jks.pass ]; then
  [ -f relay.jks ] && { echo "relay.jks.pass manquant : y écrire le mot de passe de relay.jks"; exit 1; }
  head -c 18 /dev/urandom | base64 | tr -d '/+=' > relay.jks.pass
fi
KSP=$(tr -d '\r\n' < relay.jks.pass)
[ -f relay.jks ] || keytool -genkeypair -keystore relay.jks -storepass "$KSP" -keypass "$KSP" -alias relay \
  -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Zero Gen3 Relay" >/dev/null 2>&1
apksigner sign --v1-signing-enabled true --ks relay.jks --ks-pass "pass:$KSP" --out build/ZeroGen3Relay.apk build/aligned.apk 2>&1 | grep -v "Picked up" || true
apksigner verify build/ZeroGen3Relay.apk 2>/dev/null && echo "APK OK : build/ZeroGen3Relay.apk"

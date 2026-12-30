#!/bin/bash
# Tests unitaires de l'appli (./build.sh déjà lancé) : un résultat par classe, code 1 au moindre échec.
cd "$(dirname "$0")/.."
W=${ZGR_WORK:-$PWD/build/test}
CP=.:build/obj:libs/bcprov-1.85.jar:libs/bcutil-1.85.jar:libs/bcpkix-1.85.jar:/usr/lib/android-sdk/platforms/android-23/android.jar
rm -rf "$W/classes"; mkdir -p "$W/classes"
javac -nowarn -encoding UTF-8 -cp $CP -d "$W/classes" test/*.java 2>&1 | grep -E "error|erreur" && exit 1
total=0
for f in test/*Test.java; do
  n=$(basename "$f" .java); [ "$n" = WebTest ] && continue
  p=$(grep -m1 '^package' "$f" | sed 's/package \(.*\);.*/\1./')
  o=$(timeout 200 java -Xmx300m -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Duser.language=fr -Dzg.work="$W" -cp "$W/classes:$CP" "$p$n" 2>&1 | grep -v "Picked up")
  k=$(echo "$o" | grep -vE "(^|[^0-9])0 (échec|ÉCHEC)" | grep -cE "ÉCHEC|Exception|KO ")
  total=$((total + k)); echo "$k échec(s) - $n : $(echo "$o" | tail -1 | cut -c1-80)"
  [ "$k" -gt 0 ] && echo "$o" | grep -E "ÉCHEC|Exception|KO " | head -6
done
[ $total = 0 ] && echo "TOUT PASSE" || { echo "$total ÉCHEC(S)"; exit 1; }

#!/bin/bash
# Contrôle qualité du projet (CONVENTIONS.md). Appelé par build.sh après la compilation (build/obj).
# Échoue si une alerte apparaît par rapport à qa/baseline.txt (comptée par outil, fichier et règle).
#   ./qa/qa.sh            contrôle
#   ./qa/qa.sh --update   réécrit la référence (seulement quand des alertes ont été corrigées)
# Outils attendus dans $QA_HOME (défaut /opt/qa) : checkstyle, PMD 7, SpotBugs, node_modules ESLint/Prettier/jscpd ; ruff dans le PATH.
# Doublons bloquants (0.11.10) : PMD CPD (Java, 40 jetons) et jscpd (page, 25 jetons) : aucune logique dupliquée admise.
set -e
cd "$(dirname "$0")/.."
QA_HOME=${QA_HOME:-/opt/qa}
CS=$QA_HOME/checkstyle-10.21.1-all.jar
PMD=$QA_HOME/pmd-bin-7.8.0/bin/pmd
SB=$QA_HOME/spotbugs-4.8.6/bin/spotbugs
NM=$QA_HOME/js/node_modules
AJ=/usr/lib/android-sdk/platforms/android-23/android.jar
BC=libs/bcprov-1.85.jar:libs/bcutil-1.85.jar:libs/bcpkix-1.85.jar
for t in "$CS" "$PMD" "$SB" "$NM/.bin/eslint" "$NM/.bin/prettier" "$NM/.bin/jscpd"; do
  [ -e "$t" ] || { echo "Contrôle qualité : outil absent ($t). Installer les outils ou lancer avec SKIP_QA=1."; exit 1; }
done
command -v ruff >/dev/null || { echo "Contrôle qualité : ruff absent."; exit 1; }
[ -d build/obj ] || { echo "Contrôle qualité : compiler d'abord (build/obj absent)."; exit 1; }
O=build/qa; rm -rf $O; mkdir -p $O/js
J() { java "$@" 2>&1 | grep -v "Picked up" || true; }
J -jar "$CS" -c qa/checkstyle.xml -f xml -o $O/checkstyle.xml src >/dev/null
"$PMD" check -d src -R qa/pmd.xml -f csv --no-cache --no-progress --no-fail-on-violation --aux-classpath $AJ:$BC -r $O/pmd.csv 2>/dev/null || true
"$PMD" cpd -d src --minimum-tokens 40 --language java -f csv --no-fail-on-violation >$O/cpd.csv 2>/dev/null || true
"$SB" -textui -effort:max -low -auxclasspath $AJ:$BC -xml -output $O/spotbugs.xml build/obj/com 2>/dev/null || true
python3 - "$O" <<'PY'
import re, sys
o = sys.argv[1]
h = open('page.html', encoding='utf-8').read()
open(o + '/js/page.js', 'w', encoding='utf-8').write('\n'.join(re.findall(r'<script>([\s\S]*?)</script>', h)))
open(o + '/js/sw.js', 'w', encoding='utf-8').write(open('sw.src.js', encoding='utf-8').read())
PY
cp qa/eslint.config.mjs qa/.prettierrc.json $O/js/; ln -s "$NM" $O/js/node_modules
(cd $O/js && ./node_modules/.bin/eslint -f json page.js sw.js >eslint.json 2>/dev/null || true)
(cd $O/js && ./node_modules/.bin/prettier --list-different page.js sw.js >prettier.txt 2>/dev/null || true)
# logique dupliquée dans la page (0.11.10) : 25 jetons sur 2 lignes suffisent à la signaler
(cd $O/js && ./node_modules/.bin/jscpd --min-tokens 25 --min-lines 2 --reporters json --output jscpd --silent page.js sw.js >/dev/null 2>&1 || true)
# styles de la page (0.11.14) : aucun style écrit au cas par cas, valeurs de l'échelle, aucune règle sans emploi
# textes (0.13.0) : tous dans assets/lang, mêmes clés dans chaque langue, rien d'affiché écrit dans le code
python3 qa/textes.py || { echo "Contrôle qualité en échec : textes ci-dessus."; exit 1; }
python3 qa/page_css.py || { echo "Contrôle qualité en échec : styles de la page ci-dessus."; exit 1; }
ruff check --config qa/ruff.toml --output-format json tools_page.py qa/page_css.py qa/textes.py >$O/ruff.json 2>/dev/null || true
ruff format --config qa/ruff.toml --check tools_page.py qa/page_css.py qa/textes.py >/dev/null 2>&1 || echo "tools_page.py" >$O/ruff-format.txt
python3 qa/qa_report.py $O qa/baseline.txt "$1"

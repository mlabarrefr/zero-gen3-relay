"""Compte les alertes du contrôle qualité et les compare à la référence (qa/baseline.txt).

Une ligne de référence : « outil|fichier|règle<TAB>nombre ». Le contrôle échoue si un nombre
augmente ou si une nouvelle ligne apparaît.
Usage : qa_report.py <dossier des rapports> <référence> [--update]
"""

import collections
import csv
import json
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

U = "utf-8"
ARGS_UPDATE = 4  # script, rapports, référence, --update


def short(path):
    """Chemin relatif au projet, quel que soit le format de l'outil."""
    p = str(path).replace("\\", "/")
    for root in ("src/", "build/qa/js/", "tools_page.py"):
        i = p.find(root)
        if i >= 0:
            return (
                p[i:]
                .replace("build/qa/js/page.js", "page.html")
                .replace("build/qa/js/sw.js", "sw.src.js")
            )
    return p


def checkstyle(d, c):
    """Alertes Checkstyle (style Google, longueur et complexité des méthodes)."""
    for f in ET.parse(d / "checkstyle.xml").getroot().iter("file"):
        for e in f.iter("error"):
            c["checkstyle", short(f.get("name")), e.get("source").rsplit(".", 1)[-1]] += 1


def pmd(d, c):
    """Alertes PMD et blocs dupliqués (CPD)."""
    with (d / "pmd.csv").open(encoding=U) as fh:
        for r in csv.DictReader(fh):
            c["pmd", short(r["File"]), r["Rule"]] += 1
    lines = (d / "cpd.csv").read_text(encoding=U).splitlines()[1:]
    for row in csv.reader(lines):
        for f in row[4::2]:
            c["cpd", short(f), "duplication"] += 1


def jscpd(d, c):
    """Blocs dupliqués dans la page (jscpd, 0.11.10)."""
    rep = d / "js" / "jscpd" / "jscpd-report.json"
    if not rep.exists():
        c["jscpd", "page.html", "rapport absent"] += 1
        return
    for _ in json.loads(rep.read_text(encoding=U)).get("duplicates", []):
        c["jscpd", "page.html", "duplication"] += 1


def spotbugs(d, c):
    """Alertes SpotBugs (fichier source de la classe)."""
    for b in ET.parse(d / "spotbugs.xml").getroot().iter("BugInstance"):
        sl = b.find("SourceLine")
        if sl is None:
            sl = b.find(".//SourceLine")
        src = sl.get("sourcepath", "?") if sl is not None else "?"
        c["spotbugs", "src/" + src, b.get("type")] += 1


def scripts(d, c):
    """Alertes ESLint, Prettier et ruff."""
    for f in json.loads((d / "js/eslint.json").read_text(encoding=U) or "[]"):
        for m in f["messages"]:
            c["eslint", short(f["filePath"]), m.get("ruleId") or "parse"] += 1
    for f in (d / "js/prettier.txt").read_text(encoding=U).split():
        c["prettier", short("build/qa/js/" + f), "format"] += 1
    for m in json.loads((d / "ruff.json").read_text(encoding=U) or "[]"):
        c["ruff", "tools_page.py", m["code"]] += 1
    if (d / "ruff-format.txt").exists():
        c["ruff", "tools_page.py", "format"] += 1


def load(path):
    """Référence existante (vide si absente)."""
    ref = {}
    if path.exists():
        for line in path.read_text(encoding=U).splitlines():
            if line and not line.startswith("#"):
                key, n = line.rsplit("\t", 1)
                ref[tuple(key.split("|"))] = int(n)
    return ref


def main():
    """Compare et affiche le résultat ; code de sortie 1 si une alerte est nouvelle."""
    d, base = Path(sys.argv[1]), Path(sys.argv[2])
    update = len(sys.argv) == ARGS_UPDATE and sys.argv[3] == "--update"
    c = collections.Counter()
    for step in (checkstyle, pmd, jscpd, spotbugs, scripts):
        step(d, c)
    total = collections.Counter()
    for (tool, _, _), n in c.items():
        total[tool] += n
    print(
        "Contrôle qualité :",
        ", ".join(f"{t} {n}" for t, n in sorted(total.items())) or "aucune alerte",
    )
    if update:
        head = (
            "# Référence du contrôle qualité (qa/qa.sh --update). À faire baisser, jamais monter.\n"
        )
        body = "".join(f"{'|'.join(k)}\t{n}\n" for k, n in sorted(c.items()))
        base.write_text(head + body, encoding=U)
        print("Référence réécrite :", sum(c.values()), "alertes")
        return 0
    ref = load(base)
    worse = sorted((k, n, ref.get(k, 0)) for k, n in c.items() if n > ref.get(k, 0))
    better = sum(max(0, n - c.get(k, 0)) for k, n in ref.items())
    for k, n, r in worse:
        print(f"  NOUVEAU {'|'.join(k)} : {n} (référence {r})")
    if worse:
        print("Contrôle qualité en échec : corriger les alertes ci-dessus.")
        return 1
    if better:
        print(f"  {better} alertes corrigées : ./qa/qa.sh --update pour resserrer la référence.")
    return 0


if __name__ == "__main__":
    sys.exit(main())

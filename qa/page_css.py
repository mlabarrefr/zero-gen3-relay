"""Styles de la page (0.11.14) : classes et échelle seulement ; un écart bloque la construction."""

import re
import sys
from pathlib import Path

SPACES = {2, 4, 6, 8, 10, 12, 14, 16, 20}
SPACE = r"(?<![\w-])(?:row-gap|gap|(?:padding|margin)(?:-(?:top|right|bottom|left))?):([^;}]+)"


def check(page):
    """Liste des écarts trouvés dans la page."""
    out = []
    css, body = re.search(r"<style>(.*?)</style>(.*)", page, re.DOTALL).groups()
    rules = css[css.index("* { box-sizing") :]
    out += [f"style écrit dans le HTML : {x}" for x in re.findall(r'style="[^"$]*"', body)]
    out += [f"cssText fixe : {x}" for x in re.findall(r"cssText = '[^']*'", body)]
    out += [
        f"valeur hors échelle : {x}"
        for x in re.findall(r"(?:font-size|(?<![\w-])border-radius):[^;}]*?\d+px", rules)
    ]
    out += [f"taille hors échelle : {x}" for x in re.findall(r"font:[^;}]*?\d+px", rules)]
    for v in re.findall(SPACE, rules):
        if "calc" not in v and "max(" not in v:
            near = [n for n in re.findall(r"(?<![\w.-])(\d+)px", v) if int(n) in SPACES]
            out += [f"espace à prendre dans l'échelle : {v}"] if near else []
    names = set(
        re.findall(
            r"[.#]([a-zA-Z][\w-]*)(?=[^{}]*\{)", re.sub(r"/\*.*?\*/", "", css, flags=re.DOTALL)
        )
    )
    out += [
        f"règle sans emploi : {n}"
        for n in sorted(names)
        if not re.search(rf"(?<![\w-]){re.escape(n)}(?![\w-])", body)
    ]
    return out


found = check(Path("page.html").read_text(encoding="utf-8"))
for line in found:
    print("  STYLE", line)
sys.exit(1 if found else 0)

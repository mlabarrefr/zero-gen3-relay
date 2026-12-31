"""Contrôle bloquant des textes (0.13.0) : rien d'affiché dans le code, aucune clé absente.

Fichiers : assets/lang/page.xx.json (page web) et app.xx.json (appli du relais).
"""

import json
import re
import sys
from pathlib import Path

LANG = Path("assets/lang")
META = {"lang", "langName"}
WORD = re.compile(r"[àâçéèêëîïôùûüœÀÂÇÉÈÊËÎÏÔÙÛÜŒ]|[^\W\d_]{2,}[ '\u2019\u00a0][^\W\d_]{2,}")
STRING = re.compile(r'"((?:[^"\\\n]|\\.)*)"')
TOKEN = re.compile(r"""("(?:[^"\\\n]|\\.)*"|'(?:[^'\\\n]|\\.)*')|/\*[\s\S]*?\*/|(?<!:)//[^\n]*""")
HOLE = re.compile(r"\{\d\}|%(?:\d+\$)?[.\d]*[a-z%]")
# chaînes permises dans le code : états échangés avec la page, recherche dans les textes de Maps,
# noms propres, unités, exemples de la démonstration
ALLOWED = set(Path("qa/textes-permis.txt").read_text(encoding="utf-8").split("\n"))
errors = []


def read(path):
    """Texte d'un fichier."""
    return Path(path).read_text(encoding="utf-8")


def packs(kind):
    """Fichiers de langue d'un genre, avec les clés en double signalées."""
    out = {}
    for f in sorted(LANG.glob(f"{kind}.*.json")):
        pairs = json.loads(read(f), object_pairs_hook=list)
        keys = [k for k, _ in pairs]
        errors.extend(
            f"{f.name} : clé « {k} » en double" for k in {k for k in keys if keys.count(k) > 1}
        )
        out[f.name] = dict(pairs)
    return out


def compare(files, used):
    """Mêmes clés et mêmes valeurs à remplacer partout ; clés du code présentes, et utiles."""
    ref_name = next(n for n in files if n.endswith(".fr.json"))
    ref = files[ref_name]
    for name, pack in files.items():
        errors.extend(f"{name} : clé « {k} » absente" for k in (set(ref) | used) - set(pack))
        errors.extend(f"{name} : clé « {k} » en trop" for k in set(pack) - set(ref))
        errors.extend(
            f"{name} : valeurs de « {k} » différentes du français"
            for k in set(ref) & set(pack)
            if kinds(ref[k]) != kinds(pack[k]) and k != "clockTime"
        )
    errors.extend(
        f"clé « {k} » : texte vide partout"
        for k in ref
        if not any(p.get(k) for p in files.values())
    )
    errors.extend(f"{ref_name} : clé « {k} » jamais utilisée" for k in set(ref) - used - META)


def kinds(text):
    """Valeurs à remplacer d'un texte, sans leur ordre."""
    return sorted(HOLE.findall(text))


def java():
    """Clés du code Java, et chaînes affichables écrites dans le code."""
    used, literals = set(), set()
    for f in Path("src").rglob("*.java"):
        code = TOKEN.sub(lambda m: "" if m[1] in (None, "'\"'") else m[1], read(f))
        code = re.sub(r"@SuppressWarnings\([^)]*\)", "", code)
        literals |= set(STRING.findall(code))
        joined = re.sub(r'"\s*\+\s*"', "", code)
        errors.extend(
            f"{f.name} : texte écrit dans le code : « {s[:70]} »"
            for s in STRING.findall(joined)
            if WORD.search(s) and s not in ALLOWED and not technical(s)
        )
        used |= set(re.findall(r'(?:\bt|\btr)\(\s*"(\w+)"', joined))
        used |= set(re.findall(r'Lang\.in\(\s*\w+,\s*"(\w+)"', joined))
    keys = set(next(iter(packs("app").values())))
    return used | (literals & keys)


def technical(s):
    """Requêtes, adresses, balises et noms propres : jamais traduits."""
    return bool(re.search(r"https?://|\[out:|^<|</|xmlns|HTTP/1|\\r\\n|Zero Gen3", s))


def page():
    """Clés de la page et du service worker, et textes écrits dans la page."""
    html, sw = read("page.html"), read("sw.src.js")
    used = set(re.findall(r'data-i(?:-ph|-aria)?="(\w+)"', html)) | set(
        re.findall(r"__T_(\w+?)__", sw)
    )
    script = "\n".join(re.findall(r"<script>([\s\S]*?)</script>", html))
    code = TOKEN.sub(lambda m: m[1] or "", script)
    keys = set(next(iter(packs("page").values())))
    used |= set(re.findall(r"\btr\(\s*'(\w+)'", code))
    used |= {s for s in re.findall(r"'(\w+)'", code) if s in keys}
    for s in re.findall(r"'((?:[^'\\\n]|\\.)*)'|`([^`]*)`", code):
        check_page("".join(s))
    body = re.sub(r"<!--[\s\S]*?-->|<script>[\s\S]*?</script>|<style>[\s\S]*?</style>", "", html)
    shown = re.findall(r">([^<>]+)<", body)
    shown += re.findall(r'(?:placeholder|aria-label|title)="([^"]*)"', body)
    errors.extend(
        f"page.html : texte écrit dans la page : « {s.strip()[:70]} »"
        for s in shown
        if re.search(r"[^\W\d_]{3,}", s) and s.strip() not in ALLOWED
    )
    return used


def check_page(s):
    """Signale un texte affichable resté dans la page."""
    plain = re.sub(r"\$\{[^}]*\}|<[^>]*>", " ", s).strip()
    if (
        WORD.search(plain)
        and plain not in ALLOWED
        and not re.search(r"https?://|^[#.]\w|\bnv\b", plain)
    ):
        errors.append(f"page.html : texte écrit dans le code : « {plain[:70]} »")


def dash():
    """Tables de lettres : les mêmes lettres dans chaque langue, équivalents simples."""
    files = packs("dash")
    ref = files["dash.fr.json"]
    if len(files) != len(packs("app")):
        errors.append("table de lettres dash.xx.json absente pour une langue")
    for name, table in files.items():
        errors.extend(f"{name} : lettre « {k} » absente" for k in set(ref) - set(table))
        poor = [k for k, v in table.items() if not v or not v.isascii()]
        errors.extend(f"{name} : « {k} » sans équivalent simple" for k in poor)


dash()
compare(packs("app"), java())
compare(packs("page"), page())
for e in sorted(set(errors)):
    print("  TEXTE", e)
sys.exit(1 if errors else 0)

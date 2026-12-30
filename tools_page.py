"""Génère assets/index.html depuis page.html, avec les icônes Tabler (MIT).

Les textes n'y sont pas : le relais y met le fichier de la langue demandée (PageLang).
"""

import base64
import json
import re
import sys
from pathlib import Path

U = "utf-8"
SRC = Path(sys.argv[1] if len(sys.argv) > 1 else "../tabler/package/icons/outline")
NAMES = [
    "gauge",
    "engine",
    "bolt",
    "recycle",
    "hand-stop",
    "road",
    "shield-check",
    "plug",
    "clock",
    "route",
    "key",
    "map-pin",
    "navigation",
    "map-search",
    "wifi",
    "wifi-off",
    "sun",
    "cloud-rain",
    "cloud-off",
    "battery-charging",
]


def read(p):
    """Lit un fichier texte en UTF-8."""
    return Path(p).read_text(encoding=U)


icons = {}
for n in NAMES:
    t = (SRC / f"{n}.svg").read_text(encoding=U)
    icons[n] = "".join(
        x.replace(" />", "/>") for x in re.findall(r"<path[^>]*/>", t) if 'stroke="none"' not in x
    )
ver = re.search(r'VERSION = "([^"]+)"', read("src/com/zerogen3/relay/RelayService.java")).group(1)
# icône écran d'accueil iOS intégrée : aucun téléchargement
touch = (
    "data:image/png;base64," + base64.b64encode(Path("assets/icon-180.png").read_bytes()).decode()
)
splash = read("art/splash.html")
# langues proposées : celles des fichiers assets/lang/page.xx.json, français d'abord (0.13.0)
packs = [json.loads(read(f)) for f in sorted(Path("assets/lang").glob("page.*.json"))]
packs.sort(key=lambda p: (p["lang"] != "fr", p["langName"]))
Path("assets/lang/langs.txt").write_text(" ".join(p["lang"] for p in packs) + "\n", encoding=U)
opts = "".join(f'<option value="{p["lang"]}">{p["langName"]}</option>' for p in packs)
page = (
    read("page.html")
    .replace("__LANG_OPTS__", opts)
    .replace("__ICONS__", json.dumps(icons))
    .replace("__PAGE_VER__", ver)
    .replace("__TOUCH_ICON__", touch)
    .replace("__SPLASH__", splash)
)
Path("assets/index.html").write_text(page, encoding=U)
# service worker : début du document (icône, titre) + écran de chargement,
# envoyés avant la page
head = re.search(r"<head>(.*?)<style>", page, re.DOTALL).group(1)
TAGS = "".join(
    re.findall(
        r'<meta charset[^>]*>|<meta name="viewport"[^>]*>|<meta name="apple-[^>]*>'
        r'|<link rel="apple-touch-icon"[^>]*>|<title>[^<]*</title>',
        head,
    )
)
prefix = '<!DOCTYPE html><html lang="__LANG__"><head>' + TAGS + "</head><body>" + splash
sw = read("sw.src.js").replace("__PAGE_VER__", ver).replace("__PREFIX__", json.dumps(prefix))
Path("assets/sw.js").write_text(sw, encoding=U)
print("assets/index.html", len(page))

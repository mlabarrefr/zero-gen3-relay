"""Réglages communs des tests de la page : chemins, serveur de test, page de démonstration."""

import json
import os
import re
from pathlib import Path

ROOT = str(Path(__file__).resolve().parents[2])
# dossier de travail : captures d'écran, journaux du serveur, certificats de test
W = os.environ.get("ZGR_WORK", ROOT + "/build/test")
Path(W).mkdir(parents=True, exist_ok=True)
ANDROID = "/usr/lib/android-sdk/platforms/android-23/android.jar"
BC = [f"{ROOT}/libs/{n}-1.85.jar" for n in ("bcprov", "bcutil", "bcpkix")]
CP = ":".join([W + "/classes", ROOT, ROOT + "/build/obj", *BC, ANDROID])
os.environ["JAVA_TOOL_OPTIONS"] = f"-Duser.language=fr -Dzg.work={W}"


def read(path):
    """Texte d'un fichier."""
    return Path(path).read_text(encoding="utf-8")


# page de démonstration ouverte sans relais : comme lui, y met les textes ; toutes les langues, choisies par ?lang=
# ou le réglage, et un faux téléchargement pour le changement de langue
PICK = """((P)=>{const f=window.fetch;window.fetch=(u,o)=>{const m=/^\\/lang\\/page\\.(\\w+)\\.json$/.exec(u);
return m&&location.protocol==='file:'?Promise.resolve(new Response(JSON.stringify(P[m[1]]))):f(u,o)};
let l=new URLSearchParams(location.search).get('lang')||'auto';try{l=l==='auto'?localStorage.getItem('zgLang')||l:l}catch(e){}
const n=navigator.language.slice(0,2);return P[P[l]?l:P[n]?n:'en']})(%s)"""


def demo_page():
    """Écrit la page de démonstration et rend son adresse."""
    packs = {f.name.split(".")[1]: json.loads(read(f)) for f in sorted(Path(ROOT, "assets/lang").glob("page.*.json"))}
    text = json.dumps(packs, ensure_ascii=False).replace("<", "\\u003c")
    out = Path(W, "index.html")
    out.write_text(read(ROOT + "/assets/index.html").replace("__PACK__", PICK % text).replace("__LANG__", "fr"), encoding="utf-8")
    return f"file://{out}"


PAGE = demo_page()
VER = re.search(r'VERSION = "([^"]+)"', read(ROOT + "/src/com/zerogen3/relay/RelayService.java"))[1]


def later(n):
    """Version suivante, n crans plus loin (0.12.7 donne 0.12.8 pour n = 1)."""
    p = VER.split(".")
    return ".".join([*p[:-1], str(int(p[-1]) + n)])


def hook(src=None):
    """Page de démonstration dont les fonctions internes sont appelables : window.__h(code)."""
    html = read(src or PAGE[len("file://") :])
    end = html.rindex("})();")
    out = Path(W, "hook.html")
    out.write_text(html[:end] + "window.__h=(c)=>eval(c);\n" + html[end:], encoding="utf-8")
    return f"file://{out}"

"""Réglages communs des tests de la page : chemins, serveur de test, page de démonstration."""

import os
import re
from pathlib import Path

ROOT = str(Path(__file__).resolve().parents[2])
# dossier de travail : captures d'écran, journaux du serveur, certificats de test
W = os.environ.get("ZGR_WORK", ROOT + "/build/test")
Path(W).mkdir(parents=True, exist_ok=True)
ANDROID = "/usr/lib/android-sdk/platforms/android-23/android.jar"
BC = [f"{ROOT}/libs/{n}-1.85.jar" for n in ("bcprov", "bcutil", "bcpkix")]
CP = ":".join([W + "/classes", ROOT + "/build/obj", *BC, ANDROID])
os.environ["JAVA_TOOL_OPTIONS"] = f"-Duser.language=fr -Dzg.work={W}"


def read(path):
    """Texte d'un fichier."""
    return Path(path).read_text(encoding="utf-8")


PAGE = f"file://{ROOT}/assets/index.html"
VER = re.search(r'VERSION = "([^"]+)"', read(ROOT + "/src/com/zerogen3/relay/RelayService.java"))[1]


def later(n):
    """Version suivante, n crans plus loin (0.12.7 donne 0.12.8 pour n = 1)."""
    p = VER.split(".")
    return ".".join([*p[:-1], str(int(p[-1]) + n)])


def hook():
    """Page de démonstration dont les fonctions internes sont appelables : window.__h(code)."""
    html = read(PAGE[len("file://") :])
    end = html.rindex("})();")
    out = Path(W, "hook.html")
    out.write_text(html[:end] + "window.__h=(c)=>eval(c);\n" + html[end:], encoding="utf-8")
    return f"file://{out}"

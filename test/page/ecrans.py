"""Photos de tous les écrans, pour prouver qu'un changement interne ne modifie rien à l'affichage.

python3 test/page/ecrans.py prendre <dossier> [index.html]   une image et tous les textes par écran
python3 test/page/ecrans.py comparer <avant> <après>         écarts d'images et de textes, écran par écran
Données de démonstration, heure figée, français et anglais, deux tailles et deux thèmes.
"""

import json
import re
import sys
from pathlib import Path

from PIL import Image, ImageChops
from playwright.sync_api import sync_playwright

import env

PASSES = [
    ("fr-402", "fr", 402, "theme=dark&size=100", {}),
    ("en-402", "en", 402, "theme=dark&size=100", {}),
    ("fr-320", "fr", 320, "theme=light&size=115", {"zgUnit": "mph", "zgTemp": "f"}),
    ("en-320", "en", 320, "theme=light&size=115", {"zgUnit": "mph", "zgTemp": "f"}),
]
STILL = "()=>document.getAnimations().forEach(a=>{try{a.finish()}catch(e){a.cancel()}})"
# tous les textes de la page, cachés compris, dans l'ordre du document
TEXTS = """()=>{const out=[],w=document.createTreeWalker(document.body,NodeFilter.SHOW_ELEMENT|NodeFilter.SHOW_TEXT);
let n;while((n=w.nextNode())){if(n.nodeType===3){const t=n.nodeValue.replace(/\\s+/g,' ').trim();
if(t&&!/^(SCRIPT|STYLE)$/.test(n.parentNode.nodeName))out.push(t);continue}
for(const a of ['placeholder','aria-label','title','alt'])if(n.getAttribute(a))out.push(a+'='+n.getAttribute(a));}
out.push('lang='+document.documentElement.lang,'title='+document.title);return out}"""
ACCS = ("aff", "gps", "dz", "moto", "nrj", "bk", "sec", "diag")
RELS = ("app", "phone", "ble", "setup", "maps")


class Walk:
    """Parcours de la page de démonstration ; une photo par état."""

    def __init__(self, pg, out, name):
        self.pg, self.out, self.name, self.n = pg, out, name, 0

    def js(self, code, ms=600):
        """Exécute du code de la page, puis fait avancer son horloge."""
        self.pg.evaluate("(c)=>{window.__h(c)}", code)
        self.pg.clock.run_for(ms)

    def tap(self, sel, ms=600, nth=0):
        """Appui sur un élément, même sous la ligne de flottaison."""
        ok = self.pg.evaluate("([s,n])=>{const e=document.querySelectorAll(s)[n];if(e)e.click();return !!e}", [sel, nth])
        if not ok:
            print(f"ABSENT {self.name} {sel}")
        self.pg.clock.run_for(ms)

    def shot(self, label):
        """Image de la page entière et liste de ses textes."""
        self.pg.wait_for_timeout(120)
        self.pg.clock.run_for(300)
        self.pg.evaluate(STILL)
        self.n += 1
        f = Path(self.out, f"{self.name}-{self.n:02d}-{label}")
        self.pg.screenshot(path=f"{f}.png", full_page=True, animations="disabled")
        f.with_suffix(".json").write_text(json.dumps(self.pg.evaluate(TEXTS), ensure_ascii=False, indent=0), encoding="utf-8")

    def tab(self, k):
        """Onglet de la barre du bas."""
        self.tap(f"#tabs button[data-k={k}]", 1200)

    def home(self):
        """Accueil, détail des modes, mesure de performance."""
        self.shot("accueil")
        self.tap("#bMode")
        self.tap("[data-tip=tipModes]")
        self.shot("accueil-modes")
        self.tap("#bMode")
        self.tap("#bPerf")
        self.shot("performance-choix")
        self.tap("#segPerfEnd button[data-v=t]")
        self.shot("performance-duree")
        self.tap("#bPerfGo")
        self.shot("performance-avertissement")
        self.tap("#bPerfOk", 4000)
        self.shot("performance-en-cours")
        self.js("0", 20000)
        self.shot("performance-suite")
        self.tap("#bPerfStop", 1500)
        self.shot("performance-arret")

    def gps(self):
        """Recherche, itinéraire, départ, envoi, position de la moto."""
        self.tab("gps")
        self.shot("gps")
        self.js("$('addr').value='1 place de l’Exemple';document.querySelector('.srchBtn').click()", 1500)
        self.shot("gps-resultats")
        self.tap("#cands button", 2500)
        self.shot("gps-itineraire")
        self.tap("#bDep")
        self.js("$('depWheel').scrollTop=88", 900)
        self.shot("gps-depart")
        self.tap("#bGo", 1500)
        self.shot("gps-envoi")
        self.js("0", 9000)
        self.shot("gps-envoye")
        self.tap("#bGps", 1500)
        self.shot("gps-moto")

    def logs(self):
        """Journaux : mois, année, listes, détails, export, effacement."""
        self.tab("jrn")
        self.tap("[data-tip=tipJrn]")
        self.tap("#bJrnTot")
        self.shot("journaux-mois")
        self.tap("#capHead")
        self.shot("journaux-capacite")
        for k in ("trips", "charges", "perfs"):
            self.tap(f"#jrnInfo button[data-e={k}]")
            self.shot(f"journaux-{k}")
            if self.pg.locator("#jShB button[data-i]").count():
                self.tap("#jShB button[data-i]", 1500)
                self.shot(f"journaux-{k}-detail")
            self.tap("#bJClose")
        self.tap("#bJrnMenu")
        self.tap("#bJrnMExp")
        self.shot("journaux-export")
        self.js("$('jxPer').selectedIndex=$('jxPer').options.length-1;$('jxPer').dispatchEvent(new Event('change'))")
        self.shot("journaux-export-dates")
        self.tap("#bJClose")
        self.tap("#bJrnMenu")
        self.tap("#bJrnMClr")
        self.shot("journaux-effacer")
        self.tap("#jClr button[data-k=trips]")
        self.shot("journaux-effacer-confirmer")
        self.tap("#bJClose")
        self.tap("#segJrn button[data-v=y]")
        self.shot("journaux-annee")

    def relay(self):
        """Écran Relais, tout ouvert, puis avec des problèmes."""
        self.tab("relay")
        self.shot("relais")
        for k in RELS:
            self.tap(f"#rel-{k} .accH")
        self.shot("relais-ouvert")
        self.js(
            "Object.assign(demoRelay,{batt:17,plugged:false,bleConnected:false,setupOk:6,"
            "setupMissing:['accès aux notifications'],setupMissingEn:['notification access']});relayShow(demoRelay)"
        )
        self.shot("relais-problemes")

    def settings(self):
        """Les huit rubriques des Réglages, toutes les aides ouvertes, puis les formulaires."""
        self.tab("admin")
        self.shot("reglages")
        for k in ACCS:
            self.tap(f"#acc-{k} .accH", 1200)
            self.pg.evaluate("(k)=>document.querySelectorAll('#acc-'+k+' .ib').forEach(b=>b.click())", k)
            self.shot(f"reglages-{k}")
            getattr(self, "more_" + k, lambda: None)()

    def more_gps(self):
        """Ajout d'une zone : source, Geofabrik, Overpass."""
        self.tap("#bZoneAdd")
        self.shot("zones-source")
        self.tap("#bSrcGo", 1200)
        self.shot("zones-geofabrik")
        self.tap("#bGfNo")
        self.tap("#bZoneAdd")
        self.tap("#srcOp")
        self.tap("#bSrcGo", 1200)
        self.shot("zones-overpass")

    def more_moto(self):
        """Lecture des codes défaut."""
        self.tap("#bFl", 2500)
        self.shot("codes-defaut")

    def more_nrj(self):
        """Tarif heures pleines / creuses, puis enregistrement."""
        self.js("$('tarSel').value='hphc';$('tarSel').dispatchEvent(new Event('change'))")
        self.shot("tarif-hphc")
        self.tap("#bTarSave", 800)
        self.shot("tarif-enregistre")

    def more_sec(self):
        """Code de secours : formulaire, puis erreur."""
        self.tap("#bRc")
        self.tap("#bRcOk")
        self.shot("code-secours")

    def more_diag(self):
        """Test d'affichage et journal du relais."""
        self.tap("#bTest", 800)
        self.shot("test-affichage")
        self.tap("#bLog", 1200)
        self.shot("journal-relais")


def take(out, src):
    """Toutes les passes ; rend le nombre de photos."""
    Path(out).mkdir(parents=True, exist_ok=True)
    page, n = env.hook(src), 0
    with sync_playwright() as p:
        b = p.chromium.launch()
        for name, lang, width, args, prefs in PASSES:
            c = b.new_context(
                viewport={"width": width, "height": 874}, locale="fr-FR" if lang == "fr" else "en-GB", timezone_id="Europe/Paris"
            )
            c.route(re.compile("^https?://"), lambda r: r.abort())
            c.add_init_script("Math.random=()=>0.42;" + "".join(f"localStorage.setItem('{k}','{v}');" for k, v in prefs.items()))
            pg = c.new_page()
            pg.on("pageerror", lambda e: print("ERREUR", e))
            pg.clock.install(time="2026-12-27T10:00:00+01:00")
            pg.goto(f"{page}?{args}&lang={lang}")
            pg.add_style_tag(
                content="*,*::before,*::after{transition:none!important;animation:none!important}#gaugeBolt{visibility:hidden}"
            )
            pg.clock.run_for(2500)
            w = Walk(pg, out, name)
            for part in (w.home, w.gps, w.logs, w.relay, w.settings):
                part()
            n += w.n
            c.close()
        b.close()
    return n


def same_image(a, b):
    """Nombre de points différents entre deux images (-1 : tailles différentes)."""
    x, y = Image.open(a).convert("RGB"), Image.open(b).convert("RGB")
    if x.size != y.size:
        return -1
    seen = ImageChops.difference(x, y).convert("L").point(lambda v: 255 if v > 40 else 0)
    return seen.histogram()[255]


def compare(before, after):
    """Écarts entre deux dossiers de photos ; rend leur nombre."""
    names = sorted({f.stem for d in (before, after) for f in Path(d).glob("*.json")})
    bad = 0
    for n in names:
        a, b = Path(before, n + ".json"), Path(after, n + ".json")
        if not (a.exists() and b.exists()):
            bad += 1
            print(f"ÉCHEC {n} : écran absent d'un côté")
            continue
        ta, tb = json.loads(env.read(a)), json.loads(env.read(b))
        px = same_image(a.with_suffix(".png"), b.with_suffix(".png"))
        gap = [(x, y) for x, y in zip(ta, tb) if x != y][:4]
        if ta == tb and px == 0:
            print(f"OK   {n} : {len(ta)} textes et image identiques")
            continue
        bad += 1
        print(f"ÉCHEC {n} : textes {len(ta)}/{len(tb)} {gap}, points différents {px}")
    print(f"{len(names)} écrans comparés, {bad} écart(s)")
    return bad


if __name__ == "__main__":
    if sys.argv[1] == "comparer":
        sys.exit(1 if compare(sys.argv[2], sys.argv[3]) else 0)
    print(take(sys.argv[2], sys.argv[3] if len(sys.argv) > 3 else None), "photos")

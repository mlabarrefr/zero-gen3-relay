import env
import subprocess, time, re
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)[:300]))


WANT = {
    "aff": ["dispPrefs"],
    "gps": ["routeRain", "arrBatt", "limDash", "speedDash", "zoneList", "limVerb", "stopSel"],
    "dz": ["dzOn", "bRadUp", "dzPn", "dzLen0"],
    "moto": ["admLink", "bRelease", "tripsOn", "traceOn", "bFl"],
    "nrj": ["tarSel", "tCap"],
    "bk": ["bkPw", "bkGet"],
    "sec": ["lockNote", "rcState"],
    "diag": ["tMan", "bTest", "bCapture", "keepSel", "navMeasure", "capOn", "bLog", "demoOn"],
}
F = env.PAGE
srv = None
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=["--no-proxy-server"])
        errs = []
        for L in ("fr", "en"):
            for th, w, size in (("dark", 402, 100), ("light", 375, 130), ("dark", 320, 115)):
                pg = b.new_page(viewport={"width": w, "height": 874}, device_scale_factor=2, locale="fr-FR")
                pg.on("pageerror", lambda e: errs.append(str(e)))
                pg.goto(f"{F}?size={size}&theme={th}&lang={L}")
                pg.wait_for_timeout(600)
                T = f"{L} {th} {w} "
                pg.click("#tabs button[data-k=admin]")
                pg.wait_for_timeout(300)
                t = pg.locator("#admin .accH .t").all_inner_texts()
                ck(
                    T + "8 rubriques",
                    t
                    == (
                        [
                            "Affichage",
                            "GPS et guidage",
                            "Zones de danger",
                            "Moto",
                            "Énergie et coûts",
                            "Sauvegarde",
                            "Codes d’accès",
                            "Diagnostic",
                        ]
                        if L == "fr"
                        else [
                            "Display",
                            "GPS and guidance",
                            "Danger zones",
                            "Bike",
                            "Energy and costs",
                            "Backup",
                            "Access codes",
                            "Diagnostics",
                        ]
                    ),
                    t,
                )
                ck(T + "aucune carte oubliée", pg.evaluate("[...document.querySelectorAll('#admin > .card')].length") == 0)
                pg.screenshot(path=env.W + f"/s-{L}-{th}-{w}.png")
                for k, ids in WANT.items():
                    pg.click(f"#acc-{k} .accH")
                    pg.wait_for_timeout(350)
                    bad = [i for i in ids if not pg.evaluate(f"!!document.querySelector('#acc-{k} #{i}')")]
                    ck(T + k + " : contenu", not bad, bad)
                    ck(
                        T + k + " : seule ouverte, rien ne dépasse",
                        pg.locator("#admin .acc.open").count() == 1 and pg.evaluate("document.documentElement.scrollWidth<=innerWidth"),
                    )
                    if k in ("aff", "gps", "moto", "sec", "diag"):
                        pg.locator(f"#acc-{k}").screenshot(path=env.W + f"/{k}-{L}-{th}-{w}.png")
                pg.click("#acc-gps .accH")
                pg.wait_for_timeout(300)
                pg.click("button[data-tip=tipStop]")
                ck(T + "bulle arrêt", pg.is_visible("#tipStop"))
                pg.select_option("#stopSel", "30")
                pg.wait_for_timeout(2500)
                ck(T + "délai gardé (démo)", pg.input_value("#stopSel") == "30")
                ck(
                    T + "arrêt aligné",
                    pg.evaluate(
                        "(()=>{const r=e=>document.querySelector(e).getBoundingClientRect().right;return Math.abs(r('#stopSel')-r('#limDash'))<1.5})()"
                    ),
                )
                pg.close()
        pg = b.new_page(viewport={"width": 402, "height": 874})
        pg.goto(F + "?app=1&mode=local&lang=fr")
        pg.wait_for_timeout(600)
        pg.click("#tabs button[data-k=admin]")
        pg.click("#acc-gps .accH")
        ck("autonome : pas d’arrêt automatique", pg.is_hidden("#stopCard"))
        pg.click("#acc-diag .accH")
        ck("appli : pas de mode démo", pg.is_hidden("#demoCard"))
        pg.close()
        log = open(env.W + "/wo24.log", "w")
        srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=log, stderr=subprocess.STDOUT)
        time.sleep(4)
        sent = lambda: [l for l in open(env.W + "/wo24.log", encoding="utf8") if l.startswith("SETTING") and "lang=" in l]
        c = b.new_context(viewport={"width": 402, "height": 874}, locale="fr-FR", ignore_https_errors=True)
        pg = c.new_page()
        pg.on("pageerror", lambda e: errs.append(str(e)))
        pg.goto("https://127.0.0.2:8443/")
        pg.wait_for_timeout(800)
        pg.fill("#pinIn", "1234")
        pg.click("#bPin")
        pg.wait_for_timeout(4000)
        st = lambda: pg.evaluate(
            "fetch('/api/state',{headers:{'X-Token':localStorage.getItem('relayToken')}}).then(r=>r.json()).then(s=>[s.dashLang,s.dashUnit,s.autoStopSec])"
        )
        ck("relais ancien (sans langue connue) : rien envoyé", not sent(), sent())
        P = lambda q, o: pg.evaluate(
            "([q,o])=>fetch(q,{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams(o)})",
            [q, o],
        )
        P("/api/setting", {"lang": "en", "unit": "mph"})
        pg.wait_for_timeout(6500)
        ck("à la connexion : le relais prend français et km", st()[:2] == ["fr", "kmh"], st())
        n = len(sent())
        pg.wait_for_timeout(8000)
        ck("pas de renvoi en boucle", len(sent()) == n and n == 2, (n, sent()))
        pg.click("#tabs button[data-k=admin]")
        pg.click("#acc-aff .accH")
        pg.select_option("#dspLang", "en")
        pg.wait_for_timeout(1500)
        ck("anglais choisi : relais en anglais", st()[:2] == ["en", "kmh"], st())
        pg.select_option("#dspUnit", "mph")
        pg.wait_for_timeout(1500)
        ck("miles choisis : relais en miles", st()[:2] == ["en", "mph"], st())
        pg.select_option("#dspLang", "auto")
        pg.select_option("#dspUnit", "kmh")
        pg.wait_for_timeout(2500)
        ck("retour : français, km", st()[:2] == ["fr", "kmh"], st())
        n = len(sent())
        pg.select_option("#dspTheme", "light")
        pg.select_option("#dspTemp", "f")
        pg.wait_for_timeout(1500)
        ck("thème, température : rien au relais", len(sent()) == n)
        pg.select_option("#dspTemp", "c")
        pg.click("#acc-gps .accH")
        pg.select_option("#stopSel", "15")
        pg.wait_for_timeout(2500)
        ck("délai d’arrêt enregistré", st()[2] == 15 and pg.input_value("#stopSel") == "15", st())
        P("/api/x/fnew", {"c": "8"})
        pg.wait_for_timeout(6500)
        pg.click("#tabs button[data-k=home]")
        pg.locator(".pl[data-id=flt]").click()
        pg.wait_for_timeout(600)
        ck("pastille code défaut : Moto, carte visible", pg.is_visible("#flCard") and pg.locator("#acc-moto.open").count() == 1)
        pg.evaluate("localStorage.setItem('zgDemo','1')")
        pg.reload()
        pg.wait_for_timeout(1500)
        n = len(sent())
        pg.locator(".pl[data-id=demo]").click()
        pg.wait_for_timeout(500)
        ck("pastille démo : Diagnostic", pg.is_visible("#demoOn"))
        pg.click("#acc-aff .accH")
        pg.select_option("#dspLang", "en")
        pg.wait_for_timeout(1500)
        ck("démo : rien envoyé", len(sent()) == n)
        ck("aucune erreur JS", not errs, errs)
        b.close()
finally:
    if srv:
        srv.kill()

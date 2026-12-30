import env
import journaux as jh
import subprocess, time
from playwright.sync_api import sync_playwright

R = []


def ck(n, ok, i=""):
    R.append(ok)
    print(("OK  " if ok else "ÉCHEC ") + n, i)


with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    pg = b.new_page(viewport={"width": 390, "height": 844}, locale="fr-FR")
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.goto(env.PAGE)
    pg.wait_for_timeout(1200)
    for k in ["relay", "gps", "jrn", "admin", "home"]:
        pg.click(f"#tabs button[data-k={k}]")
        pg.wait_for_timeout(400)
        vis = pg.evaluate("['home','relayScr','navScr','jrnScr','admin','perfScr'].filter(i=>!document.getElementById(i).hidden)")
        ck(f"onglet {k} : un seul écran visible", len(vis) == 1, vis)
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(300)
    pg.click("#segJrn button[data-v=y]")
    pg.wait_for_timeout(200)
    ck(
        "journaux : bouton Année allumé seul",
        pg.evaluate("[...document.querySelectorAll('#segJrn button.on')].map(b=>b.dataset.v).join()") == "y",
    )
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(300)
    pg.click("#acc-nrj .accH")
    pg.wait_for_timeout(500)
    pg.select_option("#tarSel", "base")
    pg.wait_for_timeout(100)
    ck("tarif : prix unique affiché", pg.is_visible("#tBase") and pg.is_hidden("#tHp"))
    pg.select_option("#tarSel", "hphc")
    pg.wait_for_timeout(100)
    ck("tarif : HP/HC affiché", pg.is_hidden("#tBase") and pg.is_visible("#tHp"))
    ck("aucune erreur de page (démo)", not errs, errs[:2])
    b.close()
srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT)
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True)
    pg = c.new_page()
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(800)
    pg.fill("#pinIn", "1234")
    pg.click("#bPin")
    pg.wait_for_timeout(2500)
    pg.click("#tabs button[data-k=relay]")
    pg.wait_for_timeout(1500)
    ck("relais : écran affiché", pg.is_visible("#relayScr"))
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(500)
    ck("réglages : écran affiché, relais masqué", pg.is_visible("#admin") and pg.is_hidden("#relayScr"))
    ck("aucune erreur de page (relais de test)", not errs, errs[:2])
    b.close()
srv.kill()
print(sum(R), "/", len(R))

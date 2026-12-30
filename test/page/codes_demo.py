import env
import subprocess, time
from playwright.sync_api import sync_playwright

R = []


def ck(n, ok, i=""):
    R.append(ok)
    print(("OK  " if ok else "ÉCHEC ") + n, i)


with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    pg = b.new_page(viewport={"width": 390, "height": 844}, device_scale_factor=2, locale="fr-FR")
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.goto(env.PAGE)
    pg.wait_for_timeout(1200)
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(300)
    pg.click("#acc-sec .accH")
    pg.wait_for_timeout(500)
    ck("démo : pas de faux code d’accès", pg.is_hidden("#lockCode") and "démo" in pg.inner_text("#lockNote"), pg.inner_text("#lockNote"))
    ck("démo : code de secours non choisi", pg.inner_text("#rcState") == "non choisi" and pg.is_visible("#bRc"))
    b.close()
srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT)
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True)
    pg = c.new_page()
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    shared = []
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(800)
    pg.fill("#pinIn", "1234")
    pg.click("#bPin")
    pg.wait_for_timeout(2500)
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(300)
    pg.click("#acc-sec .accH")
    pg.wait_for_timeout(1200)
    ck("relais : non choisi", pg.inner_text("#rcState") == "non choisi")
    pg.click("#bRc")
    pg.wait_for_timeout(200)
    ck("formulaire ouvert, bouton masqué", pg.is_visible("#rcForm") and pg.is_hidden("#bRc"))
    pg.fill("#rcIn1", "123456")
    pg.fill("#rcIn2", "123456")
    pg.click("#bRcOk")
    pg.wait_for_timeout(300)
    ck("suite refusée", "suite qui monte ou descend" in pg.inner_text("#rcErr"), pg.inner_text("#rcErr"))
    pg.fill("#rcIn1", "121212")
    pg.fill("#rcIn2", "121213")
    pg.click("#bRcOk")
    pg.wait_for_timeout(300)
    ck("confirmation différente refusée", "différents" in pg.inner_text("#rcErr"))
    pg.fill("#rcIn2", "121212")
    pg.click("#bRcOk")
    pg.wait_for_timeout(1000)
    ck("choisi : état et date", pg.inner_text("#rcState").startswith("choisi le"), pg.inner_text("#rcState"))
    ck("bouton enregistrer avec le code", pg.inner_text("#bRcSave") == "Enregistrer le code et le mot de passe de sauvegarde")
    pg.evaluate("document.getElementById('rcCard').scrollIntoView({block:'center'})")
    pg.screenshot(path=env.W + "/v0119.png")
    pg.reload()
    pg.wait_for_timeout(2500)
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(300)
    pg.click("#acc-sec .accH")
    pg.wait_for_timeout(1200)
    ck("après rechargement : choisi, plus de bouton Choisir", pg.inner_text("#rcState").startswith("choisi le") and pg.is_hidden("#bRc"))
    ck("après rechargement : seul le mot de passe à enregistrer", pg.inner_text("#bRcSave") == "Enregistrer le mot de passe de sauvegarde")
    ck("code jamais gardé sur la page", "121212" not in pg.evaluate("JSON.stringify(localStorage)"))
    r = pg.evaluate(
        "fetch('/api/recovery',{method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded','X-Token':localStorage.getItem('relayToken')},body:'code=551203'}).then(r=>r.status)"
    )
    ck("relais : second choix refusé (409)", r == 409, r)
    ck("pas d’erreur JS", not errs, errs[:2])
    b.close()
srv.kill()
print(sum(R), "/", len(R))

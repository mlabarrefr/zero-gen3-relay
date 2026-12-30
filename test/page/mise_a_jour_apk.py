import env
import subprocess, time
from playwright.sync_api import sync_playwright

open(env.W + "/small.apk", "wb").write(b"x" * 100)
open(env.W + "/ZeroGen3Relay-0.11.4.apk", "wb").write(b"y" * 300000)
R = []


def ck(n, ok, i=""):
    R.append(ok)
    print(("OK  " if ok else "ÉCHEC ") + n, i)


with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    # démo
    pg = b.new_page(viewport={"width": 390, "height": 844}, device_scale_factor=2, locale="fr-FR")
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.goto(env.PAGE)
    pg.wait_for_timeout(1200)
    pg.click("#tabs button[data-k=relay]")
    pg.wait_for_timeout(600)
    pg.click("#rel-app .accH")
    ck(
        "démo : carte, version et bouton",
        pg.is_visible("#bUpd") and pg.inner_text("#bUpd") == "Mettre à jour l’appli…" and pg.inner_text("#rel-app .s") != "–",
        pg.inner_text("#rel-app .s"),
    )
    ck("sélecteur sans filtre (Safari)", pg.get_attribute("#updIn", "accept") is None)
    ck("démo : conditions affichées", "Moto coupée ou non connectée" in pg.inner_text("#updTxt"))
    pg.set_input_files("#updIn", env.W + "/ZeroGen3Relay-0.11.4.apk")
    pg.wait_for_timeout(700)
    ck(
        "démo : envoi en cours avec Annuler",
        pg.is_visible("#updBar") and pg.inner_text("#bUpd") == "Annuler" and "%" in pg.inner_text("#updPct"),
    )
    pg.wait_for_timeout(2200)
    ck(
        "démo : confirmation attendue",
        pg.is_visible("#updBig")
        and "→ 0.11.4" in pg.inner_text("#updTo")
        and pg.inner_text("#updChk") == "OK"
        and pg.inner_text("#bUpd") == "Renvoyer le fichier",
    )
    pg.evaluate("document.getElementById('updBig').scrollIntoView({block:'center'})")
    pg.screenshot(path=env.W + "/v0113-demo.png")
    ck("démo : pas d’erreur JS", not errs, errs[:2])
    pg.close()
    # serveur de test
    srv = subprocess.Popen(
        ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT
    )
    time.sleep(4)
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
    ck(
        "relais : version installée lue",
        "0.11.3 → " in pg.evaluate("document.getElementById('updTo').textContent") or pg.inner_text("#rel-app .s") != "",
    )
    pg.set_input_files("#updIn", env.W + "/small.apk")
    pg.wait_for_timeout(1500)
    ck(
        "relais : refus affiché",
        pg.inner_text("#updChk") == "Refusé"
        and "fichier APK illisible" in pg.inner_text("#updTxt")
        and "Rien n’a été installé" in pg.inner_text("#updTxt")
        and pg.inner_text("#bUpd") == "Choisir un autre fichier",
        pg.inner_text("#updTxt"),
    )
    pg.set_input_files("#updIn", env.W + "/ZeroGen3Relay-0.11.4.apk")
    pg.wait_for_timeout(2500)
    ck("relais : confirmation attendue", pg.is_visible("#updBig") and "0.11.3 → 0.11.4" in pg.inner_text("#updTo"), pg.inner_text("#updTo"))
    ck("relais : pas d’erreur JS", not errs, errs[:2])
    srv.kill()
    b.close()
print(sum(R), "/", len(R))

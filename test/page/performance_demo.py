import env
import journaux as jh
import time, subprocess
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
    pg.wait_for_timeout(1500)
    ck(
        "bouton damier visible, actif",
        pg.is_visible("#bPerf") and pg.evaluate("getComputedStyle(document.getElementById('perfIc')).opacity") == "1",
    )
    pg.screenshot(path=env.W + "/v0110-accueil.png")
    pg.click("#bPerf")
    pg.wait_for_timeout(400)
    ck("page Performance ouverte, barre du bas visible", pg.is_visible("#perfScr") and pg.is_visible("#tabs"))
    ck(
        "5 types, seul « Départ arrêté » actif et choisi",
        pg.locator("#perfTypes button").count() == 5
        and pg.locator("#perfTypes button:disabled").count() == 4
        and pg.get_attribute("#perfTypes button >> nth=0", "aria-pressed") == "true",
    )
    ck("3 essais par défaut", "après le 3e essai" in pg.inner_text("#perfEndTxt"))
    pg.click("#segPerfEnd button[data-v=t]")
    pg.wait_for_timeout(200)
    ck(
        "durée : 5/10/20 min, 10 choisi",
        pg.inner_text("#segPerfVal").replace("\n", " ") == "5 min 10 min 20 min" and pg.inner_text("#segPerfVal button.on") == "10 min",
        pg.inner_text("#segPerfVal").replace("\n", " "),
    )
    pg.click("#segPerfVal button >> nth=2")
    pg.wait_for_timeout(200)
    ck("20 min choisi", "au bout de 20 min" in pg.inner_text("#perfEndTxt"))
    pg.click("#segPerfEnd button[data-v=n]")
    pg.wait_for_timeout(200)
    pg.screenshot(path=env.W + "/v0110-page.png", full_page=True)
    pg.click("#bPerfGo")
    pg.wait_for_timeout(300)
    ck("confirmation affichée", pg.is_visible("#perfSheet") and "seul responsable" in pg.inner_text("#perfSheet"))
    pg.screenshot(path=env.W + "/v0110-confirmation.png")
    pg.click("#bPerfCancel")
    pg.wait_for_timeout(200)
    ck("Annuler ferme sans démarrer", pg.is_hidden("#perfSheet") and pg.is_visible("#perfSetup"))
    pg.click("#bPerfGo")
    pg.wait_for_timeout(200)
    pg.click("#bPerfOk")
    pg.wait_for_timeout(2500)
    ck("mesure démarrée : calibrage", pg.is_visible("#perfRunV") and "Calibrage" in pg.inner_text("#perfStep"), pg.inner_text("#perfStep"))
    ck("texte du tableau de bord", pg.inner_text("#perfDash") == "Restez arrêté 3 s\nCalibrage en cours", repr(pg.inner_text("#perfDash")))
    ck("bouton damier vert", "ok" in pg.get_attribute("#perfIc", "class"))
    pg.wait_for_timeout(13000)
    ck("essai en cours : 0-50 affiché", "0-50 : 2,8 s" in pg.inner_text("#perfRes"), pg.inner_text("#perfRes").replace("\n", " | "))
    pg.screenshot(path=env.W + "/v0110-mesure.png")
    pg.click("#bPerfStop")
    pg.wait_for_timeout(2500)
    ck("Arrêter : retour au choix du test", pg.is_visible("#perfSetup"))
    pg.click("#bPerfBack")
    pg.wait_for_timeout(300)
    ck("← Accueil", pg.is_visible("#home"))
    jh.goto(pg)
    t = jh.tot(pg)
    ck(
        "Journaux : totaux des performances",
        "Essais enregistrés\n3" in t and "Meilleur 0-50\n2,7 s" in t and "Meilleur 0-100\n5,5 s" in t,
        t.replace("\n", " | ")[-200:],
    )
    d = jh.ent(pg, "perfs", 0)
    ck("détail d’un essai", "2,9 s" in d and "Batterie au départ" in d, d)
    jh.shut(pg)
    ck("aucune erreur JS", not errs, str(errs[:3]))
    pg2 = b.new_page(viewport={"width": 390, "height": 844}, locale="en-GB")
    pg2.add_init_script("localStorage.setItem('zgLang','en')")
    pg2.goto(env.PAGE)
    pg2.wait_for_timeout(1200)
    pg2.click("#bPerf")
    pg2.wait_for_timeout(300)
    pg2.click("#bPerfGo")
    pg2.wait_for_timeout(300)
    ck(
        "anglais : page et confirmation",
        "Standing start" in pg2.inner_text("#perfTypes")
        and "You alone are responsible" in pg2.inner_text("#perfSheet")
        and pg2.inner_text("#bPerfOk") == "I understand, start",
        pg2.inner_text("#bPerfOk"),
    )
    b.close()
print(sum(R), "/", len(R))

"""Langue de la page (0.13.0) : une seule sur le téléphone, l'autre téléchargée depuis le relais au changement."""

import signal
import subprocess
import time

from playwright.sync_api import sync_playwright

import env

HOST = "https://127.0.0.2:8443/"
COPY = "caches.keys().then(async(ks)=>{const c=await caches.open(ks.find(k=>k.startsWith('zgr-page')));return (await c.match('/')).text()})"


def ck(n, ok, info=""):
    print(("OK   " if ok else "ÉCHEC ") + n + ("" if ok else " " + str(info)[:300]))


def start():
    p = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    time.sleep(4)
    return p


def pick(pg, v):
    pg.select_option("#dspLang", v)
    pg.wait_for_timeout(2500)


srv = start()
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server", "--ignore-certificate-errors"])
    c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True)
    pg = c.new_page()
    errs, asked = [], []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.on("request", lambda r: asked.append(r.url) if "/lang/" in r.url else None)
    pg.goto(HOST)
    pg.wait_for_timeout(800)
    pg.fill("#pinIn", "1234")
    pg.click("#bPin")
    pg.wait_for_timeout(3000)
    first = pg.evaluate("fetch('/').then(r=>r.text())")
    ck("page française : pas de texte anglais envoyé", '"Compteur"' in first and '"Odometer"' not in first)
    ck("ouverture : aucun fichier de langue demandé en plus", not asked, asked)
    pg.click("#tabs button[data-k=admin]")
    pg.click("#acc-aff .accH")
    pg.wait_for_timeout(600)
    ck("langues proposées", pg.eval_on_selector_all("#dspLang option", "o=>o.map(x=>x.textContent).join()") == "Auto,Français,English")
    pick(pg, "en")
    ck("anglais : téléchargé depuis le relais", len(asked) == 1 and asked[0].endswith("/lang/page.en.json"), asked)
    ck(
        "anglais : appliqué sans quitter l'écran",
        "Settings" in pg.inner_text("#admin") and pg.is_visible("#dspLang"),
        pg.inner_text("#admin")[:80],
    )
    ck("langue retenue pour la prochaine ouverture", any(k["name"] == "zgLang" and k["value"] == "en" for k in c.cookies()))
    copy = pg.evaluate(COPY)
    ck("copie hors ligne : anglais seulement", '"Odometer"' in copy and '"Compteur"' not in copy)
    pg.goto(HOST)
    pg.wait_for_timeout(2500)
    ck("nouvelle ouverture : page servie en anglais, rien en plus", "Relay" in pg.inner_text("#tabs") and len(asked) == 1, asked)
    left = pg.evaluate("Object.values(localStorage).join('').includes('\"odometer\"')")
    ck("aucun fichier de langue gardé dans le stockage", not left)

    srv.send_signal(signal.SIGKILL)
    srv.wait()
    pg.goto(HOST)
    pg.wait_for_timeout(7000)
    ck("relais éteint : page ouverte en anglais", "Settings" in pg.inner_text("#tabs"), pg.inner_text("body")[:120])
    pg.click("#tabs button[data-k=admin]")
    pg.click("#acc-aff .accH")
    pg.wait_for_timeout(500)
    pg.select_option("#dspLang", "fr")
    pg.wait_for_timeout(1000)
    said = pg.inner_text("#banTxt")
    ck("relais éteint : refus expliqué", "language cannot be changed" in said, said)
    ck("relais éteint : choix et textes inchangés", pg.input_value("#dspLang") == "en" and "Settings" in pg.inner_text("#admin"))

    srv = start()
    pg.wait_for_timeout(9000)
    pick(pg, "auto")
    ck("relais revenu, « Auto » : langue du téléphone", "Réglages" in pg.inner_text("#admin") and pg.input_value("#dspLang") == "auto")
    ck("copie hors ligne revenue au français", '"Odometer"' not in pg.evaluate(COPY))
    ck("aucune erreur", not errs, errs)
    c.close()

    c = b.new_context(viewport={"width": 390, "height": 844}, locale="pt-PT", ignore_https_errors=True)
    pg = c.new_page()
    pg.goto(HOST)
    pg.wait_for_timeout(1500)
    ck("téléphone dans une langue non fournie : anglais", pg.evaluate("document.documentElement.lang") == "en")
    c.close()
    b.close()
srv.kill()

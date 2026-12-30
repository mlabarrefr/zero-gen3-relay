import env
import subprocess, time
from playwright.sync_api import sync_playwright
from traces import *

srv = start()
time.sleep(4)
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=["--no-proxy-server", "--ignore-certificate-errors"])
        for L in ("fr", "en"):
            if L == "en":
                srv = start()
                time.sleep(4)
            c = b.new_context(
                viewport={"width": 390, "height": 844},
                device_scale_factor=2,
                locale="fr-FR" if L == "fr" else "en-GB",
                ignore_https_errors=True,
            )
            pg = c.new_page()
            errs = []
            pg.on("pageerror", lambda e: errs.append(str(e)))
            P = lambda q, **o: pg.evaluate(
                "([q,o])=>fetch(q,{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams(o)}).then(r=>r.json())",
                [q, o],
            )
            pg.goto("https://127.0.0.2:8443/")
            pg.wait_for_timeout(800)
            pg.fill("#pinIn", "1234")
            pg.click("#bPin")
            pg.wait_for_timeout(3000)
            P("/api/x/trk", n="264", ms="5000")
            P("/api/x/trips", n="2", nav="0")
            pg.reload()
            pg.wait_for_timeout(5000)
            P("/api/x/trk", n="1500", ms="10000")
            P("/api/x/trips", n="3", nav="0")
            pg.wait_for_timeout(8000)
            k = pg.evaluate(KEYS)
            ck(L + " : 3 copies", len(k) == 3, k)
            print("     264 points :", k[1][1], "octets")
            # copie du plus ancien retirée : cas d'un trajet non gardé
            pg.evaluate(f"caches.open('zgr-traces').then(c=>c.delete('/trace/{k[2][0]}/{k[2][1]}'))")
            srv.kill()
            srv.wait()
            pg.wait_for_timeout(1000)
            pg.reload()
            pg.wait_for_timeout(19000)
            ck(L + " : hors ligne", pg.evaluate("document.body.classList.contains('offline')"))

            def op(i):
                pg.click("#tabs button[data-k=home]")
                pg.click("#cOdo")
                pg.wait_for_timeout(800)
                pg.locator("#jShB button[data-i]").nth(i).click()
                pg.wait_for_timeout(1200)

            op(0)
            ck(L + " : long trajet dessiné hors ligne", pg.locator(".trMap polyline").count() >= 1)
            t = pg.inner_text("#jShB")
            ck(L + " : tracé simplifié indiqué", ("tracé simplifié" if L == "fr" else "simplified track") in t, t)
            pg.screenshot(path=env.W + f"/long-{L}.png")
            pg.click("#bJClose")
            op(1)
            t = pg.inner_text("#jShB")
            ck(L + " : trajet normal dessiné, sans mention", pg.locator(".trMap polyline").count() >= 1 and "simplifi" not in t, t)
            pg.click("#bJClose")
            op(2)
            t = pg.inner_text(".trMap")
            ck(
                L + " : tracé non gardé : message",
                t
                == (
                    "Tracé non gardé sur ce téléphone : carte disponible quand le relais est à portée"
                    if L == "fr"
                    else "Track not kept on this phone: map available when the relay is in reach"
                ),
                t,
            )
            pg.screenshot(path=env.W + f"/non-{L}.png")
            pg.click("#bJClose")
            srv = start()
            time.sleep(4)
            pg.wait_for_timeout(6000)
            P("/api/x/trk", n="40", ms="5000")
            P("/api/x/trips", n="2", nav="0")
            pg.wait_for_timeout(4000)
            pg.wait_for_timeout(62000)
            k = pg.evaluate(KEYS)
            ck(L + " : relais revenu, copies à jour (nouvel essai après 1 min)", len(k) == 2, k)
            print("     dissociation", P("/api/unpair"))
            pg.reload()
            pg.wait_for_timeout(5000)
            ck(
                L + " : dissocié : code demandé, copies effacées",
                pg.is_visible("#gate") and pg.evaluate("caches.has('zgr-traces')") == False,
                (pg.is_visible("#gate"), pg.evaluate(KEYS)),
            )
            ck(L + " : aucune erreur JS", not errs, errs)
            srv.kill()
            srv.wait()
            c.close()
        # démo : dessin, aucune écriture
        pg = b.new_page(viewport={"width": 390, "height": 844}, locale="fr-FR")
        pg.goto(env.PAGE + "?lang=fr")
        pg.wait_for_timeout(1500)
        pg.click("#tabs button[data-k=home]")
        pg.click("#cOdo")
        pg.wait_for_timeout(800)
        pg.locator("#jShB button[data-i]").first.click()
        pg.wait_for_timeout(1200)
        ck("démo : carte", pg.locator(".trMap polyline").count() >= 2, pg.locator(".trMap polyline").count())
        pg.screenshot(path=env.W + "/demo.png")
        b.close()
finally:
    srv.kill()

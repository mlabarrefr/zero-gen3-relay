import env
import subprocess, time, json
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)[:240]))


D = env.hook()
srv = subprocess.Popen(
    ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo22.log", "w"), stderr=subprocess.STDOUT
)
time.sleep(4)
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=["--no-proxy-server"])
        errs = []
        for L, loc in (("fr", "fr-FR"), ("en", "en-GB")):
            F = L == "fr"
            for th, w, size in (("dark", 402, 100), ("light", 375, 150)):
                pg = b.new_page(viewport={"width": w, "height": 874}, device_scale_factor=2, locale=loc)
                pg.on("pageerror", lambda e: errs.append(str(e)))
                pg.goto(D + f"?size={size}&theme={th}&lang={L}")
                pg.wait_for_timeout(600)
                H = lambda x: pg.evaluate("(c)=>window.__h(c)", x)
                T = f"{L} {th} {w} "
                pg.click("#tabs button[data-k=relay]")
                pg.wait_for_timeout(700)
                ck(T + "installation 7/7 sans orange", pg.inner_text("#rel-setup .s") == "7/7" and pg.locator("#relayScr .pb").count() == 0)
                for st, txt, pill in (
                    ("none", "Aucune donnée importée (facultatif)" if F else "No data imported (optional)", False),
                    ("ok", "3 309" if False else ("fichier du" if F else "file dated"), False),
                    ("old", "plus de 6 mois" if F else "older than 6 months", True),
                ):
                    H(f"demo.radarsState='{st}';render(demo)")
                    ck(
                        T + "radars " + st,
                        txt in pg.evaluate("document.getElementById('radStat').textContent")
                        and pg.evaluate("!document.getElementById('radWarn').hidden") == pill
                        and (pg.evaluate("document.getElementById('radStat').style.color") != "") == pill,
                    )
                pg.click("#tabs button[data-k=admin]")
                pg.wait_for_timeout(300)
                pg.click("#acc-bk .accH")
                pg.wait_for_timeout(700)
                t = pg.inner_text("#bkSt")
                ck(T + "deux lignes datées", pg.locator("#bkSt > div").count() == 2 and ("Copie externe" if F else "External copy") in t, t)
                ck(T + "rien ne dépasse", pg.evaluate("document.documentElement.scrollWidth<=innerWidth"))
                pg.screenshot(path=env.W + f"/b122-{L}-{th}.png")
                pg.close()
        c = b.new_context(viewport={"width": 402, "height": 874}, locale="fr-FR", ignore_https_errors=True)
        pg = c.new_page()
        pg.on("pageerror", lambda e: errs.append(str(e)))
        pg.goto("https://127.0.0.2:8443/")
        pg.wait_for_timeout(800)
        pg.fill("#pinIn", "1234")
        pg.click("#bPin")
        pg.wait_for_timeout(2500)

        def ext(j):
            pg.evaluate(
                "j=>fetch('/api/x/ext',{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({j})})",
                json.dumps(j, separators=(",", ":")),
            )
            pg.wait_for_timeout(6500)
            pg.click("#tabs button[data-k=home]")
            h = pg.inner_text("#home")
            pg.click("#tabs button[data-k=admin]")
            pg.wait_for_timeout(200)
            pg.click("#acc-bk .accH")
            pg.wait_for_timeout(900)
            r = pg.inner_text("#bkSt")
            bad = pg.locator("#bkSt .cErr").count()
            return h, r, bad

        now = int(time.time() * 1000)
        h, r, bad = ext(dict(on=False, name="", at=0, bad=0, denied=False))
        ck("pas configurée : grise, sans pastille", "Aucune (à choisir sur le relais)" in r and not bad and "Copie externe" not in h, r)
        h, r, bad = ext(dict(on=True, name="Google Drive", at=now - 3600000, bad=0, denied=False))
        ck("en place : date", " à " in r.split("externe")[1] and not bad and "Copie externe" not in h, r)
        h, r, bad = ext(dict(on=True, name="Google Drive", at=now, bad=now - 86400000, denied=True))
        ck("refusée : pastille et rouge", "Accès refusé depuis le" in r and bad == 1 and "Copie externe en échec" in h, (r, h[:200]))
        pg.click("#tabs button[data-k=home]")
        pg.get_by_text("Copie externe en échec").first.click()
        pg.wait_for_timeout(500)
        ck("pastille : ouvre Sauvegarde", pg.is_visible("#bkSt"))
        srv.kill()
        srv.wait()
        pg.wait_for_timeout(20000)
        pg.click("#tabs button[data-k=home]")
        pg.click("#tabs button[data-k=admin]")
        pg.wait_for_timeout(200)
        pg.click("#acc-bk .accH")
        pg.wait_for_timeout(700)
        ck("hors ligne : copie datée", "copie du" in pg.inner_text("#bkSt"), pg.inner_text("#bkSt"))
        ck("aucune erreur JS", not errs, errs)
        b.close()
finally:
    srv.kill()

import env
import subprocess, time
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)[:240]))


srv = subprocess.Popen(
    ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo23.log", "w"), stderr=subprocess.STDOUT
)
time.sleep(5)
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=["--no-proxy-server"])
        errs = []
        for L, loc, w, size in (("fr", "fr-FR", 402, 100), ("en", "en-GB", 375, 130)):
            F = L == "fr"
            c = b.new_context(viewport={"width": w, "height": 874}, device_scale_factor=2, locale=loc, ignore_https_errors=True)
            pg = c.new_page()
            pg.on("pageerror", lambda e: errs.append(str(e)))
            pg.goto(f"https://127.0.0.2:8443/?lang={L}&size={size}")
            pg.wait_for_timeout(800)
            pg.fill("#pinIn", "1234")
            pg.click("#bPin")
            pg.wait_for_timeout(2500)

            def post(path, **k):
                pg.evaluate(
                    "([u,d])=>fetch(u,{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams(d)})",
                    [path, k],
                )

            post("/api/x/faults", phase="", codes="", at=str(int(time.time() * 1000)), conn="true")
            post("/api/x/fnew", c="")
            pg.wait_for_timeout(6500)
            ck(L + " aucun code : pas de pastille", ("Code défaut" if F else "Fault code") not in pg.inner_text("#pills"))
            post("/api/x/faults", phase="", codes="25,8", at=str(int(time.time() * 1000)), conn="true")
            post("/api/x/fnew", c="8")
            pg.wait_for_timeout(6500)
            t = pg.inner_text("#pills")
            ck(
                L + " un nouveau code : pastille avec son texte",
                ("Code défaut 8 : Échec de la mise à jour de la moto" if F else "Fault code 8: Bike update failed") in t,
                t,
            )
            ck(
                L + " rien ne dépasse",
                pg.evaluate(
                    "document.documentElement.scrollWidth<=innerWidth && [...document.querySelectorAll('#pills .pl')].every(e=>e.getBoundingClientRect().right<=innerWidth)"
                ),
            )
            pg.screenshot(path=env.W + f"/f123-{L}.png")
            pg.locator("#pills .pl", has_text="défaut" if F else "ault code").first.click()
            pg.wait_for_timeout(1200)
            ck(
                L + " appui : liste ouverte",
                pg.is_visible("#flOut") and "25" in pg.inner_text("#flOut") and "8" in pg.inner_text("#flOut"),
                pg.inner_text("#flOut"),
            )
            pg.click("#tabs button[data-k=home]")
            pg.wait_for_timeout(6500)
            ck(L + " consultée : pastille partie", ("Code défaut" if F else "Fault code") not in pg.inner_text("#pills"))
            post("/api/x/fnew", c="25,41")
            pg.wait_for_timeout(6500)
            ck(
                L + " deux codes : nombre",
                ("2 nouveaux codes défaut" if F else "2 new fault codes") in pg.inner_text("#pills"),
                pg.inner_text("#pills"),
            )
            post("/api/x/fnew", c="")
            c.close()
        ck("aucune erreur JS", not errs, errs)
        b.close()
finally:
    srv.kill()

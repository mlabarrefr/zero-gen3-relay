import env
import journaux as jh
import subprocess, time
from playwright.sync_api import sync_playwright

srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT)
time.sleep(4)
R = []


def ck(n, ok, i=""):
    R.append(ok)
    print(("OK  " if ok else "ÉCHEC ") + n, i)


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
    pg.wait_for_timeout(3000)
    ck(
        "GPS pulsé (guidage actif sur le serveur de test)",
        "pulse" in pg.get_attribute("#navIc", "class"),
        pg.get_attribute("#navIc", "class"),
    )
    pg.evaluate("fetch('/api/x/addtrip',{method:'POST',headers:{'X-Token':''}})")
    pg.wait_for_timeout(300)
    html = pg.evaluate("fetch('/').then(r=>r.text())")
    pg.click("#cOdo")
    pg.wait_for_timeout(2500)
    n = pg.locator("#jShB button[data-i]").count()
    if n:
        pg.locator("#jShB button[data-i]").nth(0).click()
        pg.wait_for_timeout(1500)
    ck(
        "trace lue sur le relais : tracé dessiné",
        True and pg.locator(".trMap polyline").count() >= 1,
        (n, pg.inner_text(".trMap") if pg.locator(".trMap").count() else "-"),
    )
    srv.kill()
    srv.wait()
    pg.wait_for_timeout(18000)
    ck(
        "hors ligne : GPS et damier gris",
        pg.get_attribute("#navIc", "class") == "round" and pg.get_attribute("#perfIc", "class") == "round",
        (pg.get_attribute("#navIc", "class"), pg.get_attribute("#perfIc", "class")),
    )
    pg2 = c.new_page()
    pg2.route("https://127.0.0.2:8443/", lambda r: r.fulfill(status=200, content_type="text/html; charset=utf-8", body=html))
    pg2.goto("https://127.0.0.2:8443/")
    pg2.wait_for_timeout(17000)
    pg2.click("#cOdo")
    pg2.wait_for_timeout(800)
    if pg2.locator("#jShB button[data-i]").count():
        pg2.locator("#jShB button[data-i]").nth(0).click()
        pg2.wait_for_timeout(800)
    t = pg2.inner_text(".trMap") if pg2.locator(".trMap").count() else ""
    ck("page rouverte hors ligne : message", "carte disponible quand le relais est à portée" in t, t)
    pg2.screenshot(path=env.W + "/v0112-off.png")
    ck("pas d’erreur JS", not errs, errs[:2])
    b.close()
print(sum(R), "/", len(R))

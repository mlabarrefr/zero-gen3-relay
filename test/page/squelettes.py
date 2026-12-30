import env
import journaux as jh
import subprocess, time, json
from playwright.sync_api import sync_playwright

R = []


def ck(n, ok, i=""):
    R.append(ok)
    print(("OK  " if ok else "ÉCHEC ") + n, i)


srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT)
time.sleep(4)
DUMP = "JSON.stringify(Object.keys(localStorage).sort().filter(k=>k!=='zgDemo').map(k=>[k,localStorage.getItem(k)]))"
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
    pg.evaluate("fetch('/api/x/addtrip',{method:'POST'})")
    pg.wait_for_timeout(300)
    for k in ["jrn", "relay", "gps", "admin", "home"]:
        pg.click(f"#tabs button[data-k={k}]")
        pg.wait_for_timeout(1500)
    html = pg.evaluate("fetch('/').then(r=>r.text())")
    srv.kill()
    srv.wait()
    pg.route("https://127.0.0.2:8443/", lambda r: r.fulfill(status=200, content_type="text/html; charset=utf-8", body=html))
    pg.reload()
    pg.wait_for_timeout(2000)
    before = pg.evaluate(DUMP)
    # démo : on visite tout et on agit
    pg.evaluate("localStorage.setItem('zgDemo','1')")
    pg.reload()
    pg.wait_for_timeout(2000)
    for k in ["jrn", "relay", "gps", "admin", "home"]:
        pg.click(f"#tabs button[data-k={k}]")
        pg.wait_for_timeout(700)
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(500)
    for v in ["trips", "charges", "perfs"]:
        jh.ent(pg, v, 0)
    jh.shut(pg)
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(300)
    for a in ["#acc-bk", "#acc-nrj", "#acc-dz", "#acc-gps", "#acc-moto"]:
        pg.click(a + " .accH")
        pg.wait_for_timeout(500)
    pg.evaluate("localStorage.removeItem('zgDemo')")
    pg.reload()
    pg.wait_for_timeout(1500)
    after = pg.evaluate(DUMP)
    ck("stockage identique après la démo", before == after, (len(before), len(after)))
    # hors ligne, sans copie du relais : message, pas de squelette infini
    pg.evaluate("localStorage.removeItem('lastRelay')")
    pg.reload()
    pg.wait_for_timeout(17000)
    pg.click("#tabs button[data-k=relay]")
    pg.wait_for_timeout(800)
    ck("hors ligne sans copie : message dans Liaison", "aucune copie sur ce téléphone" in pg.inner_text("#rLink"), pg.inner_text("#rLink"))
    ck("hors ligne : pas de squelette", pg.locator("#relayScr .sk").count() == 0)
    b.close()
# squelette en ligne : relais relancé, copie effacée
srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT)
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True)
    pg = c.new_page()
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(800)
    if pg.is_visible("#pinIn"):
        pg.fill("#pinIn", "1234")
        pg.click("#bPin")
    pg.wait_for_timeout(2500)
    pg.evaluate("localStorage.removeItem('lastRelay')")
    pg.route("**/api/relay*", lambda r: r.fulfill(status=503, body='{"error":"pas encore"}', content_type="application/json"))
    pg.add_init_script("window.WebSocket = undefined;")
    pg.reload()
    pg.wait_for_timeout(1500)
    if pg.is_visible("#tabs"):
        pg.click("#tabs button[data-k=relay]")
        pg.wait_for_timeout(500)
        n = pg.locator("#rPhone .sk").count()
        pg.screenshot(path=env.W + "/v0118-sk.png")
        ck("en ligne : squelette pendant le chargement", n == 7, n)
        pg.unroute("**/api/relay*")
        pg.wait_for_timeout(6500)
        ck(
            "puis les vraies valeurs",
            pg.locator("#relayScr .sk").count() == 0 and "Modèle" in pg.inner_text("#rPhone"),
            pg.inner_text("#rPhone")[:40],
        )
    else:
        print("onglets non visibles sans WebSocket : test du squelette en ligne non fait")
    b.close()
srv.kill()
print(sum(R), "/", len(R))

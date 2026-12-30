import env
import subprocess, time
from playwright.sync_api import sync_playwright

R = {"ok": 0, "ko": 0}


def t(n, c):
    R["ok" if c else "ko"] += 1
    print(("OK   " if c else "ÉCHEC ") + n)


def start(clean=True):
    if clean:
        subprocess.run(["rm", "-f", env.W + "/webtest-access.properties"])
    p = subprocess.Popen(
        ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wt.log", "w"), stderr=subprocess.DEVNULL, cwd=env.ROOT
    )
    time.sleep(4)
    return p


def setsoc(pg, soc, tgt):
    pg.evaluate(
        "([a,b])=>fetch('/api/x/soc',{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken')||'','Content-Type':'application/x-www-form-urlencoded'},body:'soc='+a+'&tgt='+b})",
        [soc, tgt],
    )


with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server", "--ignore-certificate-errors"])
    srv = start()
    c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True)
    pg = c.new_page()
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    reqs = []
    pg.on("request", lambda r: reqs.append(r.url))
    wss = []
    pg.on("websocket", lambda w: wss.append(w.url))
    for h in ["https://tile.openstreetmap.org/**", "https://api.open-meteo.com/**"]:
        pg.route(h, lambda r: r.abort())
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(1500)
    if pg.locator("#gate").is_visible():
        pg.fill("#pinIn", "1234")
        pg.click("#bPin")
        pg.wait_for_timeout(2500)
    pg.wait_for_timeout(3000)
    t("WebSocket ouvert : " + str(wss[-1:]), any(u.endswith("/api/ws") for u in wss))
    n0 = sum("/api/state" in u for u in reqs)
    pg.wait_for_timeout(8000)
    n1 = sum("/api/state" in u for u in reqs)
    t(f"plus de demandes /api/state toutes les 2 s ({n1 - n0} en 8 s)", n1 - n0 == 0)
    setsoc(pg, 72, 90)
    pg.wait_for_timeout(2000)
    t("état poussé : batterie 72 % en moins de 2 s", pg.inner_text("#soc") == "72")
    t("pas de ligne « dernières valeurs » (moto connue)", not pg.locator("#stale").is_visible())
    setsoc(pg, -1, -1)
    pg.wait_for_timeout(2000)
    t("moto inconnue du relais : 72 % gardé", pg.inner_text("#soc") == "72" and pg.inner_text("#tgt") == "90")
    t(
        "ligne « Dernières valeurs connues » : " + (pg.inner_text("#stale") if pg.locator("#stale").is_visible() else "(absente)"),
        pg.locator("#stale").is_visible() and pg.inner_text("#stale").startswith("Dernières valeurs connues\n"),
    )
    saved = pg.evaluate("JSON.parse(localStorage.getItem('lastState')).s.soc")
    t("dernier état gardé non écrasé (soc enregistré = " + str(saved) + ")", saved == 72)
    # rechargement : dernier état affiché tout de suite
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(150)
    t("rechargement : 72 % affiché tout de suite", pg.inner_text("#soc") == "72")
    pg.wait_for_timeout(3000)
    # coupure du relais
    srv.kill()
    t0 = time.time()
    pg.wait_for_timeout(7000)
    t(
        "coupure de 7 s : pas de « Hors ligne » ni de bandeau",
        not pg.locator("#pills [data-id=off]").is_visible()
        and pg.inner_text("#state") != "Hors ligne"
        and "Perdu" not in pg.inner_text("#linkTxt"),
    )
    t("coupure de 7 s : pas de « Moto : ? »", pg.inner_text("#state") != "Moto : ?")
    while time.time() - t0 < 19:
        pg.wait_for_timeout(500)
    t(
        "après 15 s : « Hors ligne » et bandeau ("
        + str(pg.locator("#pills [data-id=off]").is_visible())
        + ", "
        + pg.inner_text("#state")
        + ", "
        + pg.inner_text("#linkTxt")
        + ")",
        pg.locator("#pills [data-id=off]").is_visible() and pg.inner_text("#state") == "Hors ligne",
    )
    srv = start(clean=False)
    pg.wait_for_timeout(6000)
    t(
        "relais revenu : en ligne, bandeau retiré",
        not pg.locator("#pills [data-id=off]").is_visible() and pg.inner_text("#linkTxt") == "Connecté",
    )
    t("WebSocket rouvert", sum(u.endswith("/api/ws") for u in wss) >= 2)
    t("aucune erreur de page", not errs)
    print(errs[:3]) if errs else None
    c.close()
    srv.kill()
    b.close()
print(R)

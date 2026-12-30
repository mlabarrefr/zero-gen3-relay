import env
import subprocess, time, signal, json, re
from playwright.sync_api import sync_playwright


def start():
    return subprocess.Popen(
        ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT
    )


R = []


def ck(name, ok, info=""):
    R.append(ok)
    print(("OK  " if ok else "ÉCHEC ") + name, info)


srv = start()
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server", "--ignore-certificate-errors"])
    c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True)
    pg = c.new_page()
    errs = []
    ws = []
    bans = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.on("websocket", lambda w: ws.append(1))
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(800)
    pg.fill("#pinIn", "1234")
    pg.click("#bPin")
    pg.wait_for_timeout(3000)
    pg.expose_function("banlog", lambda t: bans.append(t))
    pg.evaluate(
        "new MutationObserver(()=>{const n=document.getElementById('ban');if(!n.hidden)banlog(n.textContent)}).observe(document.getElementById('ban'),{attributes:true,childList:true,subtree:true})"
    )
    ls = lambda k: pg.evaluate(f"localStorage.getItem('{k}')")
    ck(
        "copie du journal du relais à la connexion",
        bool(ls("zgr.lastLog") or ls("lastLog")) or any("lastLog" in k for k in pg.evaluate("Object.keys(localStorage)")),
        str(pg.evaluate("Object.keys(localStorage)")),
    )
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(500)
    pg.click("#acc-gps .accH")
    pg.wait_for_timeout(1500)
    pg.click("#tabs button[data-k=relay]")
    pg.wait_for_timeout(2000)
    keys = pg.evaluate("Object.keys(localStorage)")
    ck("copies Relais et Zones gardées", any("lastRelay" in k for k in keys) and any("lastZones" in k for k in keys), str(keys))
    bans.clear()
    srv.kill()
    srv.wait()
    T0 = time.time()
    pg.wait_for_timeout(10000)
    t10 = pg.inner_text("#rel-link")
    ck("écran Relais à 10 s : encore « Connecté » (règle des 15 s)", "Connecté" in t10, t10.replace("\n", " | ")[:80])
    ck("aucun bandeau pendant les 10 premières s", not bans, str(bans[:2]))
    pg.wait_for_timeout(int((T0 + 22 - time.time()) * 1000))
    t22 = pg.inner_text("#rel-link")
    ag = re.search(r"il y a (\d+) s", t22)
    ck("écran Relais à 22 s : « Perdu » et âge à jour", "Perdu" in t22 and ag and int(ag.group(1)) >= 17, t22.replace("\n", " | ")[:80])
    ck("pas de bandeau « Relais injoignable »", not any("injoignable" in x for x in bans), str(bans[:2]))
    ck("Accueil hors ligne", pg.evaluate("document.body.classList.contains('offline')"))
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(500)
    pg.click("#acc-gps .accH")
    pg.wait_for_timeout(800)
    pg.evaluate("document.getElementById('bLog').click()")
    pg.wait_for_timeout(800)
    lg = pg.inner_text("#log")
    ck("journal du relais hors ligne : copie datée", lg.startswith("Relais hors de portée : copie du") and len(lg.split("\n")) > 3, lg[:70])
    ck("bouton Actualiser actif hors ligne", pg.evaluate("getComputedStyle(document.getElementById('bLog')).pointerEvents") != "none")
    zl = pg.inner_text("#zoneList")
    ck("zones hors ligne : copie datée", "copie du" in zl, zl.replace("\n", " | ")[:80])
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(600)
    ck("journaux hors ligne : copie", not pg.is_hidden("#jrnCopy") and "copie du" in pg.inner_text("#jrnCopy"), pg.inner_text("#jrnCopy"))
    pg.click("#tabs button[data-k=home]")
    pg.wait_for_timeout(300)
    ck(
        "bandeau : dernier contact",
        "Dernier contact avec le relais le" in pg.inner_text("#offBan"),
        pg.inner_text("#offBan").replace("\n", " "),
    )
    n0 = len(ws)
    srv = start()
    time.sleep(4)
    pg.wait_for_timeout(12000)
    ck("WebSocket rouvert après la coupure", len(ws) - n0 >= 1, str(len(ws) - n0))
    ck("de nouveau en ligne", not pg.evaluate("document.body.classList.contains('offline')"))
    # point 7 : état sans moto (modes vides, batterie inconnue) → modes gardés
    k = [x for x in pg.evaluate("Object.keys(localStorage)") if x.endswith("lastState")][0]
    st = json.loads(ls(k))
    nm = len(st["s"].get("modes", []))
    c.add_init_script("delete window.WebSocket")

    def fake(route):
        r = route.fetch()
        j = r.json()
        j.update(modes=[], factoryModes=[], activeMode=-1, soc=-1, energyKwh=-1, odoKm=-1)
        route.fulfill(response=r, body=json.dumps(j))

    pg2 = c.new_page()
    pg2.on("pageerror", lambda e: errs.append(str(e)))
    pg2.route("**/api/state", fake)
    pg2.goto("https://127.0.0.2:8443/")
    pg2.wait_for_timeout(5000)
    st2 = json.loads(pg2.evaluate(f"localStorage.getItem('{k}')"))
    ck(
        "modes gardés malgré un état sans moto",
        nm > 0 and len(st2["s"]["modes"]) == nm and st2["s"]["activeMode"] >= 0,
        f"{nm} → {len(st2['s']['modes'])}",
    )
    stale = pg2.inner_text("#stale")
    ck("ligne datée sur deux lignes", stale.startswith("Dernières valeurs connues\n"), repr(stale))
    pg2.screenshot(path=env.W + "/v0106-accueil.png")
    ck("aucune erreur JS", not errs, str(errs[:3]))
    b.close()
srv.kill()
print(sum(R), "/", len(R))

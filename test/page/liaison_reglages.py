import env
import subprocess, time
from playwright.sync_api import sync_playwright

srv = subprocess.Popen(
    ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, cwd=env.ROOT
)
time.sleep(4)
R = {"ok": 0, "ko": 0}


def t(n, c):
    R["ok" if c else "ko"] += 1
    print(("OK   " if c else "ÉCHEC ") + n)


with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server", "--ignore-certificate-errors"])
    for nows in (False, True):
        c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True)
        if nows:
            c.add_init_script("delete window.WebSocket")
        pg = c.new_page()
        errs = []
        pg.on("pageerror", lambda e: errs.append(str(e)))
        http = []
        pg.on("request", lambda r: http.append(r.url) if "/api/" in r.url and "/api/ws" not in r.url else None)
        pg.route("https://tile.openstreetmap.org/**", lambda r: r.abort())
        pg.goto("https://127.0.0.2:8443/")
        pg.wait_for_timeout(800)
        if pg.locator("#pinIn").is_visible():
            pg.fill("#pinIn", "1234")
            pg.click("#bPin")
        pg.wait_for_timeout(4000)
        tag = "[sans WebSocket] " if nows else ""
        http.clear()
        pg.wait_for_timeout(6000)
        n_idle = len(http)
        t(tag + f"6 s au repos : {n_idle} requête(s) HTTP", n_idle == 0 if not nows else n_idle >= 2)
        pg.click("#link")
        pg.wait_for_timeout(2500)
        t(tag + "écran Relais rempli : " + pg.inner_text("#rApp")[:40].replace("\n", " "), "v0.6.2" in pg.inner_text("#rApp"))
        pg.wait_for_timeout(5500)
        t(tag + "écran Relais toujours affiché après 8 s", "v0.6.2" in pg.inner_text("#rApp"))
        pg.click("#tabs button[data-k=home]")
        pg.wait_for_timeout(300)
        pg.click("#tabs button[data-k=admin]")
        pg.wait_for_timeout(300)
        pg.click("#acc-gps .accH")
        pg.wait_for_timeout(1200)
        pg.click("#bZoneAdd")
        pg.click("#bSrcGo")
        pg.wait_for_timeout(500)
        pg.fill("#gfUrl", "https://download.geofabrik.de/europe/region-exemple-latest.osm.pbf")
        pg.click("#bGfDl")
        pg.wait_for_timeout(1500)
        t(
            tag + "carte Zones : avancement affiché : " + pg.inner_text("#gfJobTxt"),
            pg.is_visible("#gfJob") and len(pg.inner_text("#gfJobTxt")) > 0,
        )
        pg.screenshot(path=env.W + "/v0102-admin-bandeau.png")
        if pg.is_visible("#banX"):
            pg.click("#banX")
        pg.click("#tabs button[data-k=home]")
        seen = set()
        ban = ""
        t0 = time.time()
        while time.time() - t0 < 15:
            el = pg.locator("#pills [data-id=gf]")
            if el.count():
                seen.add(el.inner_text().strip())
            if not pg.locator("#ban").is_hidden() and pg.inner_text("#banTxt"):
                ban = pg.inner_text("#banTxt")
            if seen and not el.count() and ban:
                break
            pg.wait_for_timeout(200)
        t(
            tag + "pastille d'accueil : " + " → ".join(sorted(seen)),
            any("téléchargement" in x for x in seen) and any("lecture 2/2" in x for x in seen) and not any("%" in x for x in seen),
        )
        t(tag + "bandeau à la fin : " + ban, len(ban) > 0)
        pg.locator("#pills").count()
        if not nows:
            t(tag + f"aucune requête HTTP pendant tout le parcours ({len(http)})", len(http) == 0)
        t(tag + "aucune erreur JS " + str(errs[:2]), not errs)
        c.close()
    b.close()
srv.kill()
print(R)

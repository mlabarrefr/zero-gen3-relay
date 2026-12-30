import env
import subprocess, time, json, re, math
from playwright.sync_api import sync_playwright

R = []


def ck(n, ok, i=""):
    R.append(bool(ok))
    print(("OK  " if ok else "ÉCHEC ") + n, i)


def enc(pts):
    out = ""
    pa = [0, 0]
    for q in pts:
        for k in (0, 1):
            v = round(q[k] * 1e6)
            d = v - pa[k]
            pa[k] = v
            d = ~(d << 1) if d < 0 else d << 1
            while d >= 0x20:
                out += chr((0x20 | (d & 0x1F)) + 63)
                d >>= 5
            out += chr(d + 63)
    return out


W = {"wet": lambda k, i: False, "ko": False, "km": 8.0, "min": 22}
CALLS = []
Q = 900


def meteo(route):
    CALLS.append(route.request.url)
    if W["ko"]:
        return route.fulfill(status=503, body="x")
    n = int(re.search(r"forecast_minutely_15=(\d+)", route.request.url).group(1))
    t0 = int(time.time() // Q * Q)
    body = [
        {"minutely_15": {"time": [t0 + i * Q for i in range(n)], "precipitation": [0.4 if W["wet"](k, i) else 0 for i in range(n)]}}
        for k in range(5)
    ]
    route.fulfill(status=200, content_type="application/json", headers={"access-control-allow-origin": "*"}, body=json.dumps(body))


def valhalla(route):
    pts = [(44.8378 + i * -0.004, -0.5792 - i * 0.006) for i in range(9)]
    route.fulfill(
        status=200,
        content_type="application/json",
        headers={"access-control-allow-origin": "*"},
        body=json.dumps({"trip": {"legs": [{"shape": enc(pts)}], "summary": {"length": W["km"], "time": W["min"] * 60}}}),
    )


def clk(t):
    d = time.localtime(t)
    return f"{d.tm_hour} h {d.tm_min:02d}"


def near(txt, t):
    return any(clk(t + x) in txt for x in (-60, 0, 60))


srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo.log", "a"), stderr=subprocess.STDOUT)
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    c = b.new_context(
        viewport={"width": 390, "height": 844},
        device_scale_factor=2,
        locale="fr-FR",
        ignore_https_errors=True,
        geolocation={"latitude": 44.8378, "longitude": -0.5792},
        permissions=["geolocation"],
    )
    c.route("**/api.open-meteo.com/**", meteo)
    c.route("**/valhalla*/**", valhalla)
    c.route("**/*tile*/**", lambda r: r.abort())
    pg = c.new_page()
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(800)
    pg.fill("#pinIn", "1234")
    pg.click("#bPin")
    pg.wait_for_timeout(2500)

    def go():
        CALLS.clear()
        if pg.is_visible("#bCancel"):
            pg.click("#bCancel")
        pg.click("#tabs button[data-k=gps]")
        pg.fill("#addr", "gare")
        pg.click(".srchBtn")
        pg.wait_for_timeout(1200)
        pg.locator("#cands button").first.click()
        pg.wait_for_timeout(1500)

    tx = lambda i: pg.inner_text(i)
    # sec
    go()
    now = time.time()
    ck(
        "sec : ligne verte",
        tx("#wxTxt") == "Pas de pluie prévue avant l’arrivée"
        and "g" in pg.get_attribute("#wxLine", "class").split()
        and pg.is_hidden("#bDry"),
        tx("#wxTxt"),
    )
    ck("bandeau général sans météo", pg.is_hidden("#ban") or "luie" not in tx("#banTxt"))
    ck("départ Maintenant, roue cachée", tx("#depTxt") == "Maintenant" and pg.is_hidden("#depBox") and tx("#bDep") == "Décaler le départ")
    ck("arrivée = maintenant + 22 min", near(tx("#arrTxt"), now + 22 * 60), tx("#arrTxt"))
    ck("8 h de prévisions, 1 appel", len(CALLS) == 1 and "forecast_minutely_15=32" in CALLS[0])
    ck("batterie absente par défaut", pg.is_hidden("#arrBox") and pg.is_hidden("#arrLow"))
    ck("itinéraire : sans circulation", "sans circulation" in tx("#routeInfo"), tx("#routeInfo"))
    # pluie maintenant pendant 6 quarts d'heure partout
    W["wet"] = lambda k, i: i < 6
    go()
    t0 = time.time() // Q * Q
    ck("pluie : fin prévue", tx("#wxTxt") == f"Pluie en ce moment · fin prévue vers {clk(t0 + 6 * Q)}", tx("#wxTxt"))
    pg.screenshot(path=env.W + "/v01111-pluie.png", full_page=True)
    j = math.ceil((t0 + 6 * Q - time.time()) / Q)
    lab = tx("#bDry")
    ck("bouton au sec", near(lab, time.time() + j * Q) and lab.endswith("au sec"), lab)
    pg.click("#bDry")
    pg.wait_for_timeout(500)
    ck(
        "appui : roue ouverte sur le cran, vert",
        pg.is_visible("#depBox")
        and "g" in pg.get_attribute("#wxLine", "class").split()
        and pg.is_hidden("#bDry")
        and pg.locator("#depWheel .on").count() == 1
        and pg.evaluate("Math.round(document.getElementById('depWheel').scrollTop/44)") == j,
        tx("#depTxt"),
    )
    ck("même heure que le bouton", tx("#depTxt").split(" (")[0] in lab)
    ck("arrivée décalée", near(tx("#arrTxt"), time.time() + j * Q + 22 * 60), tx("#arrTxt"))
    pg.wait_for_timeout(300)
    pg.screenshot(path=env.W + "/v01111-sec.png", full_page=True)
    pg.evaluate("document.getElementById('depWheel').scrollTop=44*2")
    pg.wait_for_timeout(500)
    ck(
        "cran 2 : pluie au départ, bouton",
        tx("#wxTxt").startswith("Pluie au départ · fin prévue vers") and pg.is_visible("#bDry"),
        tx("#wxTxt"),
    )
    pg.evaluate("document.getElementById('depWheel').scrollTop=99999")
    pg.wait_for_timeout(500)
    ck("dernier cran : + 3 h", "(+ 3 h 00)" in tx("#depTxt") and pg.locator("#depWheel > div").count() == 13, tx("#depTxt"))
    ck("aucun nouvel appel météo", len(CALLS) == 1)
    pg.click("#bDep")
    pg.wait_for_timeout(300)
    ck("Partir maintenant : retour", tx("#depTxt") == "Maintenant" and pg.is_hidden("#depBox"))
    pg.click("#bDry")
    pg.wait_for_timeout(300)
    pg.click("#bCancel")
    go()
    ck("nouvelle destination : Maintenant", tx("#depTxt") == "Maintenant" and pg.is_hidden("#depBox"))
    # péages : heure gardée
    pg.click("#bDry")
    pg.wait_for_timeout(300)
    d0 = tx("#depTxt").split(" (")[0]
    pg.click("#avT")
    pg.wait_for_timeout(3000)
    ck(
        "péages modifiés : heure gardée, météo redemandée",
        tx("#depTxt").split(" (")[0] == d0 and len(CALLS) == 2,
        (d0, tx("#depTxt"), len(CALLS)),
    )
    # plus de 3 h
    W["wet"] = lambda k, i: i < 20
    go()
    ck("pluie > 3 h", tx("#wxTxt") == "Pluie pendant encore au moins 3 h" and pg.is_hidden("#bDry"), tx("#wxTxt"))
    pg.click("#bDep")
    pg.wait_for_timeout(200)
    pg.evaluate("document.getElementById('depWheel').scrollTop=44*4")
    pg.wait_for_timeout(400)
    ck("décalé, pluie > 3 h", "pas de fin prévue avant" in tx("#wxTxt") and pg.is_hidden("#bDry"), tx("#wxTxt"))
    # sec au départ d'ici 3 h, mouillé plus loin
    W["wet"] = lambda k, i: (k == 0 and i < 4) or k >= 2
    go()
    ck("fin au départ mais pas sur le trajet : sans bouton", "fin prévue vers" in tx("#wxTxt") and pg.is_hidden("#bDry"), tx("#wxTxt"))
    # plus loin
    W["wet"] = lambda k, i: k == 4 and i < 5
    go()
    ck(
        "pluie à l’arrivée + bouton",
        tx("#wxTxt").startswith("Pluie prévue vers") and tx("#wxTxt").endswith("à l’arrivée") and pg.is_visible("#bDry"),
        tx("#wxTxt") + " | " + tx("#bDry"),
    )
    # long trajet au-delà des prévisions
    W["wet"] = lambda k, i: False
    W["min"] = 600
    go()
    ck("au-delà des prévisions", tx("#wxTxt") == "Pas de pluie prévue dans les 8 h", tx("#wxTxt"))
    W["min"] = 22
    # indisponible
    W["ko"] = True
    go()
    ck(
        "météo indisponible, départ utilisable",
        tx("#wxTxt") == "Météo indisponible"
        and "n" in pg.get_attribute("#wxLine", "class").split()
        and pg.is_visible("#bDep")
        and pg.is_visible("#arrTxt"),
    )
    W["ko"] = False
    # réglages
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(400)
    pg.click("#acc-gps .accH")
    pg.wait_for_timeout(500)
    ck("option batterie décochée par défaut", not pg.is_checked("#arrBatt"))
    pg.click("button[data-tip=tipArr]")
    ck("i batterie sur place", pg.is_visible("#tipArr") and "consommation moyenne" in tx("#tipArr") and not pg.is_checked("#arrBatt"))
    pg.click("button[data-tip=tipRain]")
    ck("i pluie corrigé", "Sous la carte" in tx("#tipRain") and "8 h" in tx("#tipRain"))
    pg.locator("#arrBatt").scroll_into_view_if_needed()
    pg.screenshot(path=env.W + "/v01111-reglages.png")
    pg.click("#arrBatt")
    pg.wait_for_timeout(1500)
    go()
    ck("aucun trajet : pas encore estimable", tx("#arrPct") == "Pas encore estimable" and pg.is_hidden("#arrLow"))
    pg.evaluate(
        "fetch('/api/x/soc',{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:'soc=72&tgt=90&range=94'})"
    )
    pg.wait_for_timeout(2500)
    st = pg.evaluate("fetch('/api/state',{headers:{'X-Token':localStorage.getItem('relayToken')}}).then(r=>r.json())")
    soc, rg = st["soc"], st["rangeKm"]
    print("   état", soc, rg, st.get("arrBatt"))
    go()
    want = "Pas encore estimable" if rg < 0 else f"≈ {round(soc * (1 - 8 / rg))} %"
    ck("batterie à l’arrivée", pg.is_visible("#arrBox") and tx("#arrPct") == want and pg.is_hidden("#arrLow"), (tx("#arrPct"), want))
    W["km"] = 900
    go()
    ck(
        "trajet trop long",
        (tx("#arrPct") == "Insuffisante" and pg.is_visible("#arrLow") and pg.is_enabled("#bGo"))
        if rg >= 0
        else tx("#arrPct") == "Pas encore estimable",
        tx("#arrPct"),
    )
    pg.screenshot(path=env.W + "/v01111-recharge.png", full_page=True)
    W["km"] = 8
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(300)
    if not pg.is_visible("#routeRain"):
        pg.click("#acc-gps .accH")
        pg.wait_for_timeout(300)
    pg.click("#routeRain")
    pg.wait_for_timeout(1200)
    go()
    ck("pluie décochée : pas de ligne, pas d’appel, départ présent", pg.is_hidden("#wxLine") and not CALLS and pg.is_visible("#bDep"))
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(300)
    pg.click("button[data-tip=tipJrn]")
    ck("i dans Journaux", pg.is_visible("#tipJrn") and "Portée estimée" in tx("#tipJrn"))
    ck("aucune erreur", not errs, errs[:2])
    b.close()
srv.kill()
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    for loc, th in (("fr-FR", "dark"), ("en-GB", "light")):
        c = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, locale=loc, color_scheme=th)
        pg = c.new_page()
        errs = []
        pg.on("pageerror", lambda e: errs.append(str(e)))
        pg.goto(env.PAGE + "?lang=" + loc[:2] + "&theme=" + th)
        pg.wait_for_timeout(1000)
        pg.click("#tabs button[data-k=gps]")
        pg.wait_for_timeout(500)
        pg.fill("#addr", "gare")
        pg.click(".srchBtn")
        pg.wait_for_timeout(1500)
        pg.locator("#cands button").first.click()
        pg.wait_for_timeout(1500)
        ck(
            "démo " + loc + " : météo, départ, batterie",
            pg.is_visible("#wxLine") and pg.is_visible("#bDry") and pg.is_visible("#arrPct") and not errs,
            pg.inner_text("#wxTxt") + " | " + pg.inner_text("#bDry") + " | " + pg.inner_text("#arrPct"),
        )
        pg.click("#bDep")
        pg.wait_for_timeout(300)
        pg.screenshot(path=env.W + f"/v01111-demo-{loc[:2]}.png", full_page=True)
    b.close()
print(sum(R), "/", len(R))

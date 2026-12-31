"""Chargements (0.13.1) : chaque appel est ralenti ; barres grises tout de suite, jamais d'ancienne valeur ni de zone vide."""

import json
import subprocess
import time

from playwright.sync_api import sync_playwright

import env

# réseau ralenti : window.__slow = { morceau d'adresse : ms } ; -1 = aucune réponse (seul l'abandon l'arrête)
SLOW = """window.WebSocket=class{constructor(){this.readyState=3;setTimeout(()=>{if(this.onclose)this.onclose({code:1006})},20)}close(){}send(){}};window.__slow={};window.__gps=0;window.__late=0;
window._f=window.fetch.bind(window);window.fetch=async(u,o)=>{const k=Object.keys(window.__slow).find(x=>String(u).includes(x));
if(k){const ms=window.__slow[k];await new Promise((ok,ko)=>{if(ms>=0)setTimeout(ok,ms);
if(o&&o.signal)o.signal.addEventListener('abort',()=>ko(new DOMException('','AbortError')))})}return _f(u,o)};
navigator.geolocation.getCurrentPosition=(ok)=>{window.__gps++;setTimeout(()=>ok({coords:{latitude:44.8378,longitude:-0.5792}}),window.__late)};"""
SHAPE = []


def ck(n, ok, info=""):
    print(("OK   " if ok else "ÉCHEC ") + n + ("" if ok else " " + str(info)[:260]))


def encode(pts):
    """Tracé au format de Valhalla (polyline, 6 décimales)."""
    out, last = "", (0, 0)
    for p in pts:
        q = tuple(round(v * 1e6) for v in p)
        for a, b in zip(q, last):
            v = (a - b) * 2 if a >= b else -(a - b) * 2 - 1
            while v >= 32:
                out += chr((32 | v & 31) + 63)
                v >>= 5
            out += chr(v + 63)
        last = q
    return out


def valhalla(r):
    r.fulfill(json={"trip": {"legs": [{"shape": encode(SHAPE)}], "summary": {"length": 18.4, "time": 1320}}})


def meteo(r):
    t0 = int(time.time()) // 900 * 900
    one = {"minutely_15": {"time": [t0 + i * 900 for i in range(32)], "precipitation": [0] * 32}}
    r.fulfill(json=[one] * 5)


srv = subprocess.Popen(["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    c = b.new_context(viewport={"width": 390, "height": 844}, locale="fr-FR", ignore_https_errors=True, service_workers="block")
    c.add_init_script(SLOW)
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
    pg.wait_for_timeout(3000)

    def slow(**k):
        pg.evaluate("s=>{window.__slow=s}", {a.replace("__", "/").replace("_", "-"): v for a, v in k.items()})

    sk = lambda sel: pg.locator(f"{sel} .sk").count()
    tx = lambda sel: pg.inner_text(sel).strip()
    has = lambda sel: pg.locator(f"#miniMap {sel}").count()
    sent = lambda key: pg.evaluate("k=>window[k]", key)

    # destinations récentes, sans copie
    slow(**{"__api__history": 1200})
    pg.evaluate("localStorage.removeItem('lastHist')")
    pg.click("#tabs button[data-k=gps]")
    pg.wait_for_timeout(300)
    ck("destinations récentes : barres", sk("#histList") == 2, sk("#histList"))
    pg.wait_for_timeout(1500)
    ck("destinations récentes : liste vide masquée", pg.is_hidden("#hist"))

    # recherche d'adresse
    slow(**{"__api__geocode": 1200})
    pg.fill("#addr", "gare")
    pg.click(".srchBtn")
    pg.wait_for_timeout(300)
    ck("recherche : lignes grises", sk("#cands") == 3, sk("#cands"))
    ck("recherche : position déjà demandée", sent("__gps") == 1, sent("__gps"))
    pg.wait_for_timeout(1500)
    n = pg.locator("#cands button").count()
    ck("recherche : résultats à la place", n > 0 and sk("#cands") == 0, n)

    # premier calcul
    lat, lon = 44.84, -0.57
    SHAPE[:] = [(44.8378, -0.5792), ((44.8378 + lat) / 2 + 0.001, (lon - 0.5792) / 2), (lat, lon)]
    slow(valhalla=1500, open_meteo=1200)
    pg.locator("#cands button").first.click()
    pg.wait_for_timeout(500)
    ck("calcul : pluie, arrivée et distance en gris", sk("#wxTxt") == 1 and sk("#arrTxt") == 1 and sk("#routeInfo") == 1)
    ck("calcul : départ, destination et arc", has(".mapO > div") >= 3 and has(".arc") == 1 and has("circle") == 1)
    ck("calcul : position pas redemandée", sent("__gps") == 1, sent("__gps"))
    view = pg.evaluate("document.querySelector('#miniMap .mapT')&&1")
    pg.evaluate("document.querySelector('#miniMap .mapT').dataset.first='1'")
    pg.wait_for_timeout(1400)
    ck("résultat : arrivée et distance", sk("#arrTxt") == 0 and "18 km" in tx("#routeInfo"), tx("#routeInfo"))
    ck("résultat : pluie encore en gris", sk("#wxTxt") == 1)
    ck(
        "résultat : tracé, plus d'arc, même cadrage",
        has("polyline") == 1 and has(".arc") == 0 and has(".mapT[data-first]") == 1 and view == 1,
    )
    pg.wait_for_timeout(1400)
    ck("pluie arrivée", sk("#wxTxt") == 0 and "pluie" in tx("#wxTxt").lower(), tx("#wxTxt"))
    ck("aucune barre restante", pg.locator("#navScr .sk").count() == 0)

    # recalcul : rien d'ancien
    arr = tx("#arrTxt")
    pg.click("#avT")
    pg.wait_for_timeout(300)
    ck("recalcul : barres dès l'appui", sk("#wxTxt") == 1 and sk("#arrTxt") == 1 and sk("#routeInfo") == 1 and arr not in tx("#arrTxt"))
    ck("recalcul : ancien tracé estompé, bille", has("polyline.old") == 1 and has("circle") == 1)
    pg.wait_for_timeout(4200)
    ck("recalcul : valeurs", pg.locator("#navScr .sk").count() == 0 and has("polyline.old") == 0 and has("polyline") == 1)
    ck("recalcul : position pas redemandée", sent("__gps") == 1, sent("__gps"))

    # détour hors du cadre : la carte s'ajuste une fois
    SHAPE.insert(1, (lat + 0.3, lon + 0.3))
    pg.evaluate("document.querySelector('#miniMap .mapT').dataset.first='2'")
    slow()
    pg.click("#avT")
    pg.wait_for_timeout(2600)
    ck("détour hors du cadre : recadré", has(".mapT[data-first='2']") == 0 and has(".mapT") == 1, has(".mapT"))

    # serveur muet : abandon à 10 s
    slow(valhalla=-1)
    pg.click("#avT")
    pg.wait_for_timeout(9000)
    ck("serveur muet : toujours en attente à 8 s", sk("#routeInfo") == 1)
    pg.wait_for_timeout(3000)
    ck("serveur muet : indisponible après 10 s", "indisponible" in tx("#routeInfo") and pg.is_hidden("#arrRow"), tx("#routeInfo"))
    ck("serveur muet : destination seule", has("polyline") == 0 and has(".arc") == 0 and has("circle") == 0)

    # position lente : fond gris, puis destination seule, puis arc
    slow(valhalla=1500)
    pg.evaluate("()=>{window.__late=2500}")
    pg.click("#bCancel")
    pg.evaluate("document.querySelector('#avT')&&0")
    pg.reload()
    pg.wait_for_timeout(2500)
    pg.evaluate("()=>{window.__late=2500;window.__slow={valhalla:1500}}")
    pg.click("#tabs button[data-k=gps]")
    pg.fill("#addr", "gare")
    pg.click(".srchBtn")
    pg.locator("#cands button").first.click()
    pg.wait_for_timeout(300)
    ck("position lente : fond de rues grises", has(".mapT") == 0 and pg.locator("#miniMap.mapSk").count() == 1)
    pg.wait_for_timeout(1300)
    ck("position lente : destination seule", has(".mapT") >= 1 and has(".arc") == 0)
    pg.wait_for_timeout(1500)
    ck("position reçue : arc", has(".arc") == 1)
    pg.wait_for_timeout(1500)
    ck("puis tracé", has("polyline") == 1 and pg.locator("#miniMap.mapSk").count() == 0)

    # Réglages : zones proches, codes défaut, code de secours, journal
    slow(**{"__api__faults": 1200, "__api__recovery": 1200, "__api__log": 1200, "__api__zones__near": 1200})
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(200)
    ck("codes défaut : barres", sk("#flOut") == 2, sk("#flOut"))
    ck("code de secours : barres", sk("#rcState") == 1 and sk("#rcTxt") == 1)
    pg.wait_for_timeout(1800)
    ck("codes défaut et code de secours : reçus", sk("#flOut") == 0 and sk("#rcState") == 0 and tx("#flOut") and tx("#rcTxt"))
    pg.evaluate("document.querySelector('#bLog').click()")
    pg.wait_for_timeout(300)
    ck("journal : barres", sk("#log") == 5, sk("#log"))
    pg.wait_for_timeout(1500)
    ck("journal : lignes", sk("#log") == 0 and "Relais" in pg.locator("#log").text_content())
    pg.evaluate("window.__late=0")
    for x in ("#bZoneAdd", "#srcOp", "#bSrcGo"):
        pg.evaluate("s=>document.querySelector(s).click()", x)
    pg.wait_for_timeout(400)
    ck("zones proches : barres", sk("#zonePick") == 4, sk("#zonePick"))
    pg.wait_for_timeout(2000)
    ck("zones proches : liste", sk("#zonePick") == 0 and pg.locator("#zonePick input").count() > 0)

    # essai des lettres
    opts = pg.eval_on_selector_all("#tTxt option", "o=>o.map(x=>[x.text,x.value])")
    ck("essai des lettres : 8 textes, le premier par défaut", len(opts) == 8 and opts[0] == ["Rue du Centre", ""], opts)
    got = []
    pg.on("request", lambda r: got.append(r.post_data) if "/api/nav/test" in r.url else None)
    pg.evaluate("()=>{document.querySelector('#tTxt').value='A œ B';const b=document.querySelector('#bTest');b.disabled=false;b.click()}")
    pg.wait_for_timeout(600)
    ck("essai des lettres : texte envoyé au relais", got and "letters=A+%C5%93+B" in got[0], json.dumps(got))

    # carte d'un trajet
    pg.evaluate(
        "window._f('/api/x/trips',{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken')},body:new URLSearchParams({n:'2',nav:'0'})})"
    )
    pg.wait_for_timeout(2500)
    slow(**{"__api__journal__trace": 1500})
    pg.click("#tabs button[data-k=home]")
    pg.click("#cOdo")
    pg.wait_for_timeout(1500)
    pg.locator("#jShB button[data-i]").nth(0).click()
    pg.wait_for_timeout(300)
    ck("carte d'un trajet : rues grises", pg.locator("#jShB .trMap.mapSk").count() == 1 and pg.locator(".trMap polyline").count() == 0)
    pg.wait_for_timeout(2500)
    ck("carte d'un trajet : tracé", pg.locator(".trMap.mapSk").count() == 0 and pg.locator(".trMap polyline").count() >= 1)

    # animations réduites
    pg.emulate_media(reduced_motion="reduce")
    ck(
        "animations réduites : barres fixes",
        pg.evaluate(
            "()=>{const e=document.createElement('span');e.className='sk';document.body.append(e);const d=getComputedStyle(e,'::after').display;e.remove();return d}"
        )
        == "none",
    )
    ck("aucune erreur", not errs, errs)
    b.close()
srv.kill()

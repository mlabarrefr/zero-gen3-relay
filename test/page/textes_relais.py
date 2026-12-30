import env
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)))


D = env.hook()
with sync_playwright() as p:
    b = p.chromium.launch()
    for l in ("fr", "en"):
        F = l == "fr"
        c = b.new_context(viewport={"width": 402, "height": 812}, device_scale_factor=2, timezone_id="Europe/Paris")
        pg = c.new_page()
        errs = []
        pg.on("pageerror", lambda e: errs.append(str(e)))
        pg.goto(f"{D}?lang={l}&theme=dark")
        pg.wait_for_timeout(600)
        T = "[...['gpsTxt','gpsSub'].map(i=>document.getElementById(i).textContent),document.getElementById('gpsLink').style.display,document.getElementById('gpsLink').href]"
        pg.evaluate("document.getElementById('bGps').click()")
        pg.wait_for_timeout(200)
        print(l, "démo", pg.evaluate(T))
        run = lambda js: pg.evaluate(
            "(c)=>__h(c)", "(()=>{const t=new Date(2026,11,20,18,0).getTime(),m=60000;" + js + ";showGps();return " + T + "})()"
        )
        P = "{lat:44.1,lon:-0.1,at:t,src:'gps',acc:12,parkedAt:%s}"
        r = run("offline=false;localStorage.removeItem('lastDest');S.park=" + P % "t+5*m")
        print(r)
        ck(
            l + " garée + source",
            r[0].startswith("Garée le" if F else "Parked on") and "GPS" in r[1] and "12 m" in r[1] and "44.1" in r[3],
            r,
        )
        pg.evaluate("document.getElementById('gpsTxt').scrollIntoView({block:'center'})")
        pg.screenshot(path=env.W + f"/v14-{l}.png")
        r = run("S.park=" + P % "0")
        ck(l + " en roulant : heure du GPS, pas « garée »", r[0].startswith("Dernière position" if F else "Last GPS") and r[1] == "", r)
        r = run("S.park={...S.park,src:'bike',acc:-1}")
        ck(l + " position de la moto", ("moto" if F else "bike") in r[0] and "±" not in r[0], r)
        r = run("S.park={...S.park,src:'guide',acc:-1}")
        ck(l + " arrivée du guidage", ("arrivée du guidage" if F else "guidance arrival") in r[0].lower(), r)
        d = "localStorage.setItem('lastDest',JSON.stringify({at:Date.now(),v:{lat:45,lon:0.5,label:'Place Exemple'}}));"
        r = run(d + "offline=true;S.park=" + P % "t+5*m")
        print(r)
        ck(
            l + " hors de portée, destination plus récente",
            r[0].startswith("Destination ") and "45.0" in r[3] and r[1] == "Place Exemple",
            r,
        )
        r = run("offline=true;S.park={lat:44.1,lon:-0.1,at:Date.now(),src:'gps',acc:9,parkedAt:Date.now()+9}")
        ck(l + " hors de portée, garée depuis : position GPS", "44.1" in r[3], r)
        r = run("offline=true;S.park={lat:45.001,lon:0.5,at:Date.now()+5,src:'gps',acc:9,parkedAt:0}")
        ck(l + " hors de portée, GPS à <1 km de la destination", "45.001" in r[3], r)
        r = run("offline=true;S.park={lat:44.5,lon:0.1,at:Date.now()+5,src:'gps',acc:9,parkedAt:0}")
        ck(l + " hors de portée en route : destination", "45.0" in r[3], r)
        r = run("offline=false")
        ck(l + " relais joignable : sa position", "44.5" in r[3], r)
        r = run("S.park=null")
        ck(l + " relais sans position : destination", r[0].startswith("Destination"), r)
        r = run("localStorage.removeItem('lastDest')")
        ck(l + " rien : explication, pas de lien", r[2] == "none" and r[0].startswith("Pas encore" if F else "No position"), r)
        ck(
            l + " texte du relais dans la langue de la page",
            pg.evaluate("__h(\"pl({k:'Arrêt',kEn:'Off'},'k')\")") == ("Arrêt" if F else "Off")
            and pg.evaluate("__h(\"pl({k:'Arrêt'},'k')\")") == "Arrêt",
        )
        pg.click("#tabs button[data-k=relay]")
        pg.wait_for_timeout(500)
        pg.evaluate("document.querySelectorAll('#relayScr button.accH[aria-expanded=false]').forEach(b=>b.click())")
        x = pg.inner_text("#relayScr")
        ck(l + " écran Relais", ("Plein régime" in x) == F and ("Full (powered)" in x) != F, x[:300])
        pg.screenshot(path=env.W + f"/v14-relay-{l}.png")
        ck(l + " aucune erreur JS", not errs, errs)
        c.close()
    b.close()

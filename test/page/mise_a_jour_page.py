import env
import subprocess, time
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)))


srv = subprocess.Popen(
    ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo13.log", "w"), stderr=subprocess.STDOUT
)
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    c = b.new_context(viewport={"width": 402, "height": 812}, device_scale_factor=2, locale="fr-FR", ignore_https_errors=True)
    pg = c.new_page()
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.goto("https://127.0.0.2:8443/")
    pg.wait_for_timeout(800)
    pg.fill("#pinIn", "1234")
    pg.click("#bPin")
    pg.wait_for_timeout(2500)

    def ver(v, nav="0"):
        assert (
            pg.evaluate(
                "([v,n])=>fetch('/api/x/ver',{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams({v:v,nav:n})}).then(r=>r.status)",
                [v, nav],
            )
            == 200
        )
        pg.wait_for_timeout(6000)

    H = "#home .pgUpd"
    R = "#relayScr .pgUpd"
    ver(env.VER)
    ck("même version : pas de bouton", pg.is_hidden(H))
    ver(env.later(1))
    ck("relais plus récent : bouton", pg.is_visible(H) and env.VER + " → " + env.later(1) in pg.inner_text(H), pg.inner_text(H))
    pg.screenshot(path=env.W + "/v13-home.png")
    pg.click("#tabs button[data-k=relay]")
    ck(
        "aussi dans Relais, bouton vert",
        pg.is_visible(R)
        and pg.evaluate(
            "getComputedStyle(document.querySelector('#relayScr .pgUpd button')).backgroundColor===getComputedStyle(document.querySelector('#home .pgUpd button')).backgroundColor"
        ),
    )
    pg.screenshot(path=env.W + "/v13-relay.png")
    pg.click("#tabs button[data-k=home]")
    ver(env.later(1), "1")
    ck("guidage en cours : masqué", pg.is_hidden(H))
    ver(env.later(1))
    tok = pg.evaluate("localStorage.getItem('relayToken')")
    pg.evaluate("window.__x=1")
    pg.click(H + " button")
    pg.wait_for_timeout(6500)
    ck(
        "page rechargée, association gardée",
        pg.evaluate("window.__x") is None and pg.evaluate("localStorage.getItem('relayToken')") == tok and pg.is_visible("#home"),
    )
    ck("toujours ancienne : conseil affiché", "fermer complètement" in pg.inner_text(H), pg.inner_text(H))
    ver(env.later(2))
    ck("version suivante : bouton normal", "→ " + env.later(2) in pg.inner_text(H))
    ver(env.VER)
    ck("à jour : disparaît", pg.is_hidden(H))
    ck("navigateur : bande absente", pg.evaluate("getComputedStyle(document.getElementById('topEdge')).display") == "none")
    adm = lambda k: (
        pg.click("#tabs button[data-k=home]"),
        pg.click("#tabs button[data-k=admin]"),
        pg.wait_for_timeout(300),
        pg.click(f"#acc-{k} .accH"),
        pg.wait_for_timeout(500),
    )
    log = lambda: open(env.W + "/wo13.log").read()
    adm("dz")
    pg.select_option("#dzLen1", "1000")
    pg.wait_for_timeout(800)
    ck("distance envoyée", "dzLen1=1000" in log())
    pg.screenshot(path=env.W + "/v13-dz.png", full_page=True)
    adm("diag")
    pg.select_option("#keepSel", "10")
    pg.wait_for_timeout(6000)
    ck("répétition envoyée et relue", "navKeepalive=10" in log() and pg.input_value("#keepSel") == "10")
    pg.click("button[data-tip=tipKeep]")
    ck("bulle « i »", pg.is_visible("#tipKeep"))
    pg.screenshot(path=env.W + "/v13-diag.png", full_page=True)
    adm("nrj")
    ck("tarif lu", pg.input_value("#tarSel") == "hphc" and pg.is_visible("#tHp"))
    pg.select_option("#tarSel", "base")
    ck("prix unique", pg.is_visible("#tBase") and pg.is_hidden("#tHp"))
    pg.screenshot(path=env.W + "/v13-nrj.png")
    ck("plus de boutons dans Réglages", pg.locator("#admin .seg").count() == 0)
    ck("aucune erreur JS", not errs, errs)
    c.close()
    N = {"dz": 4, "nrj": 6, "diag": 1, "aff": 7}
    bad = []
    D = env.PAGE
    G = "()=>{const r=[...document.querySelectorAll('#admin .dsp:not(.wide)')].filter(e=>e.offsetParent).map(e=>{const a=e.getBoundingClientRect(),s=e.querySelector('select,.num'),q=s.getBoundingClientRect(),l=e.querySelector('label'),k=l.getBoundingClientRect();return [q.left,q.right,(q.top-a.top)-(a.bottom-q.bottom),k.right-q.left,l.scrollWidth-l.clientWidth]});const u=(i)=>Math.max(...r.map(x=>x[i]))-Math.min(...r.map(x=>x[i]));return {n:r.length,l:u(0),d:u(1),v:Math.max(...r.map(x=>Math.abs(x[2]))),o:Math.max(...r.map(x=>x[3])),t:Math.max(...r.map(x=>x[4]))}}"
    for w in (375, 390, 393, 402, 414, 420, 428, 430, 440):
        for z in ("100", "115", "130"):
            for l in ("fr", "en"):
                c = b.new_context(viewport={"width": w, "height": 812}, device_scale_factor=2)
                pg = c.new_page()
                pg.goto(f"{D}?size={z}&lang={l}&theme=dark")
                pg.wait_for_timeout(300)
                pg.click("#tabs button[data-k=admin]")
                for k in N:
                    pg.click(f"#acc-{k} .accH")
                    pg.wait_for_timeout(120)
                    g = pg.evaluate(G)
                    if g["n"] != N[k] or g["l"] > 0.6 or g["d"] > 0.6 or g["v"] > 2 or g["o"] > 0 or g["t"] > 0:
                        bad.append((w, z, l, k, g))
                    if pg.evaluate("document.documentElement.scrollWidth>innerWidth+1"):
                        bad.append((w, z, l, k, "large"))
                if (w, z, l) in ((402, "100", "fr"), (402, "130", "fr"), (375, "130", "fr")):
                    pg.screenshot(path=env.W + f"/v13-{w}-{z}.png")
                c.close()
    ck("listes alignées, centrées, sans chevauchement (9 largeurs × 3 tailles × 2 langues)", not bad, bad[:4])
    b.close()
    # icône d'écran d'accueil simulée
    b = p.chromium.launch()
    c = b.new_context(viewport={"width": 402, "height": 812})
    pg = c.new_page()
    pg.add_init_script("Object.defineProperty(navigator,'standalone',{value:true})")
    pg.goto(D + "?theme=dark")
    pg.wait_for_timeout(400)
    pg.click("#tabs button[data-k=admin]")
    pg.click("#acc-gps .accH")
    pg.wait_for_timeout(300)
    r = pg.evaluate(
        "()=>{const e=document.getElementById('topEdge'),q=e.getBoundingClientRect(),c=getComputedStyle(e),t=document.elementFromPoint(innerWidth/2,4);return [q.top,q.left,q.width,q.height,c.backgroundColor,getComputedStyle(document.body).backgroundColor,t&&t.id,document.querySelector('#acc-gps .accH').getBoundingClientRect().top]}"
    )
    ck(
        "icône : bande opaque en haut, 12 px, pleine largeur",
        r[0] == 0 and r[1] == 0 and r[2] == 402 and r[3] == 12 and r[4] == r[5] and r[6] == "topEdge",
        r,
    )
    ck("rubrique ouverte sous la bande", r[7] >= 12, r)
    b.close()
srv.kill()

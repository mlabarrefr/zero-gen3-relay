import env
import subprocess, time, re
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)))


def go():
    s = subprocess.Popen(
        ["java", "-Dips=127.0.0.2", "-Dhotspot=1", "-DclientAs=172.20.10.1", "-cp", env.CP, "WebTest"],
        stdout=open(env.W + "/wo15.log", "w"),
        stderr=subprocess.STDOUT,
    )
    time.sleep(4)
    return s


srv = go()
U = "https://127.0.0.2:8443/"
WS = "window.WebSocket=function(){this.close=()=>{};this.send=()=>{};this.readyState=0};const f0=window.fetch;window.fetch=(u,o)=>String(u).endsWith('/api/relay')?new Promise(r=>setTimeout(r,2000)).then(()=>f0(u,o)):f0(u,o)"


def diag(pg):
    pg.click("#tabs button[data-k=home]")
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(900)
    pg.click("#acc-sec .accH")
    pg.wait_for_timeout(300)


PAIR = "()=>fetch('/api/pair',{method:'POST',headers:{'X-Pin':'1234'}}).then(r=>r.json()).then(j=>j.ok)"
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=["--no-proxy-server"])
        errs = []

        def ctx(l="fr-FR", init=None):
            c = b.new_context(viewport={"width": 402, "height": 812}, device_scale_factor=1.5, ignore_https_errors=True, locale=l)
            g = c.new_page()
            g.on("pageerror", lambda e: errs.append(str(e)))
            if init:
                g.add_init_script(init)
            g.goto(U)
            g.wait_for_timeout(3500)
            return c, g

        c, pg = ctx()
        diag(pg)
        ck(
            "relais jamais associé : phrase, pas de tiret",
            pg.is_hidden("#lockCode") and "Aucun code" in pg.inner_text("#lockNote"),
            pg.inner_text("#lockNote"),
        )
        pg.screenshot(path=env.W + "/v15-none.png")
        pg.evaluate(PAIR)
        c.close()
        c, pg = ctx()
        ck("iPhone du partage admis sans clé", pg.is_hidden("#gate") and pg.evaluate("localStorage.getItem('relayToken')") is None)
        diag(pg)
        code = pg.inner_text("#lockCode")
        ck("code affiché sans clé", re.fullmatch(r"\d{3} \d{3}", code) and pg.is_hidden("#lockNote"), code)
        pg.locator("#lockCode").scroll_into_view_if_needed()
        pg.click("button[data-tip=tipLock]")
        ck("bulle : téléphone perdu ou vendu", "dissociez-le" in pg.inner_text("#tipLock"))
        pg.screenshot(path=env.W + "/v15-code.png")
        pg.evaluate(PAIR)
        diag(pg)
        ck("nouvelle association : même code", pg.inner_text("#lockCode") == code, pg.inner_text("#lockCode"))
        srv.kill()
        srv.wait()
        pg.wait_for_timeout(20000)
        diag(pg)
        ck(
            "hors ligne : code toujours là",
            pg.evaluate("document.body.classList.contains('offline')") and pg.inner_text("#lockCode") == code,
            pg.inner_text("#lockCode"),
        )
        pg.evaluate("localStorage.removeItem('lastLock')")
        diag(pg)
        ck("hors ligne jamais connecté : phrase", "Connectez-vous une fois" in pg.inner_text("#lockNote"))
        srv = go()
        pg.wait_for_timeout(8000)
        diag(pg)
        ck("relais relancé : même code revenu", pg.inner_text("#lockCode") == code, pg.inner_text("#lockCode"))
        pg.evaluate("()=>fetch('/api/unpair')")
        diag(pg)
        ck("dissocié : plus de code", pg.is_hidden("#lockCode") and "Aucun code" in pg.inner_text("#lockNote"))
        pg.evaluate(PAIR)
        diag(pg)
        ck("réassocié : nouveau code", pg.inner_text("#lockCode") not in ("", code))
        c.close()
        J = "()=>['rApp','rPhone','rBle','rSetup','rMaps'].map(i=>{const e=document.getElementById(i);return e.querySelectorAll('.sk').length+e.textContent.length})"
        for l in ("fr-FR", "en-GB"):
            c, pg = ctx(l, WS)
            diag(pg)
            ck(l + " code", pg.is_visible("#lockCode"))
            pg.click("#tabs button[data-k=home]")
            pg.click("#tabs button[data-k=relay]")
            pg.wait_for_timeout(60)
            v = pg.evaluate(J)
            ck(l + " écran Relais, relais lent : squelette partout", all(v) and pg.locator("#relayScr .sk:visible").count() == 5, v)
            pg.screenshot(path=env.W + "/v15-sk.png")
            pg.wait_for_timeout(2500)
            ck(l + " puis données", pg.locator("#rApp .sk").count() == 0 and all(pg.evaluate(J)))
            pg.reload()
            pg.wait_for_timeout(2500)
            pg.click("#tabs button[data-k=relay]")
            pg.wait_for_timeout(60)
            t = pg.inner_text("#rLink")
            ck(l + " réouverture : copie datée tout de suite", all(pg.evaluate(J)) and ("copie du" in t or "copy from" in t), t)
            pg.wait_for_timeout(2600)
            t = pg.inner_text("#rLink")
            ck(l + " puis données fraîches", "copie du" not in t and "copy from" not in t, t)
            c.close()
        ck("aucune erreur JS", not errs, errs)
        b.close()
finally:
    srv.kill()

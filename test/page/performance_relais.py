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
        "état : champ perf et capteurs",
        pg.evaluate(
            "fetch('/api/state',{headers:{'X-Token':localStorage.getItem('relayToken')}}).then(r=>r.json()).then(j=>('perf' in j)&&('sensorsAt' in j)&&('sensorsGpsMax' in j))"
        ),
    )
    ck("damier atténué (capteurs jamais mesurés)", pg.evaluate("getComputedStyle(document.getElementById('perfIc')).opacity") == "0.45")
    pg.click("#bPerf")
    pg.wait_for_timeout(400)
    ck(
        "appui : raison dans le bandeau, page non ouverte",
        pg.inner_text("#ban").startswith("!\nPerformance :") and pg.is_hidden("#perfScr"),
        pg.inner_text("#ban")[:90],
    )
    pg.click("#tabs button[data-k=home]")
    pg.click("#cOdo")
    pg.wait_for_timeout(1200)
    if pg.locator("#jShB button[data-i]").count():
        pg.locator("#jShB button[data-i]").first.click()
    srv.kill()
    srv.wait()
    pg.wait_for_timeout(20000)
    ck("hors ligne", pg.evaluate("document.body.classList.contains('offline')"))
    n = pg.locator(".trDelB").count()
    ck(
        "suppression inactive hors ligne",
        n > 0 and pg.evaluate("getComputedStyle(document.querySelector('.trDelB')).pointerEvents") == "none",
        str(n),
    )
    ck("aucune erreur JS", not errs, str(errs[:3]))
    b.close()
print(sum(R), "/", len(R))

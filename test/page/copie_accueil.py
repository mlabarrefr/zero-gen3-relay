import env
import subprocess, time, json, re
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
    pg.wait_for_timeout(2500)
    pg.click("#tabs button[data-k=relay]")
    pg.wait_for_timeout(2000)
    html = pg.evaluate("fetch('/').then(r=>r.text())")
    srv.kill()
    srv.wait()
    pg2 = c.new_page()
    pg2.on("pageerror", lambda e: errs.append(str(e)))
    pg2.route("https://127.0.0.2:8443/", lambda r: r.fulfill(status=200, content_type="text/html; charset=utf-8", body=html))
    pg2.goto("https://127.0.0.2:8443/")
    pg2.wait_for_timeout(17000)
    ck("réouverture hors ligne : pastille", "Relais hors de portée" in pg2.inner_text("#home"))
    pg2.click("#tabs button[data-k=relay]")
    pg2.wait_for_timeout(1500)
    pg2.evaluate("document.querySelectorAll('#relayScr button.accH[aria-expanded=false]').forEach(b=>b.click())")
    t = pg2.inner_text("#relayScr")
    ck("écran Relais : copie datée", "copie du" in t and "Version du relais" in t, t.replace("\n", " | ")[:160])
    pg2.screenshot(path=env.W + "/v0106-relais.png")
    pg2.click("#tabs button[data-k=home]")
    pg2.wait_for_timeout(400)
    pg2.screenshot(path=env.W + "/v0106-accueil.png")
    ck("ligne datée affichée", pg2.is_visible("#stale"), repr(pg2.inner_text("#stale")))
    pack = json.loads(env.read(env.ROOT + "/assets/lang/page.fr.json"))
    s = re.sub(r"__T_(\w+?)__", lambda m: pack[m[1]], env.read(env.ROOT + "/assets/sw.js"))
    pre = json.loads(re.search(r'const PREFIX = (".*?");\n', s).group(1))
    none = pg2.evaluate(
        "(src)=>{const location={host:'172.20.10.5:8443'};return eval(src)}",
        re.search(r"const NONE = (.*?);\n(?=self\.|async|const|function)", s, re.S).group(1),
    )
    open(env.W + "/fb.html", "w").write(pre + none)
    pg3 = c.new_page()
    pg3.goto("file://" + env.W + "/fb.html")
    pg3.wait_for_timeout(300)
    bg = pg3.evaluate("getComputedStyle(document.body).backgroundColor")
    ck("page de secours sur fond sombre", bg == "rgb(14, 17, 19)", bg)
    ck("bouton Réessayer", pg3.locator("button", has_text="Réessayer").count() == 1)
    ck("adresse du relais dans le message", "(adresse 172.20.10.5:8443)" in pg3.inner_text("body"), pg3.inner_text("body")[:200])
    pg3.screenshot(path=env.W + "/v0106-secours.png")
    ck("aucune erreur JS", not errs, str(errs[:3]))
    b.close()
print(sum(R), "/", len(R))

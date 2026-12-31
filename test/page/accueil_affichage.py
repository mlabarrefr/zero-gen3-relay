import env
import journaux as jh
import subprocess, time, json
from playwright.sync_api import sync_playwright

ko = 0


def ck(n, c, i=""):
    global ko
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)))


srv = subprocess.Popen(
    ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=open(env.W + "/wo12.log", "w"), stderr=subprocess.STDOUT
)
time.sleep(4)
with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])

    def ctx(w=402, h=874, **k):
        c = b.new_context(viewport={"width": w, "height": h}, device_scale_factor=2, locale="fr-FR", ignore_https_errors=True, **k)
        c.route("**/*tile*/**", lambda r: r.abort())
        return c

    c = ctx()
    pg = c.new_page()
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    U = "https://127.0.0.2:8443/"
    pg.goto(U)
    pg.wait_for_timeout(800)
    pg.fill("#pinIn", "1234")
    pg.click("#bPin")
    pg.wait_for_timeout(2500)
    x = lambda path, d: pg.evaluate(
        "([p,d])=>fetch(p,{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams(d)}).then(r=>r.status)",
        [path, d],
    )
    tx = lambda i: pg.inner_text(i)

    # --- consommation
    def trip(extra):
        assert x("/api/x/jx", {"v": extra}) == 200
        pg.wait_for_timeout(200)
        jh.shut(pg)
        pg.click("#tabs button[data-k=home]")
        pg.click("#cOdo")
        pg.wait_for_timeout(1300)
        if pg.locator("#jShB button[data-i]").count():
            pg.locator("#jShB button[data-i]").first.click()
        return pg.inner_text("#jShB")

    r = trip("")
    ck("ancien trajet : énergie non enregistrée", "non enregistrées" in r)
    ck("ancien trajet : estimé", "≈ " in r and "d’après le %" in r, r)
    # km 20, min 30 -> 40 km/h (doublons de clés JSON : la dernière gagne)
    r = trip(',"kwhOut":1.52,"kwhIn":0.1,"powerMax":30,"torqueMax":90,"coveredS":1790')
    ck("40 km/h : estimé", "≈ " in r, r)
    r = trip(',"min":24,"kwhOut":1.52,"kwhIn":0.1,"powerMax":30,"torqueMax":90,"coveredS":1430')
    ck("50 km/h : mesuré 71", "71 Wh/km · mesurée" in r, r)
    r = trip(',"min":24,"kwhOut":0.12,"kwhIn":0.01,"powerMax":30,"torqueMax":90,"coveredS":120')
    ck("guidage (8 % relevé) : estimé", "≈ " in r, r)
    pg.wait_for_timeout(400)
    r = pg.inner_text("#jShB")
    ck("détail : relevé pendant 8 % du trajet", "Relevé pendant" in r and "8 % du trajet" in r, r)
    ck("deux décimales", "0,12 kWh" in r and "0,01 kWh" in r, r)
    r = trip(',"min":24,"kwhOut":1.52,"kwhIn":0.1,"powerMax":30,"torqueMax":90')
    ck("sans durée relevée (avant 0.11.12) : estimé", "≈ " in r, r)
    jh.shut(pg)

    # --- codes défaut
    def fl(ph, codes, at, conn):
        x("/api/x/faults", {"phase": ph, "codes": codes, "at": str(at), "conn": conn})

    N = int(time.time() * 1000)

    def adm():
        pg.click("#tabs button[data-k=home]")
        pg.click("#tabs button[data-k=admin]")
        pg.wait_for_timeout(300)
        pg.click("#acc-moto .accH")
        pg.wait_for_timeout(600)

    fl("", "", 0, "true")
    adm()
    ck("jamais lus", tx("#flOut") == "Jamais lus" and pg.is_enabled("#bFl"), tx("#flOut"))
    ck("codes défaut dans Moto", pg.evaluate("!!document.querySelector('#acc-moto #flCard')"))
    fl("wait", "", 0, "true")
    pg.click("#bFl")
    pg.wait_for_timeout(500)
    ck("lecture en cours : barres, bouton inactif", pg.locator("#flOut .sk").count() == 2 and pg.is_disabled("#bFl"), tx("#flOut"))
    fl("", "25,41,18,70,300", N, "true")
    pg.wait_for_timeout(1500)
    o = tx("#flOut")
    ck(
        "codes et textes",
        "Batterie 12 V faible" in o
        and "Température du moteur élevée" in o
        and o.count("Code absent du manuel") == 2
        and "Défaut de la moto" in o
        and "300" in o,
        o,
    )
    ck("date de lecture, bouton actif", tx("#flAt").startswith("Lus le") and pg.is_enabled("#bFl"), tx("#flAt"))
    pg.screenshot(path=env.W + "/v12-codes.png")
    fl("", "", N, "true")
    pg.click("#bFl")
    pg.wait_for_timeout(700)
    ck("aucun code", tx("#flOut") == "Aucun code défaut", tx("#flOut"))
    fl("mute", "25", N, "true")
    pg.click("#bFl")
    pg.wait_for_timeout(700)
    ck("pas de réponse", "n’a pas répondu" in tx("#flOut") and tx("#flAt").startswith("Dernière"), tx("#flOut"))
    fl("bad", "", 0, "true")
    pg.click("#bFl")
    pg.wait_for_timeout(700)
    ck("réponse non comprise", "non comprise" in tx("#flOut"))
    fl("", "25", N, "false")
    pg.click("#bFl")
    pg.wait_for_timeout(700)
    ck(
        "moto non connectée : ancienne lecture gardée",
        "mettre le contact" in tx("#flOut") and "Batterie 12 V" in tx("#flOut") and pg.is_disabled("#bFl"),
        tx("#flOut"),
    )
    # --- affichage
    pg.click("#acc-aff .accH")
    pg.wait_for_timeout(300)
    ck("7 listes, aucune rangée de boutons", pg.locator("#dispPrefs select").count() == 7 and pg.locator("#dispPrefs .seg").count() == 0)
    ck(
        "tailles",
        pg.locator("#dspSize option").all_inner_texts() == ["Normale", "Grande", "Très grande"],
        pg.locator("#dspSize option").all_inner_texts(),
    )
    ck("échelle normale", tx("#scaleDiag") == "Affichage à l’échelle normale", tx("#scaleDiag"))
    pg.screenshot(path=env.W + "/v12-aff.png")
    pg.select_option("#dspTheme", "dark")
    ck("thème sombre", pg.evaluate("document.documentElement.dataset.theme") == "dark")
    pg.screenshot(path=env.W + "/v12-aff-s.png")
    pg.select_option("#dspLang", "en")
    pg.wait_for_timeout(400)
    ck(
        "anglais, options traduites",
        pg.locator("#dspTheme option").all_inner_texts() == ["Auto", "Light", "Dark"] and pg.input_value("#dspTheme") == "dark",
    )
    pg.select_option("#dspLang", "fr")
    pg.select_option("#dspMap", "topo")
    ck("relief : teinte masquée", pg.is_hidden("#toneRow"))
    pg.select_option("#dspMap", "std")
    ck("standard : teinte visible", pg.is_visible("#toneRow"))
    pg.select_option("#dspUnit", "mph")
    ck("mph", pg.evaluate("localStorage.getItem('zgUnit')") == "mph")
    pg.select_option("#dspUnit", "kmh")
    pg.select_option("#dspSize", "130")
    pg.reload()
    pg.wait_for_timeout(2000)
    ck("130 % gardé", pg.evaluate("document.body.style.zoom") == "1.3")
    for old, new in (("85", "100"), ("150", "130"), ("175", "130"), ("zz", "100"), ("115", "115")):
        pg.evaluate("v=>localStorage.setItem('zgSize',v)", old)
        pg.reload()
        pg.wait_for_timeout(1200)
        ck(
            f"ancienne taille {old} -> {new}",
            pg.input_value("#dspSize") == new and float(pg.evaluate("document.body.style.zoom")) == int(new) / 100,
        )
    pg.evaluate("document.body.classList.add('offline')")
    pg.click("#tabs button[data-k=admin]")
    pg.click("#acc-aff .accH")
    ck("hors ligne : listes utilisables", pg.evaluate("getComputedStyle(document.getElementById('dspSize')).pointerEvents") == "auto")
    ck("aucune erreur JS", not errs, errs)
    c.close()
    # --- zoom Safari simulé
    c = ctx()
    c.add_init_script("Object.defineProperty(window,'visualViewport',{value:{scale:0.5,addEventListener(){}}})")
    pg = c.new_page()
    pg.goto(env.PAGE)
    pg.wait_for_timeout(900)
    pg.click("#tabs button[data-k=admin]")
    pg.click("#acc-aff .accH")
    ck("zoom du navigateur 50 % signalé", "à 50 %" in tx("#scaleDiag") and "Zoom de la page" in tx("#scaleDiag"), tx("#scaleDiag"))
    c.close()
    # --- toutes les tailles sur tous les écrans
    J = "()=>[...document.querySelectorAll('#tabs button')].every(e=>{const r=e.getBoundingClientRect(),s=e.querySelector('span').getBoundingClientRect();return r.left>=-0.5&&r.right<=innerWidth+0.5&&s.left>=r.left-1&&s.right<=r.right+1})&&document.documentElement.scrollWidth<=innerWidth+1"
    bad = []
    for w, h in ((375, 667), (375, 812), (390, 844), (393, 852), (402, 874), (414, 896), (420, 912), (428, 926), (430, 932), (440, 956)):
        for z in ("100", "115", "130"):
            for l in ("fr", "en"):
                c = ctx(w, h)
                pg = c.new_page()
                pg.goto(env.PAGE + f"?size={z}&lang={l}")
                pg.wait_for_timeout(350)
                for k in ("home", "relay", "gps", "jrn", "admin"):
                    pg.click(f"#tabs button[data-k={k}]")
                    pg.wait_for_timeout(40)
                    if k == "admin":
                        pg.click("#acc-aff .accH")
                        pg.wait_for_timeout(40)
                    if not pg.evaluate(J):
                        bad.append((w, z, l, k))
                if w in (375, 402) and z == "130" and l == "fr" and h != 667:
                    pg.screenshot(path=env.W + f"/v12-{w}-130.png")
                if k == "admin" and pg.evaluate(
                    "[...document.querySelectorAll('#dispPrefs select')].some(e=>e.getBoundingClientRect().right>innerWidth)"
                ):
                    bad.append((w, z, l, "liste"))
                c.close()
    ck("10 écrans × 3 tailles × 2 langues × 5 onglets : rien ne dépasse", not bad, bad)
    b.close()
srv.kill()

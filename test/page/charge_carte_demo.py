import env
import journaux as jh
from playwright.sync_api import sync_playwright

R = []


def ck(n, ok, i=""):
    R.append(ok)
    print(("OK  " if ok else "ÉCHEC ") + n, i)


with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    pg = b.new_page(viewport={"width": 390, "height": 844}, device_scale_factor=2, locale="fr-FR")
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.goto(env.PAGE)
    pg.wait_for_timeout(1500)
    ck("démo en charge : éclair visible", pg.get_attribute("#gaugeBolt", "opacity") == "1")
    pg.wait_for_timeout(500)
    D = "[...document.querySelectorAll('#gaugeBolt .boltSeg')].map(p=>p.getAttribute('d')||'').join('#')"
    d1 = pg.evaluate(D)
    pg.wait_for_timeout(230)
    d2 = pg.evaluate(D)
    ck("éclair en mouvement", d1 != d2, (d1[:30], d2[:30]))
    for _ in range(20):
        segs = pg.evaluate(
            "[...document.querySelectorAll('#gaugeBolt .boltSeg')].map(p=>[p.getAttribute('d')||'',+p.getAttribute('stroke-width')])"
        )
        if all(x[0] for x in segs):
            break
        pg.wait_for_timeout(60)
    first = segs[0][0]
    ck(
        "0.11.7 : éclair depuis le zéro (haut de l’anneau)",
        first.startswith("M100.") or first.startswith("M99.") or first.startswith("M101."),
        first[:20],
    )
    ck("0.11.7 : queue plus fine que la pointe", segs[0][1] < segs[-1][1], [x[1] for x in segs])
    w = [
        pg.evaluate(
            "[...document.querySelectorAll('#gaugeBolt .bulge')].map(c=>c.getAttribute('stroke-opacity')=='1'?+c.getAttribute('stroke-width'):0)"
        )
    ]
    ck("renflement jusqu’à 21 px", max(w[0]) >= 20.9, w)
    pg.screenshot(path=env.W + "/v0112-accueil.png")
    ck(
        "damier vert disponible",
        pg.get_attribute("#perfIc", "class") == "round ok" and pg.evaluate("document.getElementById('perfIc').style.opacity") == "",
    )
    ck("GPS vert", pg.get_attribute("#navIc", "class") == "round ok")
    pg.click("#bPerf")
    pg.wait_for_timeout(300)
    pg.click("#bPerfGo")
    pg.wait_for_timeout(200)
    pg.click("#bPerfOk")
    pg.wait_for_timeout(2500)
    ck("damier pulsé pendant la mesure", "pulse" in pg.get_attribute("#perfIc", "class"))
    ck(
        "GPS gris pendant la mesure",
        pg.get_attribute("#navIc", "class") == "round" and pg.evaluate("document.getElementById('navIc').style.opacity") == "0.45",
    )
    pg.click("#bPerfStop") if pg.is_visible("#bPerfStop") else None
    pg.wait_for_timeout(1500)
    jh.goto(pg)
    jh.opn(pg, "trips")
    ck("trajet fictif en tête : 7,6 km", "7,6 km" in pg.locator("#jShB button[data-i]").first.inner_text())
    ck("pas de carte dans la liste", pg.locator(".trMap").count() == 0)
    t = jh.ent(pg, "trips", 0)
    ck(
        "carte dans le détail",
        pg.locator(".trMap").count() == 1 and pg.locator(".trMap polyline").count() >= 2,
        pg.locator(".trMap polyline").count(),
    )
    cols = pg.evaluate("[...new Set([...document.querySelectorAll('.trMap polyline')].map(l=>l.style.stroke))]")
    ck("couleurs vitesse (vert et orange)", len(cols) >= 2, cols)
    ck("légende", "≤ 50 km/h" in t and "> 90 km/h" in t)
    pg.locator(".trMap").click()
    pg.wait_for_timeout(300)
    ck("appui sur la carte : détail reste ouvert", pg.locator(".trMap").count() == 1)
    t = jh.ent(pg, "charges", 2)
    ck("charge complète : durées 80 %", "3 h 10 · 1 h 02" in t, t)
    jh.shut(pg)
    pg.click("#tabs button[data-k=home]")
    pg.wait_for_timeout(300)
    ck("pas d’erreur JS", not errs, errs[:3])
    b.close()
print(sum(R), "/", len(R))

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
    pg.wait_for_timeout(1200)
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(500)
    t = jh.ent(pg, "trips", 1)
    ck("pluie faible · 0,6 mm", "pluie faible · 0,6 mm" in t)
    ck("vent 18 km/h de nord-ouest", "18 km/h de nord-ouest" in t)
    ck("vent sur le trajet : de face · 11 km/h", "de face · 11 km/h" in t)
    t = jh.ent(pg, "trips", 0)
    ck(
        "trajet fictif : sec, 7 km/h de sud, de côté",
        "sec" in t and "7 km/h de sud" in t and "de côté" in t,
        t[t.find("Météo") : t.find("Météo") + 80],
    )
    t = jh.ent(pg, "trips", 2)
    ck("trajet ancien : météo non enregistrée", "non enregistrée" in t)
    ck("pas d’erreur JS", not errs, errs[:2])
    b.close()
print(sum(R), "/", len(R))

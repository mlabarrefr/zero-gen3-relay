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
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(600)
    pg.wait_for_timeout(300)
    ck("carte Enregistrer ce trajet masquée (trajets actifs)", pg.is_hidden("#tripRec"))
    t = jh.ent(pg, "trips", 1)
    ck(
        "dernier trajet : énergie consommée/récupérée, puissance, couple",
        "Énergie consommée" in t and "2,94 kWh" in t and "0,31 kWh (11 %)" in t and "31 kW" in t and "106 N·m" in t,
    )
    ck("pas de bouton GPX sans trace", pg.locator(".trGpx").count() == 0)
    t = jh.ent(pg, "trips", 2)
    ck("un seul détail affiché", t.count("Énergie consommée") == 1 and "2,94" not in t)
    ck("trajet sur route : consommation mesurée", "Wh/km · mesurée" in t)
    jh.opn(pg, "charges")
    t = pg.inner_text("#jShB")
    ck("prix absent de la liste", "HP 0" not in t and "Prix" not in t)
    t = jh.ent(pg, "charges", 0)
    ck(
        "détail charge : puissance, énergie/%, 80 %, température, prix",
        "Puissance moyenne · max" in t and "2,3 kW" in t and "Énergie par %" in t and "7,5 °C" in t and "Prix" in t,
        t[:400].replace("\n", " | "),
    )
    t = jh.ent(pg, "charges", 1)
    ck("charge constatée", "Puissance moyenne" not in t and "non enregistrées" in t, t)
    ck("essai : batterie au départ", "Batterie au départ" in jh.ent(pg, "perfs", 0))
    jh.shut(pg)
    # Réglages → Moto
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(500)
    pg.click("#acc-moto .accH")
    pg.wait_for_timeout(800)
    ck("carte Trajets dans Moto, en deuxième", pg.locator("#acc-moto .accB .card").nth(1).inner_text().startswith("Trajets"))
    ck(
        "Enregistrer les trajets coché, trace cochée (démo 0.11.2)",
        pg.is_checked("#tripsOn") and pg.is_checked("#traceOn") and not pg.is_disabled("#traceOn"),
    )
    ck(
        "bascules au style tg",
        "tg" in (pg.get_attribute("#tripsOn", "class") or "") and "tg" in (pg.get_attribute("#traceOn", "class") or ""),
    )
    pg.screenshot(path=env.W + "/v0111-reglage.png", full_page=True)
    pg.click("label[for=tripsOn]")
    pg.wait_for_timeout(2500)
    ck("trajets coupés : trace grisée", not pg.is_checked("#tripsOn") and pg.is_disabled("#traceOn"))
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(600)
    pg.wait_for_timeout(300)
    ck(
        "Journaux : carte + bouton Enregistrer ce trajet",
        pg.is_visible("#tripRec") and pg.is_visible("#bTripRec") and "désactivé" in pg.inner_text("#tripRec"),
    )
    pg.screenshot(path=env.W + "/v0111-rec.png")
    pg.click("#bTripRec")
    pg.wait_for_timeout(300)
    ck("appui : confirmation affichée", "Trajet en cours enregistré" in pg.inner_text("body"))
    ck("pas d’erreur JS", not errs, errs[:2])
    b.close()
print(sum(R), "/", len(R))

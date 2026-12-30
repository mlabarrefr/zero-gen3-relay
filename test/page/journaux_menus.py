import env
import journaux as jh
from playwright.sync_api import sync_playwright

R = {"ok": 0, "ko": 0}


def t(n, c):
    R["ok" if c else "ko"] += 1
    print(("OK   " if c else "ÉCHEC ") + n)


with sync_playwright() as p:
    b = p.chromium.launch(args=["--no-proxy-server"])
    c = b.new_context(
        viewport={"width": 390, "height": 844}, locale="fr-FR", device_scale_factor=2, timezone_id="Europe/Paris", color_scheme="light"
    )
    pg = c.new_page()
    errs = []
    pg.on("pageerror", lambda e: errs.append(str(e)))
    pg.route("https://**", lambda r: r.abort())
    pg.goto(env.PAGE)
    pg.wait_for_timeout(2500)
    t("nom : " + pg.inner_text("#appKind"), pg.inner_text("#appKind") == "Zero Gen3 Relay" and pg.title() == "Zero Gen3 Relay")
    t("5 boutons dans l'ordre", pg.eval_on_selector_all("#tabs button", 'b=>b.map(x=>x.dataset.k).join(",")') == "home,gps,jrn,relay,admin")
    pg.click("#tabs button[data-k=admin]")
    pg.wait_for_timeout(400)
    t(
        "titre Réglages, sans retour, 8 rubriques",
        "Réglages" in pg.inner_text("#admin")
        and not pg.is_visible("#bBack")
        and pg.locator("#admin .acc").count() == 8
        and not pg.is_visible("#bJrn"),
    )
    pg.click("#tabs button[data-k=relay]")
    pg.wait_for_timeout(800)
    t(
        "Relais sans retour, « le … »",
        not pg.is_visible("#bRelBack") and "Associé le" not in pg.inner_text("#rLink") and "le 08/12/2026" in pg.inner_text("#rLink"),
    )
    pg.click("#tabs button[data-k=gps]")
    pg.wait_for_timeout(400)
    t("GPS sans retour, loupe", not pg.is_visible("#bNavBack") and pg.locator(".srchBtn svg").count() == 1)
    bg = pg.eval_on_selector(".srchBtn", "e=>getComputedStyle(e).backgroundColor")
    t("loupe en gris clair : " + bg, bg != "rgb(255, 122, 26)")
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(600)
    t(
        "Journaux par la barre, actif, sans retour",
        pg.is_visible("#jrnScr") and "on" in pg.get_attribute("#tabs button[data-k=jrn]", "class") and not pg.is_visible("#bJrnBack"),
    )
    s = jh.tot(pg)
    t(
        "libellés du résumé : " + s.replace("\n", " | ")[:300],
        "km par % de batterie" in s and "Wh/km estimé (batterie)" in s and "Wh/km mesuré (compteur)" in s and "(10 trajets)" in s,
    )
    d = jh.ent(pg, "trips", 1)
    t("vitesse et mode séparés", "Vitesse max" in d and "88 km/h" in d and "ML (+1 changement)" in d)
    t("prix avec virgule", any("0,2142 · HC 0,1589" in jh.ent(pg, "charges", i) for i in range(2)))
    jh.tot(pg)
    pg.click("#capHead")
    pg.wait_for_timeout(300)
    s = pg.inner_text("#jrnTot")
    t(
        "capacité : Selon les charges / Selon le compteur moto",
        "Selon les charges" in s and "Selon le compteur moto" in s and "· 2 charges" in s,
    )
    pg.click("#tabs button[data-k=home]")
    pg.wait_for_timeout(300)
    pg.click("#cChg")
    pg.wait_for_timeout(400)
    t(
        "carte Dernière charge → Journaux, onglet Journaux actif",
        pg.is_visible("#jrnScr") and "on" in pg.get_attribute("#tabs button[data-k=jrn]", "class"),
    )
    t("aucune erreur JS " + str(errs[:2]), not errs)
    b.close()
print(R)

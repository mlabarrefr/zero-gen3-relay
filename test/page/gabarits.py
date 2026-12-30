import env
import re
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)[:220]))


D = env.hook()
with sync_playwright() as p:
    b = p.chromium.launch()
    errs = []
    for L in ("fr", "en"):
        for th in ("dark", "light"):
            for w, size in ((402, 100), (375, 150), (440, 100)):
                c = b.new_context(viewport={"width": w, "height": 874}, device_scale_factor=2, locale="fr-FR" if L == "fr" else "en-GB")
                pg = c.new_page()
                pg.on("pageerror", lambda e: errs.append(str(e)))
                pg.goto(D + f"?size={size}&theme={th}&lang={L}")
                pg.wait_for_timeout(600)
                T = f"{L} {th} {w}/{size} "
                H = lambda x: pg.evaluate("(c)=>window.__h(c)", x)
                order = pg.evaluate("[...document.querySelectorAll('#tabs button')].map(b=>b.dataset.k).join()")
                ck(T + "ordre des onglets", order == "home,gps,jrn,relay,admin", order)
                pass
                tab = lambda k: (pg.click(f"#tabs button[data-k={k}]"), pg.wait_for_timeout(700))
                tab("relay")
                op = lambda: pg.evaluate("[...document.querySelectorAll('#relayScr .acc.open')].map(e=>e.id).join()")
                pb = lambda: pg.evaluate("[...document.querySelectorAll('#relayScr .acc.pb')].map(e=>e.id).join()")
                ck(T + "tout replié sauf la liaison", op() == "rel-link" and pb() == "", op() + "|" + pb())
                sm = pg.evaluate("[...document.querySelectorAll('#relayScr .acc .s')].map(e=>e.textContent)")
                ck(
                    T + "résumés",
                    sm
                    == (
                        ["Démo", env.VER, "81 % · alimenté", "Connectée", "7/7", "11.150.0101"]
                        if L == "fr"
                        else ["Demo", env.VER, "81 % · powered", "Connected", "7/7", "11.150.0101"]
                    ),
                    sm,
                )
                pg.screenshot(path=env.W + f"/r121-{L}-{th}-{w}-a.png")
                pg.click("#rel-app .accH")
                pg.click("#rel-phone .accH")
                ck(
                    T + "plusieurs ouvertes",
                    op() == "rel-link,rel-app,rel-phone"
                    and pg.is_visible("#bUpd")
                    and pg.get_attribute("#rel-app .accH", "aria-expanded") == "true",
                    op(),
                )
                ck(
                    T + "rien ne dépasse",
                    pg.evaluate(
                        "document.documentElement.scrollWidth<=innerWidth && [...document.querySelectorAll('#relayScr .acc *')].every(e=>e.getBoundingClientRect().right<=innerWidth-8)"
                    ),
                )
                pg.screenshot(path=env.W + f"/r121-{L}-{th}-{w}-b.png", full_page=True)
                H(
                    "Object.assign(demoRelay,{batt:17,plugged:false,bleConnected:false,setupOk:6,setupMissing:['accès aux notifications'],setupMissingEn:['notification access']});relayShow(demoRelay)"
                )
                tab("home")
                tab("relay")
                ck(
                    T + "problèmes : orange et ouvertes ; moto déconnectée calme",
                    pb() == "rel-phone,rel-setup" and op() == "rel-link,rel-phone,rel-setup",
                    pb() + "|" + op(),
                )
                pg.screenshot(path=env.W + f"/r121-{L}-{th}-{w}-c.png")
                ck(
                    T + "rien ne dépasse, problèmes",
                    pg.evaluate(
                        "document.documentElement.scrollWidth<=innerWidth && [...document.querySelectorAll('#relayScr .acc *')].every(e=>e.getBoundingClientRect().right<=innerWidth-8)"
                    ),
                )
                pg.click("#rel-setup .accH")
                H("relayShow(demoRelay)")
                pg.wait_for_timeout(200)
                ck(T + "refermée : reste fermée et orange", "rel-setup" not in op() and "rel-setup" in pb(), op())
                tab("gps")
                tab("relay")
                ck(T + "rouverte à la visite suivante", "rel-setup" in op())
                H("Object.assign(demoRelay,{bleStuck:true});relayShow(demoRelay)")
                ck(T + "moto muette : alerte", pb() == "rel-phone,rel-ble,rel-setup" and "rel-ble" in op(), pb())
                H("updShow({phase:'refused',version:'" + env.VER + "',msg:'x'})")
                ck(T + "mise à jour refusée : carte ouverte", "rel-app" in op() and "rel-app" in pb())
                c.close()
    for L in ("fr", "en"):
        t = (
            open(env.ROOT + f"/assets/install-{L}.html", encoding="utf8")
            .read()
            .replace("{{FP}}", "AA:BB:" * 15 + "CC")
            .replace("{{HTTPS}}", "https://172.20.10.14:8443/")
        )
        for ph in ("iphone", "android"):
            pg = b.new_page(viewport={"width": 390, "height": 1150})
            pg.set_content(t.replace("{{PHONE}}", ph))
            x = pg.inner_text("body")
            ck(
                f"installation {L} {ph} : seulement ses étapes",
                ("Safari" in x) == (ph == "iphone")
                and ("Chrome" in x) == (ph == "android")
                and "{{" not in x
                and "confiance" not in x
                and "sous ton" not in x,
                x,
            )
            ck(f"installation {L} {ph} : largeur", pg.evaluate("document.documentElement.scrollWidth<=innerWidth"))
            pg.screenshot(path=env.W + f"/i121-{L}-{ph}.png", full_page=True)
    ck("aucune erreur JS", not errs, errs)
    b.close()

import env
import journaux as jh
from playwright.sync_api import sync_playwright

ok = ko = 0


def ck(n, v, x=""):
    global ok, ko
    print(("OK  " if v else "ÉCHEC ") + n, x if not v else "")
    ok += bool(v)
    ko += not v


with sync_playwright() as p:
    b = p.chromium.launch()
    err = []
    for L in ("fr", "en"):
        for w, size in ((402, 100), (402, 130), (375, 100), (320, 115)):
            c = b.new_context(viewport={"width": w, "height": 2600}, device_scale_factor=2, locale="fr-FR", is_mobile=True, has_touch=True)
            pg = c.new_page()
            pg.on("pageerror", lambda e: err.append(str(e)))
            pg.goto(env.PAGE + f"?size={size}&theme=dark&lang={L}")
            pg.wait_for_timeout(700)
            J = lambda s: pg.evaluate(s)

            def edges(acc):
                return J(
                    """a=>[...document.querySelectorAll('#acc-'+a+' .dsp select,#acc-'+a+' .dsp input.num')].filter(e=>e.offsetParent).map(e=>{const r=e.getBoundingClientRect();return [e.id,Math.round(r.left*10)/10,Math.round(r.right*10)/10,Math.round(r.height*10)/10]})"""
                    if False
                    else f"[...document.querySelectorAll('#acc-{acc} .dsp select,#acc-{acc} .dsp input.num')].filter(e=>e.offsetParent).map(e=>{{const r=e.getBoundingClientRect();return [e.id,Math.round(r.left),Math.round(r.right),Math.round(r.height)]}})"
                )

            J("document.querySelector('#tabs button[data-k=admin]').click()")
            pg.wait_for_timeout(300)
            for acc in ("aff", "nrj"):
                J(f"document.querySelector('#acc-{acc} .accH').click()")
                pg.wait_for_timeout(500)
                for m in ["base", "hphc"] if acc == "nrj" else [""]:
                    if m:
                        pg.select_option("#tarSel", m)
                    e = edges(acc)
                    t = f"{L} {w} {size} {acc} {m}"
                    ck(
                        t + " : mêmes bords et hauteur",
                        len({x[1] for x in e}) == 1 and len({x[2] for x in e}) == 1 and len({x[3] for x in e}) == 1,
                        e,
                    )
                    ck(t + " : rien ne dépasse", J("document.documentElement.scrollWidth<=innerWidth"))
                    if size == 100 and w == 402:
                        pg.locator(f"#acc-{acc}").screenshot(path=env.W + f"/ali-{L}-{acc}-{m}.png")
            c.close()
    # comportement
    c = b.new_context(viewport={"width": 402, "height": 1800}, locale="en-GB")
    pg = c.new_page()
    pg.on("pageerror", lambda e: err.append(str(e)))
    pg.goto(env.PAGE + "?lang=en")
    pg.wait_for_timeout(700)
    J = pg.evaluate
    J("document.querySelector('#tabs button[data-k=admin]').click()")
    J("document.querySelector('#acc-nrj .accH').click()")
    pg.wait_for_timeout(500)
    v = lambda i: pg.input_value("#" + i)
    ck("euros au départ", v("tarCur") == "EUR" and v("tHp") == "0.2142", v("tHp"))
    pg.select_option("#tarCur", "GBP")
    ck(
        "livres : prix vides, libellés en £",
        v("tHp") == "" and v("tBase") == "" and "£" in pg.inner_text("label[for=tHp]"),
        pg.inner_text("label[for=tHp]"),
    )
    pg.select_option("#tarCur", "EUR")
    ck("retour en euros : prix proposés", v("tHp") == "0.2142" and "€" in pg.inner_text("label[for=tHp]"))
    J("document.querySelector('#acc-aff .accH').click()")
    pg.select_option("#dspUnit", "mph")
    pg.select_option("#dspTemp", "f")
    pg.wait_for_timeout(200)
    ck(
        "zones de danger en miles",
        J("document.querySelector('#dzLen0').selectedOptions[0].textContent") == "2.5 mi",
        J("document.querySelector('#dzLen0').innerText"),
    )
    J("document.querySelector('#tabs button[data-k=jrn]').click()")
    pg.wait_for_timeout(600)
    t = jh.ent(pg, "trips", 0)
    ck("trajets : °F, mi, Wh/mi", "°F" in t and "°C" not in t and "Wh/mi" in t and " km" not in t, t[:300])
    t = jh.ent(pg, "charges", 0)
    ck("charges : Peak / off-peak", "Peak 1.20 + off-peak 5.40" in t and "HP" not in t, t[:200])
    ck("prix en anglais", "Peak 0.2142 · off-peak 0.1589" in t, t[:400])
    s = jh.tot(pg)
    ck("total en euros", s.count("€") > 3 and "$" not in s, s)
    pg.screenshot(path=env.W + "/ali-chg.png")
    ck("aucune erreur JavaScript", not err, err)
    b.close()
print(ok, "OK", ko, "KO")

import env
import subprocess, time, re, json
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)[:300]))


D = env.hook()
SET = """(()=>{const d=(m,j,h)=>new Date(2026,m,j,h||10).getTime();
const T=(t,km)=>({start:t,end:t+1800000,km,from:80,to:70,min:30,temp:10,ok:true,used:true,whKm:100}),C=(t,a,b,k)=>({at:t,from:a,to:b,min:60,exact:true,kwhHp:0,kwhHc:k,cost:k/5,complete:true,tariff:'HC 0.2'});
JRN={trips:[T(d(8,5),12),T(d(9,24,23),9),T(d(9,25,1),6),T(d(11,3),20),T(d(11,3,18),20),T(d(11,10),80),T(d(11,27),10)],charges:[C(d(9,2),20,90,10),C(d(11,3,20),35,90,8),C(d(11,3,23),90,99,1),C(d(11,10,22),0,100,14)],
perfs:[{at:d(11,10,15),type:'dep',unit:'kmh',t:[2.1,4.9],vmax:104,g:.6,mode:'<b>X</b>',temp:9,soc:70}],capUsed:14.4,capNominal:14.4,capMeasured:0};
demoJrn.trips=JRN.trips;demoJrn.charges=JRN.charges;demoJrn.perfs=JRN.perfs;Date.now=()=>new Date(2026,11,27,16).getTime();store.set=()=>true;})()"""
ARC = "(t)=>{const b=document.querySelector(`#jrnCal button[data-d=\"${new Date(2026,11,t).getTime()}\"]`);const f=(c)=>{const e=b.querySelector('circle.'+c);return e?Math.round(100*parseFloat(e.getAttribute('stroke-dasharray').split(' ')[0])/parseFloat(e.getAttribute('stroke-dasharray').split(' ')[1])):0};return [f('jT'),f('jC'),!!b.querySelector('.jDot.jP')]}"
with sync_playwright() as p:
    b = p.chromium.launch()
    errs = []

    def new(l="fr", w=402, z="100", t="dark", tz="Europe/Paris", x=""):
        c = b.new_context(
            viewport={"width": w, "height": 812},
            device_scale_factor=1,
            timezone_id=tz,
            locale="fr-FR" if l == "fr" else "en-GB",
            accept_downloads=True,
        )
        g = c.new_page()
        g.on("pageerror", lambda e: errs.append(str(e)))
        g.goto(f"{D}?lang={l}&theme={t}&size={z}{x}")
        g.wait_for_timeout(400)
        return c, g

    c, pg = new()
    h = lambda s: pg.evaluate("(c)=>__h(c)", s)
    h(SET)
    pg.click("#tabs button[data-k=jrn]")
    pg.wait_for_timeout(500)
    I = lambda: pg.inner_text("#jrnInfo").replace("\n", " ")
    day = lambda t: pg.locator(f'#jrnCal button[data-d="{pg.evaluate(f"new Date(2026,11,{t}).getTime()")}"]')
    ck("mois en cours à l’ouverture", pg.inner_text("#jrnPer") == "Décembre 2026")
    ck("3 lignes du mois", "130,0 km" in I() and "23,0 kWh" in I() and "0-100 : 4,9 s" in I(), I())
    ck("anneaux : 40 km sur 80 = moitié, +64 %", pg.evaluate(ARC, 3) == [50, 64, False], pg.evaluate(ARC, 3))
    ck("jour le plus long : tour complet, 100 %, point jaune", pg.evaluate(ARC, 10) == [100, 100, True], pg.evaluate(ARC, 10))
    ck("10 km : 1/8 (13 %)", pg.evaluate(ARC, 27)[0] in (12, 13))
    ck("jours vides grisés, sans bouton", pg.locator("#jrnCal .jNo").count() == 28 and pg.locator("#jrnCal button").count() == 3)
    ck(
        "mardi 1er décembre bien placé",
        pg.evaluate("[...document.querySelectorAll('#jrnCal .jWk')[1].children].findIndex(e=>e.textContent==='1')") == 1,
    )
    y0 = pg.evaluate("document.getElementById('jrnInfo').getBoundingClientRect().top")
    day(3).click()
    ck(
        "jour choisi : ses chiffres",
        day(3).get_attribute("aria-pressed") == "true" and "40,0 km" in I() and "+64 %" in I() and "–" in I(),
        I(),
    )
    ck("rien ne bouge", pg.evaluate("document.getElementById('jrnInfo').getBoundingClientRect().top") == y0)
    pg.click("#jrnInfo button[data-e=trips]")
    S = lambda: pg.inner_text("#jrnSheet")
    ck(
        "panneau du jour : 2 trajets, le plus récent en tête",
        pg.locator("#jShB button[data-i]").count() == 2
        and pg.locator("#jShB button[data-i]").first.inner_text().startswith("18:00")
        and "Jeu. 3 décembre" in S(),
        S(),
    )
    ck("retour caché dans la liste", pg.is_hidden("#bJBack"))
    pg.locator("#jShB button[data-i]").first.click()
    ck("détail, retour visible", "Supprimer ce trajet" in S() and pg.is_visible("#bJBack"))
    pg.click("#bJBack")
    ck("retour à la liste", pg.locator("#jShB button[data-i]").count() == 2)
    pg.mouse.click(200, 20)
    ck("appui à côté : fermé, jour gardé", pg.is_hidden("#jrnSheet") and day(3).get_attribute("aria-pressed") == "true")
    day(3).click()
    ck("même jour retouché : mois", "130,0 km" in I() and pg.locator("#jrnCal [aria-pressed=true]").count() == 0)
    day(10).click()
    pg.click("#jrnInfo button[data-e=trips]")
    ck("un seul trajet : détail direct", "Supprimer ce trajet" in S() and pg.is_hidden("#bJBack"))
    pg.keyboard.press("Escape")
    ck("Échap ferme", pg.is_hidden("#jrnSheet"))
    pg.click("#jrnInfo button[data-e=perfs]")
    ck("mode affiché en texte, pas en HTML", "<b>X</b>" in S(), S())
    pg.click("#bJClose")
    pg.click("#jrnInfo button[data-e=charges]")
    ck("charge : détail", "0 → 100 %" in S() and "14,00 kWh" in S(), S())
    pg.click("#bJClose")
    ck("mois suivant désactivé", pg.locator(".jNav").nth(1).is_disabled())
    pg.locator(".jNav").first.click()
    ck(
        "novembre vide, jour désélectionné",
        pg.inner_text("#jrnPer") == "Novembre 2026"
        and pg.locator("#jrnInfo button").count() == 0
        and pg.locator("#jrnCal button").count() == 0,
    )
    pg.locator(".jNav").first.click()
    ck(
        "octobre, changement d’heure : 31 jours, 2 jours séparés",
        pg.locator("#jrnCal .jDay").count() == 31 and pg.locator("#jrnCal button").count() == 3,
    )
    pg.locator(".jNav").first.click()
    ck("premier mois : précédent désactivé", pg.locator(".jNav").first.is_disabled())
    pg.click("#segJrn button[data-v=y]")
    Y = pg.inner_text("#jrnYear")
    ck(
        "année : mois actifs, récents en haut",
        re.findall("Décembre|Novembre|Octobre|Septembre", Y) == ["Décembre", "Octobre", "Septembre"]
        and "157,0 km" in I()
        and "33,0 kWh" in I(),
        Y + I(),
    )
    ck("année : lignes sans panneau", pg.locator("#jrnInfo button").count() == 0)
    w = pg.evaluate("[...document.querySelectorAll('#jrnYear .jBar.jT')].map(e=>e.style.width)")
    ck("barres : ratio au mois le plus fort", w == ["100%", "12%", "9%"], w)
    pg.locator("#jrnYear button").nth(1).click()
    ck("mois touché : calendrier", pg.inner_text("#jrnPer") == "Octobre 2026")
    pg.click("#segJrn button[data-v=y]")
    pg.click("#segJrn button[data-v=m]")
    ck("retour Mois : mois en cours", pg.inner_text("#jrnPer") == "Décembre 2026")
    # export
    pg.click("#bJrnMenu")
    ck("menu", pg.is_visible("#bJrnMExp") and pg.is_visible("#bJrnMClr"))
    pg.click("#bJrnMExp")
    ck(
        "export : mois affiché, nombres",
        pg.input_value("#jxPer") == "shown"
        and [pg.inner_text(i) for i in ("#jnTrips", "#jnCharges", "#jnPerfs")] == ["4", "3", "1"]
        and pg.is_hidden("#jxA"),
    )
    pg.evaluate(
        "window.__f=[];File=new Proxy(File,{construct(t,a){__f.push([a[1],a[0][0]]);return new t(...a)}});navigator.canShare=()=>true;navigator.share=(d)=>{window.__n=d.files.length;return Promise.resolve()};0"
    )
    pg.click("#bJrnExp")
    pg.wait_for_timeout(200)
    f = pg.evaluate("__f")
    ck(
        "3 fichiers, un seul partage",
        [x[0] for x in f] == ["trajets-2026-12.csv", "charges-2026-12.csv", "performances-2026-12.csv"] and pg.evaluate("__n") == 3,
        f,
    )
    ck(
        "colonnes et lignes",
        all(len(set(l.count(";") for l in x[1].split("\n"))) == 1 for x in f)
        and len(f[0][1].split("\n")) == 5
        and "2026-12-03 10:00;2026-12-03 10:30;20;80;70;10;30;40,0" in f[0][1],
        f[0][1],
    )
    pg.click("label[for=jxCharges]")
    pg.click("label[for=jxPerfs]")
    pg.select_option("#jxPer", "dates")
    ck("dates au choix : 1er au 27", pg.input_value("#jxA") == "2026-12-01" and pg.input_value("#jxB") == "2026-12-27")
    pg.fill("#jxA", "2026-10-25")
    pg.fill("#jxB", "2026-10-25")
    pg.dispatch_event("#jxB", "change")
    ck("un jour : 1 trajet", pg.inner_text("#jnTrips") == "1")
    pg.evaluate("__f.length=0")
    pg.click("#bJrnExp")
    pg.wait_for_timeout(100)
    f = pg.evaluate("__f")
    ck("fichier daté", len(f) == 1 and f[0][0] == "trajets-2026-10-25-2026-10-25.csv", f)
    pg.fill("#jxB", "2026-10-01")
    pg.dispatch_event("#jxB", "change")
    pg.evaluate("__f.length=0")
    pg.click("#bJrnExp")
    ck("dates inversées : refus", "fin doit suivre" in pg.inner_text("#jxErr") and pg.evaluate("__f.length") == 0)
    pg.select_option("#jxPer", "all")
    pg.click("label[for=jxTrips]")
    ck("aucun type : refus", "au moins un type" in pg.inner_text("#jxErr"))
    pg.click("#bJClose")
    # suppression et effacement
    day(3).click()
    pg.click("#jrnInfo button[data-e=trips]")
    pg.locator("#jShB button[data-i]").first.click()
    pg.click(".trDelB")
    ck("1er appui : confirmation", "Confirmer" in pg.inner_text(".trDelB") and h("JRN.trips.length") == 7)
    pg.click(".trDelB")
    pg.wait_for_timeout(500)
    ck("2e appui : supprimé, reste 1 trajet", h("JRN.trips.length") == 6 and "20,0 km" in I(), I())
    pg.click("#bJClose") if pg.is_visible("#bJClose") else 0
    pg.click("#bJrnMenu")
    pg.click("#bJrnMClr")
    B = pg.locator("#jClr button[data-k=charges]")
    ck("effacer : 3 types avec nombres", B.inner_text() == "Charges (4)")
    B.click()
    ck("confirmation", "charges seront effacées" in pg.inner_text("#jClrT") and h("JRN.charges.length") == 4)
    B.click()
    pg.wait_for_timeout(500)
    ck("charges effacées seulement", h("JRN.charges.length") == 0 and h("JRN.trips.length") == 6 and pg.is_hidden("#jrnSheet"))
    # alerte et vitesse
    big = "(()=>{const q=JRN.trips[0];JRN={...JRN,trips:Array.from({length:%d},(_,i)=>({...q,start:Date.now()-(%d-i)*43200000}))};demoJrn.trips=JRN.trips;const t=performance.now();showJrn();document.body.offsetHeight;return performance.now()-t})()"
    h(big % (1749, 1749))
    ck("1 749 : pas d’alerte", pg.is_hidden("#jrnWarn"))
    h(big % (1750, 1750))
    ck(
        "1 750 : alerte",
        pg.is_visible("#jrnWarn") and re.sub(r"\s", " ", pg.inner_text("#jrnWarnT")) == "Trajets : 1 750 sur 2 000",
        pg.inner_text("#jrnWarnT"),
    )
    pg.screenshot(path=env.W + "/v0120-warn.png")
    pg.click("#bJrnWarn")
    ck("alerte → export de tout", pg.input_value("#jxPer") == "all")
    pg.click("#bJClose")
    ms = h(big % (2000, 2000))
    pg.click("#segJrn button[data-v=y]")
    ms2 = h("(()=>{const t=performance.now();showJrn();document.body.offsetHeight;return performance.now()-t})()")
    print("   2 000 trajets : mois", round(ms, 1), "ms, année", round(ms2, 1), "ms")
    ck("rapide à 2 000 (< 100 ms)", ms < 100 and ms2 < 100)
    c.close()
    # raccourcis de l'accueil
    c, pg = new()
    h(SET)
    pg.click("#cOdo")
    pg.wait_for_timeout(600)
    ck("compteur → trajets", pg.is_visible("#jrnSheet") and pg.inner_text("#jShT") == "Trajets")
    pg.click("#bJClose")
    pg.click("#tabs button[data-k=home]")
    pg.click("#cChg")
    pg.wait_for_timeout(600)
    ck("charge → charges", pg.inner_text("#jShT") == "Charges")
    pg.click("#bJClose")
    pg.wait_for_timeout(500)
    ck("panneau fermé le reste", pg.is_hidden("#jrnSheet"))
    c.close()
    # contraste et débordements : 2 thèmes, 2 langues, 3 tailles, 4 largeurs
    CT = "()=>{const L=(c)=>{const m=c.match(/[\\d.]+/g).map(Number);const f=m.slice(0,3).map(v=>{v/=255;return v<=.03928?v/12.92:((v+.055)/1.055)**2.4});return .2126*f[0]+.7152*f[1]+.0722*f[2]};const bg=(e)=>{while(e){const c=getComputedStyle(e).backgroundColor;if(!/, 0\\)|transparent/.test(c))return c;e=e.parentElement}return 'rgb(0,0,0)'};const bad=[];document.querySelectorAll('#jrnScr *,#jrnSheet *').forEach(e=>{if(!e.offsetParent&&!(e instanceof SVGTextElement))return;if(e.closest('[hidden]')||e.closest('.trMap')||e.closest('.jNo')||e.disabled)return;const own=[...e.childNodes].some(n=>n.nodeType===3&&n.textContent.trim());if(!own)return;const s=getComputedStyle(e),c=e instanceof SVGTextElement?s.fill:s.color,a=L(c),d=L(bg(e)),r=(Math.max(a,d)+.05)/(Math.min(a,d)+.05);if(r<3)bad.push([e.textContent.slice(0,20),r.toFixed(1)])});return bad}"
    bad = []
    for t in ("dark", "light"):
        for l in ("fr", "en"):
            for z in ("100", "115", "130"):
                for w in (375, 402, 430):
                    c, pg = new(l, w, z, t)
                    h = lambda s: pg.evaluate("(c)=>__h(c)", s)
                    h(SET)
                    pg.click("#tabs button[data-k=jrn]")
                    pg.wait_for_timeout(350)

                    def chk(n):
                        r = pg.evaluate(CT)
                        o = pg.evaluate(
                            "[document.documentElement.scrollWidth>innerWidth+1,[...document.querySelectorAll('.jDay,.jRow,.jLn,.jSh,.dsp')].some(e=>e.offsetParent&&e.scrollWidth>e.clientWidth+1)]"
                        )
                        if r or any(o):
                            bad.append((t, l, z, w, n, r[:3], o))

                    chk("mois")
                    pg.click("#jrnInfo button[data-e=trips]")
                    chk("liste")
                    pg.locator("#jShB button[data-i]").first.click()
                    chk("détail")
                    pg.click("#bJClose")
                    pg.click("#segJrn button[data-v=y]")
                    chk("année")
                    pg.click("#bJrnMenu")
                    chk("menu")
                    pg.click("#bJrnMExp")
                    pg.select_option("#jxPer", "dates")
                    chk("export")
                    pg.click("#bJClose")
                    pg.click("#bJrnTot")
                    chk("totaux")
                    c.close()
    ck("textes lisibles et sans débordement (2 thèmes × 2 langues × 3 tailles × 3 largeurs × 7 écrans)", not bad, bad[:5])
    ck("aucune erreur JS", not errs, errs[:3])
    b.close()

import env
import subprocess, time, json, re
from playwright.sync_api import sync_playwright
from traces import *

srv = start()
time.sleep(4)
srv.kill()
srv.wait()


def enc(pts):
    out = ""
    pa = pb = 0
    for a, b in pts:
        for v, pv in ((round(a * 1e6), pa), (round(b * 1e6), pb)):
            d = v - pv
            d = ~(d << 1) if d < 0 else d << 1
            while d >= 0x20:
                out += chr((0x20 | (d & 0x1F)) + 63)
                d >>= 5
            out += chr(d + 63)
        pa, pb = round(a * 1e6), round(b * 1e6)
    return out


R = json.dumps(
    {"trip": {"legs": [{"shape": enc([(44.84, -0.58), (44.85, -0.57), (44.90, -0.55)])}], "summary": {"length": 20.0, "time": 1500}}}
)
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=["--no-proxy-server", "--ignore-certificate-errors"])
        for L in ("fr", "en"):
            srv = start()
            time.sleep(4)
            c = b.new_context(
                viewport={"width": 390, "height": 844},
                device_scale_factor=2,
                locale="fr-FR" if L == "fr" else "en-GB",
                ignore_https_errors=True,
            )
            pg = c.new_page()
            errs = []
            pg.on("pageerror", lambda e: errs.append(str(e)))
            pg.goto("https://127.0.0.2:8443/")
            pg.wait_for_timeout(800)
            pg.fill("#pinIn", "1234")
            pg.click("#bPin")
            pg.wait_for_timeout(5000)
            pg.click("#bMode")
            pg.wait_for_timeout(500)
            n = pg.locator("#shChips button").count()
            srv.kill()
            srv.wait()
            pg.wait_for_timeout(20000)
            ck(L + " : hors ligne", pg.evaluate("document.body.classList.contains('offline')"))
            seen = set()
            good = True
            for i in range(8):
                t = pg.locator("#shChips button").nth(i % n)
                nm = t.inner_text()
                op = t.evaluate("e=>[getComputedStyle(e).opacity,getComputedStyle(e).pointerEvents]")
                good &= op == ["1", "auto"]
                try:
                    t.click(timeout=1500)
                except Exception as e:
                    good = False
                pg.wait_for_timeout(250)
                seen.add(nm)
                good &= nm not in pg.locator("#shChips").inner_text().split("\n")
            ck(L + f" : 8 changements de mode hors ligne ({len(seen)} modes)", good and len(seen) >= 3, (good, seen))
            off = pg.evaluate(
                "[...document.querySelectorAll('#home button')].filter(e=>e.offsetParent&&getComputedStyle(e).pointerEvents==='none').map(e=>e.id)"
            )
            ck(L + " : Performance et état toujours grisés", set(off) == {"bPerf", "bState"}, off)
            pg.screenshot(path=env.W + f"/modes-{L}.png")
            ck(L + " : aucune erreur JS", not errs, errs)
            c.close()
        for L in ("fr", "en"):
            for w in (390, 320):
                pg = b.new_page(viewport={"width": w, "height": 844}, device_scale_factor=2, locale="fr-FR")
                pg.goto(env.PAGE + f"?lang={L}")
                pg.wait_for_timeout(1200)
                lab = pg.evaluate("""()=>{const r=document.getElementById('arrRow');let e=r;while(e&&e!==document.body){e.hidden=false;if(getComputedStyle(e).display==='none')e.style.display='block';e=e.parentElement}
          document.getElementById('arrBox').hidden=false;document.getElementById('arrTxt').textContent='18:42';document.getElementById('arrPct').textContent='54 %';r.scrollIntoView();
          return [r.querySelector('.k').textContent,r.scrollWidth<=r.clientWidth,[...r.querySelectorAll('.k')].map(k=>k.getBoundingClientRect().height)]}""")
                ck(
                    f"{L} {w} px : libellé",
                    lab[0] == ("Arrivée vers (sans circulation)" if L == "fr" else "Arrival around (without traffic)") and lab[1],
                    lab,
                )
                print("    ", lab)
                pg.locator("#arrRow").screenshot(path=env.W + f"/arr-{L}-{w}.png")
                pg.close()
        b.close()
finally:
    srv.kill()

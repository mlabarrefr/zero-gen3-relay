import env
import journaux as jh, subprocess, time, json
from playwright.sync_api import sync_playwright


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)[:300]))


def start():
    return subprocess.Popen(
        ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, cwd=env.ROOT
    )


srv = start()
time.sleep(4)
KEYS = "caches.open('zgr-traces').then(c=>c.keys()).then(k=>k.map(r=>new URL(r.url).pathname.split('/').slice(2).map(Number)).sort((a,b)=>b[0]-a[0]))"
T0 = 1765000000000
try:
    with sync_playwright() as p:
        b = p.chromium.launch(args=["--no-proxy-server", "--ignore-certificate-errors"])
        c = b.new_context(viewport={"width": 390, "height": 844}, device_scale_factor=2, locale="fr-FR", ignore_https_errors=True)
        pg = c.new_page()
        errs = []
        pg.on("pageerror", lambda e: errs.append(str(e)))
        P = lambda q, **o: pg.evaluate(
            "([q,o])=>fetch(q,{method:'POST',headers:{'X-Token':localStorage.getItem('relayToken'),'Content-Type':'application/x-www-form-urlencoded'},body:new URLSearchParams(o)}).then(r=>r.json())",
            [q, o],
        )
        N = lambda: P("/api/x/tcalls")["n"]

        def wait(f, ms=9000):
            t = time.time()
            while time.time() - t < ms / 1000:
                v = pg.evaluate(KEYS)
                if f(v):
                    return v
                pg.wait_for_timeout(250)
            return pg.evaluate(KEYS)

        pg.goto("https://127.0.0.2:8443/")
        pg.wait_for_timeout(800)
        pg.fill("#pinIn", "1234")
        pg.click("#bPin")
        pg.wait_for_timeout(4500)
        ck("guidage en cours : aucune copie", pg.evaluate(KEYS) == [] and N() == 0, (pg.evaluate(KEYS), N()))

        def again():
            pg.reload()
            pg.wait_for_timeout(500)

        P("/api/x/trips", n="3", nav="0")
        again()
        k = wait(lambda v: len(v) == 3)
        ck("3 trajets copiés, sans ouvrir les journaux", [x[0] for x in k] == [T0 + i * 3600000 for i in (2, 1, 0)], k)
        sz = pg.evaluate(
            "caches.open('zgr-traces').then(async c=>{const o=[];for(const r of await c.keys())o.push([+new URL(r.url).pathname.split('/')[3],(await (await c.match(r)).text()).length]);return o})"
        )
        ck("taille notée = taille réelle", all(a == d for a, d in sz), sz)
        n = N()
        pg.wait_for_timeout(7000)
        ck("pas de relecture en boucle", N() == n == 3, (n, N()))
        P("/api/x/trk", n="1000", ms="10000")
        P("/api/x/trips", n="4", nav="0")
        k = wait(lambda v: len(v) == 4)
        ck("nouveau trajet copié seul, relais toujours à portée", len(k) == 4 and N() == 4, (k, N()))
        ck(
            "long trajet : 800 points au plus",
            k[0][1] < 17500
            and pg.evaluate(
                f"caches.open('zgr-traces').then(c=>c.match('/trace/{k[0][0]}/{k[0][1]}')).then(r=>r.json()).then(t=>t.long&&t.pts.length<=801)"
            ),
            k[0],
        )
        P("/api/x/trips", n="2", nav="0")
        k = wait(lambda v: len(v) == 2)
        ck("trajets supprimés : copies effacées", [x[0] for x in k] == [T0 + 3600000, T0], k)
        P("/api/x/trk", n="0", ms="10000")
        n = N()
        P("/api/x/trips", n="3", nav="0")
        pg.wait_for_timeout(9000)
        ck("trace absente du relais : un seul essai, rien gardé", N() == n + 1 and len(pg.evaluate(KEYS)) == 2, (n, N()))
        # limite 2 Mo : 800 points par trajet, 150 trajets
        P("/api/x/trk", n="800", ms="10000")
        P("/api/x/trips", n="150", nav="0")
        prev = -1
        for _ in range(60):
            k = pg.evaluate(KEYS)
            if len(k) == prev and len(k) > 50:
                break
            prev = len(k)
            pg.wait_for_timeout(1500)
        tot = sum(x[1] for x in k)
        ck(
            f"2 Mo au plus ({len(k)} trajets, {tot} octets)",
            2 * 1024 * 1024 - 20000 < tot <= 2 * 1024 * 1024
            and k[0][0] == T0 + 149 * 3600000
            and all(k[i][0] - k[i + 1][0] == 3600000 for i in range(len(k) - 1)),
            (len(k), tot),
        )
        P("/api/x/trips", n="155", nav="0")
        k2 = wait(lambda v: v and v[0][0] == T0 + 154 * 3600000, 12000)
        pg.wait_for_timeout(1500)
        k2 = pg.evaluate(KEYS)
        tot = sum(x[1] for x in k2)
        ck(
            "5 de plus : les plus anciens s’effacent",
            k2[0][0] == T0 + 154 * 3600000 and k2[-1][0] > k[-1][0] and tot <= 2 * 1024 * 1024,
            (k2[0], k2[-1], k[-1], tot),
        )
        P("/api/x/trk", n="1000", ms="10000")
        P("/api/x/trips", n="156", nav="0")
        wait(lambda v: v and v[0][0] == T0 + 155 * 3600000, 12000)
        pg.wait_for_timeout(1500)
        v = pg.evaluate("Object.keys(localStorage).includes('jrnVer')")
        ck("journaux gardés", v)
        srv.kill()
        time.sleep(1)
        pg.reload()
        pg.wait_for_timeout(20000)
        ck("hors ligne", pg.evaluate("document.body.classList.contains('offline')"))

        def openTrip(start):
            jh.goto(pg)
            pg.evaluate("()=>0")
            return start

        pg.click("#tabs button[data-k=jrn]")
        pg.wait_for_timeout(700)
        print(pg.inner_text("#jrnScr")[:400].replace("\n", " / "))
        pg.screenshot(path=env.W + "/jrn.png")
        ck("aucune erreur JS", not errs, errs)
        b.close()
finally:
    srv.kill()

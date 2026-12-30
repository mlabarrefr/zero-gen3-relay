import env
import json, subprocess, time


def ck(n, c, i=""):
    print(("OK   " if c else "ÉCHEC ") + n + ("" if c else " " + str(i)[:300]))


def start():
    return subprocess.Popen(
        ["java", "-Dips=127.0.0.2", "-cp", env.CP, "WebTest"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL, cwd=env.ROOT
    )


KEYS = "caches.open('zgr-traces').then(c=>c.keys()).then(k=>k.map(r=>new URL(r.url).pathname.split('/').slice(2).map(Number)).sort((a,b)=>b[0]-a[0]))"
T0 = 1765000000000

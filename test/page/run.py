"""Lance les tests de la page : python3 test/page/run.py [nom…] (tous par défaut).

Prérequis : ./build.sh déjà lancé, Java, Python avec Playwright et Chromium.
"""

import contextlib
import os
import signal
import subprocess
import sys
import time
from pathlib import Path

import env

HERE = Path(__file__).parent
TOOLS = {"ecrans", "env", "journaux", "run", "traces"}
LIMIT_S = 400


def compile_server():
    """Compile les tests Java, dont le serveur de test WebTest."""
    files = [str(f) for f in Path(env.ROOT, "test").glob("*.java")]
    out = env.W + "/classes"
    Path(out).mkdir(exist_ok=True)
    cmd = ["javac", "-nowarn", "-encoding", "UTF-8", "-cp", env.CP, "-d", out, *files]
    done = subprocess.run(cmd, capture_output=True, text=True, check=False)
    if done.returncode:
        sys.exit(done.stderr)


def run(name):
    """Lance un script ; rend (réussis, échecs, lignes en échec)."""
    Path(env.W, "webtest-access.properties").unlink(missing_ok=True)
    p = subprocess.Popen(
        [sys.executable, str(HERE / f"{name}.py")],
        stdout=subprocess.PIPE,
        stderr=subprocess.STDOUT,
        text=True,
        cwd=env.ROOT,
        start_new_session=True,
    )
    try:
        out = p.communicate(timeout=LIMIT_S)[0]
    except subprocess.TimeoutExpired:
        out = "ÉCHEC durée dépassée"
    finally:
        with contextlib.suppress(ProcessLookupError):
            os.killpg(p.pid, signal.SIGKILL)  # serveur de test et navigateur encore ouverts
    lines = out.split("\n")
    bad = [x for x in lines if "ÉCHEC" in x or "Error" in x or "Traceback" in x]
    good = sum(x.startswith("OK") for x in lines)
    if p.returncode and not bad:
        bad = [f"arrêt anormal ({p.returncode})"]
    return good, bad


def main():
    """Tous les tests, ou ceux nommés ; code de sortie 1 au moindre échec."""
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    names = sys.argv[1:] or sorted(f.stem for f in HERE.glob("*.py") if f.stem not in TOOLS)
    compile_server()
    failed = 0
    for n in names:
        t0 = time.time()
        good, bad = run(n)
        failed += len(bad) or (good == 0)
        print(f"{n} : {good} OK, {len(bad)} échec(s), {time.time() - t0:.0f} s", flush=True)
        for x in bad[:6]:
            print("   " + x[:260], flush=True)
    print("TOUT PASSE" if not failed else f"{failed} ÉCHEC(S)")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    main()

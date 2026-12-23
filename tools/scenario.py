"""
Сценарные проверки в настоящем клиенте.

    python tools/scenario.py -m visual,domain     в фоне: окно свёрнуто, фокус и мышь не трогает
    python tools/scenario.py visual               с обычным окном

Имена сценариев — в client/devtest/ScenarioRunner. Отчёты и снимки: run-scenario/scenario/<имя>/.
Gradle готовит файлы запуска, а игру поднимает этот скрипт: он знает номер процесса и держит его окна
свёрнутыми, через Gradle это невозможно (а его собственный -m — «пробный запуск»).
"""
import argparse
import os
import re
import subprocess
import sys
import threading
import time
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SW_SHOWMINNOACTIVE = 7


def keep_minimized(pid, stop):
    """
    Сворачивать окна игры, как только появились. Просьбы «открыться свёрнутым» в свойствах процесса GLFW
    не слушает, поэтому окна ищутся по номеру процесса: пока игра грузится — часто, дальше раз в секунду.
    """
    import ctypes
    from ctypes import wintypes
    user = ctypes.windll.user32
    started = time.time()
    callback = ctypes.WINFUNCTYPE(wintypes.BOOL, wintypes.HWND, wintypes.LPARAM)

    def visit(hwnd, _):
        owner = wintypes.DWORD()
        user.GetWindowThreadProcessId(hwnd, ctypes.byref(owner))
        if owner.value == pid and user.IsWindowVisible(hwnd) and not user.IsIconic(hwnd):
            user.ShowWindowAsync(hwnd, SW_SHOWMINNOACTIVE)
        return True
    visit = callback(visit)
    while not stop.is_set():
        user.EnumWindows(visit, 0)
        stop.wait(0.03 if time.time() - started < 60 else 1)


def main():
    p = argparse.ArgumentParser(description="Сценарные проверки MoonDark")
    p.add_argument("-m", "--minimized", action="store_true", help="свёрнутое окно, без захвата фокуса и мыши")
    p.add_argument("-D", action="append", default=[], metavar="имя=значение", help="системное свойство игры")
    p.add_argument("scenarios", help="имена через запятую")
    a = p.parse_args()

    gradlew = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    subprocess.run([str(gradlew), "-q", "createScenarioTestLaunchScript", "prepareScenarioTestRun", "classes",
                    f"-Pscenario={a.scenarios}"], cwd=ROOT, check=True)
    line = next(l for l in (ROOT / "build/moddev/runScenarioTest.cmd").read_text("utf-8").splitlines() if "devlaunch" in l)
    # Аргументы из готового .cmd; %%%% — это %% после двойного чтения cmd
    args = [q or w for q, w in re.findall(r'"([^"]*)"|(\S+)', line.replace("%%%%", "%%"))]
    at = args.index("net.neoforged.devlaunch.Main")
    extra = [f"-Dmoondark.minimized={'true' if a.minimized else 'false'}"] + [f"-D{d}" for d in a.D]
    args[at:at] = extra

    kw = {}
    if a.minimized and os.name == "nt":
        si = subprocess.STARTUPINFO()
        si.dwFlags |= subprocess.STARTF_USESHOWWINDOW
        si.wShowWindow = SW_SHOWMINNOACTIVE
        kw["startupinfo"] = si
        kw["creationflags"] = subprocess.BELOW_NORMAL_PRIORITY_CLASS  # не отбирать процессор у работы в других окнах
    run = ROOT / "run-scenario"
    run.mkdir(exist_ok=True)
    with open(run / "scenario-out.log", "wb") as log:
        game = subprocess.Popen(args, cwd=run, stdout=log, stderr=subprocess.STDOUT, **kw)
        stop = threading.Event()
        if a.minimized and os.name == "nt":
            threading.Thread(target=keep_minimized, args=(game.pid, stop), daemon=True).start()
        code = game.wait()
        stop.set()

    failed = code != 0
    for name in a.scenarios.split(","):
        report = run / "scenario" / name.strip() / "report.txt"
        head = report.read_text("utf-8").splitlines() if report.exists() else ["отчёта нет"]
        print(f"{name}: {head[0]}")
        for l in head[1:]:
            if l.startswith("FAIL"):
                print("   ", l)
        failed |= not head[0].startswith("ИТОГ: все")
    sys.exit(1 if failed else 0)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()

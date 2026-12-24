"""
Сценарные проверки в настоящем клиенте.

    python tools/scenario.py -m visual,domain     в фоне: окна на экране нет совсем
    python tools/scenario.py visual               с обычным окном

Имена сценариев — в client/devtest/ScenarioRunner. Отчёты и снимки: run-scenario/scenario/<имя>/.
Gradle готовит файлы запуска, а игру поднимает этот скрипт: с -m — на невидимом рабочем столе Windows,
через Gradle это невозможно (а его собственный -m — «пробный запуск»).
"""
import argparse
import os
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
DESKTOP = "MoonDarkScenario"


def start_hidden(args, cwd, log):
    """
    Игра на отдельном рабочем столе Windows, который никогда не показывается: окно не мелькает, не берёт
    фокус и мышь, но рисуется как обычное. Возвращает функцию «дождаться конца и отдать код выхода».
    Процесс и его окна закрываются вместе с этим скриптом (объект-задание).
    """
    import ctypes
    import msvcrt
    from ctypes import wintypes as w
    k, u = ctypes.WinDLL("kernel32", use_last_error=True), ctypes.WinDLL("user32", use_last_error=True)

    class Startup(ctypes.Structure):
        _fields_ = [("cb", w.DWORD), ("reserved", w.LPWSTR), ("desktop", w.LPWSTR), ("title", w.LPWSTR),
                    ("x", w.DWORD), ("y", w.DWORD), ("xs", w.DWORD), ("ys", w.DWORD), ("xc", w.DWORD), ("yc", w.DWORD),
                    ("fill", w.DWORD), ("flags", w.DWORD), ("show", w.WORD), ("cb2", w.WORD), ("res2", ctypes.c_void_p),
                    ("stdin", w.HANDLE), ("stdout", w.HANDLE), ("stderr", w.HANDLE)]

    class Process(ctypes.Structure):
        _fields_ = [("process", w.HANDLE), ("thread", w.HANDLE), ("pid", w.DWORD), ("tid", w.DWORD)]

    class Limits(ctypes.Structure):  # JOBOBJECT_EXTENDED_LIMIT_INFORMATION; нужен только флаг
        _fields_ = [("t1", ctypes.c_int64), ("t2", ctypes.c_int64), ("flags", w.DWORD), ("a", ctypes.c_size_t),
                    ("b", ctypes.c_size_t), ("c", w.DWORD), ("d", ctypes.c_size_t), ("e", w.DWORD), ("f", w.DWORD),
                    ("io", ctypes.c_uint64 * 6), ("m", ctypes.c_size_t * 4)]

    u.CreateDesktopW.restype = w.HANDLE
    u.CreateDesktopW.argtypes = [w.LPCWSTR, w.LPCWSTR, ctypes.c_void_p, w.DWORD, w.DWORD, ctypes.c_void_p]
    k.CreateJobObjectW.restype = w.HANDLE
    k.SetInformationJobObject.argtypes = [w.HANDLE, ctypes.c_int, ctypes.c_void_p, w.DWORD]
    k.AssignProcessToJobObject.argtypes = [w.HANDLE, w.HANDLE]
    k.ResumeThread.argtypes = [w.HANDLE]
    k.WaitForSingleObject.argtypes = [w.HANDLE, w.DWORD]
    k.GetExitCodeProcess.argtypes = [w.HANDLE, ctypes.POINTER(w.DWORD)]
    desk = u.CreateDesktopW(DESKTOP, None, None, 0, 0x10000000, None)
    if not desk:
        raise ctypes.WinError(ctypes.get_last_error())
    out = msvcrt.get_osfhandle(log.fileno())
    os.set_handle_inheritable(out, True)
    si = Startup()
    si.cb, si.desktop, si.flags = ctypes.sizeof(si), DESKTOP, 0x100  # STARTF_USESTDHANDLES
    si.stdout = si.stderr = out
    pi = Process()
    line = ctypes.create_unicode_buffer(subprocess.list2cmdline(args))
    flags = 0x4 | 0x4000 | 0x08000000  # приостановлен, приоритет ниже обычного, без консоли
    if not k.CreateProcessW(None, line, None, None, True, flags, None, str(cwd), ctypes.byref(si), ctypes.byref(pi)):
        raise ctypes.WinError(ctypes.get_last_error())
    job = k.CreateJobObjectW(None, None)
    lim = Limits()
    lim.flags = 0x2000  # JOB_OBJECT_LIMIT_KILL_ON_JOB_CLOSE
    k.SetInformationJobObject(job, 9, ctypes.byref(lim), ctypes.sizeof(lim))
    k.AssignProcessToJobObject(job, pi.process)
    k.ResumeThread(pi.thread)

    def wait(keep=(desk, job)):
        while k.WaitForSingleObject(pi.process, 500) == 0x102:
            pass
        code = w.DWORD()
        k.GetExitCodeProcess(pi.process, ctypes.byref(code))
        return code.value
    return wait


def main():
    p = argparse.ArgumentParser(description="Сценарные проверки MoonDark")
    p.add_argument("-m", "--minimized", action="store_true", help="без окна на экране")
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

    run = ROOT / "run-scenario"
    run.mkdir(exist_ok=True)
    with open(run / "scenario-out.log", "wb") as log:
        if a.minimized and os.name == "nt":
            code = start_hidden(args, run, log)()
        else:
            code = subprocess.call(args, cwd=run, stdout=log, stderr=subprocess.STDOUT)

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

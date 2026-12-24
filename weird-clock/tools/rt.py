#!/usr/bin/env python3
"""Runs the tests named (as Gradle's --tests patterns) in WC_ROOT, and says what they printed and which failed.
usage: WC_ROOT=.../weird-clock rt.py '*SomeTest' ... [--width=N]"""
import glob, os, subprocess, sys, time
import xml.etree.ElementTree as ET
ROOT = os.environ.get("WC_ROOT", "/home/user/Jeffrey_paradox/weird-clock")
SDK = os.environ.get("ANDROID_HOME", "")
RESULTS = "app/build/test-results/testDebugUnitTest"

def run(tests, width=160, quiet=False, timeout=1500):
    for f in glob.glob(os.path.join(ROOT, RESULTS, "*.xml")): os.remove(f)
    cmd = ["./gradlew", ":app:testDebugUnitTest", "-q", "--continue"]
    for t in tests: cmd += ["--tests", t]
    at = time.time()
    p = subprocess.run(cmd, cwd=ROOT, env=dict(os.environ, ANDROID_HOME=SDK), capture_output=True, text=True, timeout=timeout)
    total = failed = 0; failures = []
    for f in sorted(glob.glob(os.path.join(ROOT, RESULTS, "*.xml"))):
        suite = ET.parse(f).getroot()
        for case in suite.iter("testcase"):
            total += 1
            bad = case.find("failure") if case.find("failure") is not None else case.find("error")
            if bad is not None:
                failed += 1; failures.append((case.get("classname").split(".")[-1], case.get("name"), (bad.get("message") or bad.text or "").splitlines()[0]))
        out = suite.find("system-out")
        if not quiet and out is not None and out.text:
            for line in out.text.splitlines():
                if line.startswith(("MEASURE", "SWITCH", "SHOT")): print("   >", line[:width])
    if not quiet:
        for c, n, m in failures: print("FAIL", c, "::", n, "=>", m[:width])
        if total == 0: print("\n".join(l[:width] for l in (p.stdout + p.stderr).splitlines() if "Picked up" not in l)[-6000:])
        print("total %d failed %d (%d s)" % (total, failed, time.time() - at)); sys.stdout.flush()
    return total, failed, failures, p

if __name__ == "__main__":
    width = 160; tests = []
    for a in sys.argv[1:]:
        if a.startswith("--width="): width = int(a[8:])
        else: tests.append(a)
    run(tests, width)

#!/usr/bin/env python3
"""Break one thing at a time and see whether a test notices.
usage: sabotage.py <spec.json> [first] [last]      (cases[first:last], counted from nought)
spec: {"tests": ["*X", ...], "cases": [{"name", "file", "old", "new"}, ...]}
Each case replaces `old` (which must occur exactly once) with `new` in `file`, runs the tests, and puts the file back.
A case no test fails for is NOT CAUGHT; one that does not build is said to be that, not caught."""
import json, os, sys
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import rt

spec = json.load(open(sys.argv[1], encoding="utf-8")); cases = spec["cases"]
first = int(sys.argv[2]) if len(sys.argv) > 2 else 0
last = int(sys.argv[3]) if len(sys.argv) > 3 else len(cases)
escaped = []
for case in cases[first:last]:
    path = os.path.join(rt.ROOT, case["file"]); original = open(path, encoding="utf-8").read()
    if original.count(case["old"]) != 1:
        print("== %s: the text to break occurs %d times — skipped" % (case["name"], original.count(case["old"])), flush=True); escaped.append(case["name"] + " (skipped)"); continue
    try:
        open(path, "w", encoding="utf-8").write(original.replace(case["old"], case["new"]))
        total, failed, failures, p = rt.run(spec["tests"], quiet=True)
    finally:
        open(path, "w", encoding="utf-8").write(original)
    if total == 0: print("== %s: DOES NOT BUILD %s" % (case["name"], [l for l in (p.stdout + p.stderr).splitlines() if l.startswith("e: ")][:2]), flush=True); escaped.append(case["name"] + " (no build)")
    elif failed == 0: print("== %s: NOT CAUGHT (%d tests)" % (case["name"], total), flush=True); escaped.append(case["name"])
    else:
        print("== %s: %d tests, %d failed" % (case["name"], total, failed), flush=True)
        for c, n, m in failures[:2]: print("     FAIL %s => %s" % (n[:90], m[:110]), flush=True)
print("ESCAPED %d: %s" % (len(escaped), escaped), flush=True)

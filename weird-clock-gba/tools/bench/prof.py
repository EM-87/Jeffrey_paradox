#!/usr/bin/env python3
"""prof.py ELF NAME.prof [TOP [PART]]: in which functions the bench's prof:
found the processor, in % and in frames. The parts take turns at the same
place (gba/parts.c): PART says whose names it is to go by, such as planets."""
import bisect
import subprocess
import sys

elf, prof = sys.argv[1], sys.argv[2]
top = int(sys.argv[3]) if len(sys.argv) > 3 else 22
part = sys.argv[4] if len(sys.argv) > 4 else ""
others = []                                          # the numbers of the other parts' sections
for l in subprocess.run(["arm-none-eabi-readelf", "-SW", elf], capture_output=True, text=True).stdout.splitlines():
    if ".part_" in l and part and ".part_" + part not in l:
        others.append(l.split("]")[1].split()[0])
syms = []
hidden = set()
for l in subprocess.run(["arm-none-eabi-objdump", "-t", elf], capture_output=True, text=True).stdout.splitlines():
    p = l.split()
    if len(p) > 4 and any(o in p for o in others):
        hidden.add((p[0], p[-1]))
for l in subprocess.run(["arm-none-eabi-nm", "-n", elf], capture_output=True, text=True).stdout.splitlines():
    p = l.split()
    if len(p) == 3 and p[1] in "tTwW" and not p[2].startswith("$") and (p[0], p[2]) not in hidden:
        syms.append((int(p[0], 16) & ~1, p[2]))
syms.sort()
starts = [a for a, _ in syms]
total, spent = 0, {}
for l in open(prof):
    a, c = l.split()
    a, c = int(a, 16), int(c)
    total += c
    i = bisect.bisect_right(starts, a - 4) - 1       # the PC reads two instructions on
    n = syms[i][1] if a >= 0x03000000 and i >= 0 else "BIOS"
    spent[n] = spent.get(n, 0) + c
print("total %.2f frames" % (total / 280896))
for n, c in sorted(spent.items(), key=lambda t: -t[1])[:top]:
    print("%6.1f%%  %6.2f fr  %s" % (100 * c / total, c / 280896, n))

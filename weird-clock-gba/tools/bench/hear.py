#!/usr/bin/env python3
"""hear.py FILE.wav [GAP]: what there is in one of the bench's recordings: when
each sound begins (after GAP ms of quiet, 60), how loud it is all along, and
the strongest pitches."""
import sys
import wave

import numpy as np

w = wave.open(sys.argv[1])
r = w.getframerate()
gap = float(sys.argv[2]) if len(sys.argv) > 2 else 60
x = np.frombuffer(w.readframes(w.getnframes()), "<i2").astype(float)
x -= np.median(x)
hot = np.nonzero(np.abs(x) > 0.2 * np.abs(x).max())[0]
if not len(hot) or np.abs(x).max() < 1:
    sys.exit("silence")
begin = hot[np.concatenate([[True], np.diff(hot) > gap * r / 1000])] * 1000 / r
print("begin, ms:", " ".join("%.1f" % v for v in begin[:40]))
print("apart, ms:", " ".join("%.2f" % v for v in np.diff(begin)[:40]))
n = max(1, len(x) // 60)
print("rms every %.0f ms:" % (n * 1000 / r),
      " ".join("%d" % np.sqrt(np.mean(x[i:i + n] ** 2)) for i in range(0, len(x) - n + 1, n)))
s = np.abs(np.fft.rfft(x * np.hanning(len(x))))
f = np.fft.rfftfreq(len(x), 1 / r)
top, left = [], s.copy()
for _ in range(8):
    k = int(np.argmax(left))
    top.append((f[k], 20 * np.log10(left[k] / s.max())))
    left[(f > f[k] - 40) & (f < f[k] + 40)] = 0
print("pitches:", ", ".join("%.0f Hz %.0f dB" % t for t in top))

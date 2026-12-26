#!/bin/sh
# shots.sh ROM OUTDIR — runs the ROM in mGBA on a virtual display and
# photographs each scene, so the mockup can be checked on the emulated
# console without a screen. Each photo is the emulator window at 3x.
#
# Keys are mGBA's defaults: arrows = D-pad, X = A, Z = B, A = L, S = R,
# Return = START, BackSpace = SELECT.
set -e
ROM=$1
OUT=$2
mkdir -p "$OUT"
MGBA=$(command -v mgba || echo /usr/games/mgba)

DISPLAY_NUM=:97
Xvfb $DISPLAY_NUM -screen 0 760x520x24 >/dev/null 2>&1 &
XPID=$!
export DISPLAY=$DISPLAY_NUM
sleep 1
SDL_AUDIODRIVER=dummy "$MGBA" -3 "$ROM" >/dev/null 2>&1 &
MPID=$!
trap 'kill $MPID $XPID 2>/dev/null' EXIT
sleep 3
WIN=$(xdotool search --onlyvisible --name . | head -1)
xdotool windowfocus --sync "$WIN" 2>/dev/null || true

shot() { import -window "$WIN" "$OUT/$1.png"; }
# Each key held for a third of a second: a press shorter than one pass of
# the ROM's loop would be missed, and a slow loop is what is being measured.
key() { for k in "$@"; do xdotool keydown "$k"; sleep 0.35; xdotool keyup "$k"; sleep 0.2; done; }

# Scene 1 at x1, after two seconds of measuring.
sleep 2; shot 1_panel
# Sweep on and x60, to measure the worst case: every hand moving each frame.
key x BackSpace; sleep 2.5; shot 1_panel_x60_barrido
key BackSpace x
for n in 2 3 4 5; do key Right; sleep 2.2; shot "${n}_escena"; done
# The bench (B): what one stroke costs.
key z; sleep 0.3; shot 6_banco
# Every theme on the last scene's dial.
for t in 1 2 3; do key Up; sleep 1.2; shot "5_tema_$t"; done
# L: each colour correction on the clock; R: the chart under each one.
for g in 1 2 3; do key a; sleep 1.2; shot "7_corr_$g"; done
key a; key s; sleep 0.5; shot 8_carta_0
for g in 1 2 3; do key a; sleep 0.8; shot "8_carta_$g"; done
key a s; sleep 1.5; shot 9_vuelta

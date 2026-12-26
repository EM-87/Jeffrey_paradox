#!/bin/sh
# shots.sh ROM OUTDIR — runs the ROM in mGBA on a virtual display and
# photographs it, so the ROM can be checked on the emulated console with no
# screen. Each photo is the emulator window at 3x. mGBA's RTC gives the
# host's time (gba/rtc.c, and the SIIRTC_V note in gba/main.c).
#
# Keys are mGBA's defaults: arrows = D-pad, X = A, Z = B, A = L, S = R,
# Return = START, BackSpace = SELECT.
set -e
ROM=$1
OUT=$2
mkdir -p "$OUT"
MGBA=$(command -v mgba || echo /usr/games/mgba)

# mGBA turns the RTC on only for the cartridges it knows (Pokémon, Boktai)
# or that an override section of its config.ini names, by game code;
# hardware 1 is the RTC.
# NORTC=1 leaves it off, to see the cartridge without one.
CONF=$(mktemp -d)
mkdir -p "$CONF/mgba"
if [ -z "$NORTC" ]; then
    printf '[override.CWCE]\nhardware=1\n' > "$CONF/mgba/config.ini"
fi
export XDG_CONFIG_HOME="$CONF"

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

# The clock card as it comes up, then a second later (the hands moving).
sleep 1; shot 1_reloj
sleep 1.5; shot 2_reloj_mas_tarde
# SELECT: the measurements, on from here.
key BackSpace
# Winding (phase 2): the second hand held forward, then let go, and the
# spring on its way back; then the minute hand (A) and the hour hand (B).
xdotool keydown Up; sleep 2; shot 3_cuerda_segundero
xdotool keyup Up; sleep 0.25; shot 4_muelle
sleep 0.25; shot 5_muelle_mas
sleep 3
xdotool keydown x; xdotool keydown Up; sleep 2; shot 6_cuerda_minutero
xdotool keyup Up; xdotool keyup x; sleep 0.3; shot 7_muelle_minutero
sleep 4
xdotool keydown z; xdotool keydown Down; sleep 2; shot 8_cuerda_horaria
xdotool keyup Down; xdotool keyup z; sleep 0.3; shot 9_muelle_horaria
sleep 8; shot 10_en_reposo
# START: setting the time. Up once, A+up once, right once, then held up.
key Return; sleep 0.6; shot 11_poner_en_hora
key Up; xdotool keydown x; sleep 0.1; key Up; xdotool keyup x; key Right
sleep 0.4; shot 12_movido
xdotool keydown Up; sleep 3; xdotool keyup Up; sleep 0.3; shot 13_mantenido
# START keeps it: the clock card again, on the new time.
key Return; sleep 1.5; shot 14_guardado

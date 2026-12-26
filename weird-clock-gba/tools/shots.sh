#!/bin/sh
# shots.sh ROM OUTDIR — runs the ROM in mGBA on a virtual display and
# photographs it, so the ROM can be checked on the emulated console with no
# screen. Each photo is the emulator window at 3x. mGBA's RTC gives the
# host's time (gba/rtc.c, and the SIIRTC_V note in gba/main.c).
#
# Keys are mGBA's defaults: arrows = D-pad, X = A, Z = B, A = L, S = R,
# Return = START, BackSpace = SELECT.
# SCENE=alarmas runs the alarms' scenario instead of the clock's and the
# chronographs'; SCENE=calendario the calendar's and the reminders';
# SCENE=digital the digital face's mechanisms; SCENE=sol the sundial;
# SCENE=hemi the earth; SCENE=orrery the solar system; SCENE=ajustes the
# settings.
set -e
ROM=$1
OUT=$2
mkdir -p "$OUT"
MGBA=$(command -v mgba || echo /usr/games/mgba)
# A copy of the ROM in a folder of its own: mGBA keeps the save beside it,
# and every run starts with a blank one.
RUN=$(mktemp -d)
cp "$ROM" "$RUN/wc.gba"
ROM=$RUN/wc.gba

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
start() {
    SDL_AUDIODRIVER=dummy "$MGBA" -3 "$ROM" >/dev/null 2>&1 &
    MPID=$!
    sleep 3
    WIN=$(xdotool search --onlyvisible --name . | head -1)
    xdotool windowfocus --sync "$WIN" 2>/dev/null || true
}
trap 'kill $MPID $XPID 2>/dev/null' EXIT
start

shot() { import -window "$WIN" "$OUT/$1.png"; }
# Each key held for a third of a second: a press shorter than one pass of
# the ROM's loop would be missed, and a slow loop is what is being measured.
key() { for k in "$@"; do xdotool keydown "$k"; sleep 0.35; xdotool keyup "$k"; sleep 0.2; done; }
# A short press, under the ROM's repeat delay, n times.
tap() { i=0; while [ $i -lt "$2" ]; do xdotool keydown "$1"; sleep 0.08; xdotool keyup "$1"; sleep 0.08; i=$((i+1)); done; }

if [ "$SCENE" = alarmas ]; then
    sleep 1; shot a1_reloj
    key Right; sleep 0.5; shot a2_sin_alarmas
    # Two alarms, three and four minutes from now. A new one comes at the
    # next whole hour: A+down takes it to this hour, up the minutes.
    H=$(date +%-H); M=$(date +%-M); S=$(date +%-S)
    K=$((M + 3)); [ "$S" -gt 40 ] && K=$((K + 1))
    key s; sleep 0.5; shot a3_nueva
    xdotool keydown x; tap Down 1; xdotool keyup x; tap Up $K
    sleep 0.3; shot a4_puesta
    key Return; sleep 0.5
    key s; xdotool keydown x; tap Down 1; xdotool keyup x; tap Up $((K + 1))
    # The second, once only.
    key s; tap Down 3; sleep 0.3; shot a5_dias
    key Return; sleep 0.5; shot a6_lista
    # Off and on again with the save: the emulator closed and opened.
    sleep 1; kill $MPID; sleep 1; start; sleep 1
    key Right; sleep 0.5; shot a7_guardadas
    key Left; sleep 0.8; shot a8_reloj_con_marcas
    # The first rings: L alone puts it off.
    while [ "$(date +%-M)" -ne $((K % 60)) ]; do sleep 1; done
    sleep 3; shot a9_suena
    key a; sleep 1; shot a10_pospuesta
    # The second: L and R together stop it.
    while [ "$(date +%-M)" -ne $(( (K + 1) % 60 )) ]; do sleep 1; done
    sleep 3; shot a11_suena_otra
    xdotool keydown a keydown s; sleep 0.3; xdotool keyup a keyup s; sleep 1; shot a12_apagada
    # The card: L switches the first off, and L again takes the offer.
    key Right; sleep 0.5; key a; sleep 0.3; shot a13_oferta
    key a; sleep 0.3; shot a14_salta_la_proxima
    # Delete the second: A, L to the last field, A.
    key Down x; sleep 0.4; key a; sleep 0.3; shot a15_borrar
    key x; sleep 0.5; shot a16_borrada
    exit 0
fi

if [ "$SCENE" = digital ]; then
    # The measurements on from the start: each mechanism's cost.
    xdotool keydown BackSpace; sleep 0.2; key Return; xdotool keyup BackSpace; sleep 0.5
    sleep 1; key s; sleep 2.2; shot d1_segmentos
    key Down; sleep 2.2; shot d2_imprenta
    key Down; sleep 1.2
    i=0; while [ $i -lt 6 ]; do shot d3_paletas_$i; sleep 0.13; i=$((i+1)); done
    # The minute turning over, the heaviest change: the measurement just after.
    while [ "$(date +%-S)" -ne 59 ]; do sleep 0.2; done
    sleep 1.4; shot d3_paletas_minuto
    key Down; sleep 1.2
    i=0; while [ $i -lt 6 ]; do shot d4_rodillos_$i; sleep 0.13; i=$((i+1)); done
    key Down; sleep 1.2
    i=0; while [ $i -lt 6 ]; do shot d5_lumitime_$i; sleep 0.13; i=$((i+1)); done
    sleep 2; shot d6_medidas
    # Saved: the emulator again.
    sleep 1; kill $MPID; sleep 1; start; sleep 1.5
    shot d7_guardado
    key a; sleep 1; shot d8_agujas
    exit 0
fi

if [ "$SCENE" = ajustes ]; then
    xdotool keydown BackSpace; sleep 0.2; key Return; xdotool keyup BackSpace; sleep 0.5
    sleep 1; key Return; sleep 1; shot j1_ajustes
    # The theme ivory, the shape an octagon, 24 hours, roman numerals.
    key Down Down Right; sleep 0.8; shot j2_marfil
    key Down Right Right Right; sleep 0.8; shot j3_octogono
    key Right; sleep 0.8; shot j3b_dodecagono
    key Left; sleep 0.5
    key Down Right; sleep 0.8; key Down Right; sleep 0.8; shot j4_24h_romanos
    key z; sleep 1; shot j5_reloj
    # Kept: the emulator again.
    sleep 1; kill $MPID; sleep 1; start; sleep 2
    shot j6_guardado
    # The time, from the settings and back to them; then the alarms wear it.
    key Return; sleep 1; key x; sleep 1; shot j7_poner_en_hora
    key z; sleep 1; shot j8_vuelta
    key z; sleep 1; key Right; sleep 1; shot j9_alarmas
    # And back as it was.
    key Left; sleep 1; key Return; sleep 1
    key Down Down Left; sleep 0.5; key Down Left Left Left; sleep 0.5; key Down Left; sleep 0.5; key Down Left; sleep 0.5
    key z; sleep 1; shot j10_como_antes
    exit 0
fi

if [ "$SCENE" = orrery ]; then
    # The orrery, the fifth face: L once from the hands.
    xdotool keydown BackSpace; sleep 0.2; key Return; xdotool keyup BackSpace; sleep 0.5
    sleep 1; key a; sleep 2.5; shot o1_hoy
    tap Up 3; sleep 1; shot o2_tres_dias
    # Held: faster and faster, the overlay saying what a pass costs.
    xdotool keydown Up; sleep 2; shot o3_dos_segundos; sleep 3; shot o4_cinco_segundos
    xdotool keyup Up; sleep 1; shot o5_parado
    xdotool keydown Down; sleep 4; shot o6_atras; xdotool keyup Down; sleep 1
    key x; sleep 0.4; shot o7a_volviendo; sleep 0.6; shot o7b_volviendo; sleep 2; shot o7_hoy_otra_vez
    key s; sleep 2; shot o8_agujas
    exit 0
fi

if [ "$SCENE" = hemi ]; then
    # The earth, the fourth face: R three times from the hands.
    xdotool keydown BackSpace; sleep 0.2; key Return; xdotool keyup BackSpace; sleep 0.5
    sleep 1; key s; sleep 1.5; key s; sleep 2.5; key s; sleep 2.5; shot h1_norte
    while [ "$(date +%-S)" -ne 59 ]; do sleep 0.2; done
    sleep 0.6
    i=0; while [ $i -lt 5 ]; do shot h1_minuto_$i; sleep 0.5; i=$((i+1)); done
    key x; sleep 2; shot h2_sur
    key x; sleep 2; shot h3_globo
    key Up; sleep 2; shot h4_mcmurdo
    # Saved: the emulator again.
    sleep 1; kill $MPID; sleep 1; start; sleep 2
    shot h5_guardado
    key x Down; sleep 1.5; shot h6_norte
    key s; sleep 1.5; shot h7_agujas
    exit 0
fi

if [ "$SCENE" = sol ]; then
    # The measurements on: the minute's redraw, the Sun in doubles.
    xdotool keydown BackSpace; sleep 0.2; key Return; xdotool keyup BackSpace; sleep 0.5
    sleep 1; key s s; sleep 2; shot s1_madrid
    # The minute turning over, the whole plate again (and at night the
    # nocturnal): its measurement is in one of the seconds after.
    while [ "$(date +%-S)" -ne 59 ]; do sleep 0.2; done
    sleep 0.6
    i=0; while [ $i -lt 5 ]; do shot s1_minuto_$i; sleep 0.5; i=$((i+1)); done
    # Up from the first place is the last: McMurdo, in its summer's sun.
    key Up; sleep 2; shot s2_mcmurdo
    key x; sleep 2; shot s3_azul
    while [ "$(date +%-S)" -ne 59 ]; do sleep 0.2; done
    sleep 1.6; shot s4_minuto
    # Saved: the emulator again.
    sleep 1; kill $MPID; sleep 1; start; sleep 2
    shot s5_guardado
    key x Down; sleep 1.5; shot s6_madrid
    key a a; sleep 1.5; shot s7_agujas
    exit 0
fi

if [ "$SCENE" = calendario ]; then
    sleep 1; key Left; sleep 0.8; shot c1_calendario
    key a; sleep 0.8; shot c2_mes_anterior
    # A: the cursor down onto the days.
    key s; sleep 0.8; key x; sleep 0.8; tap Right 2; tap Down 1; sleep 0.3; shot c3_cursor
    key Return; sleep 0.8; key x; sleep 0.6; shot c4_dia_vacio
    # A reminder two or three minutes ahead. A new one comes at the next
    # whole hour: A+down takes it to this hour, up the minutes.
    M=$(date +%-M); S=$(date +%-S)
    K=$((M + 2)); [ "$S" -gt 40 ] && K=$((K + 1))
    key s; sleep 0.5
    if [ $K -lt 60 ]; then xdotool keydown x; tap Down 1; xdotool keyup x; tap Up $K
    else tap Up $((K - 60)); fi
    K=$((K % 60))
    # Its name: G, B, A on the keyboard.
    key s s; key x; sleep 0.3
    tap Right 6; key x; tap Left 5; key x; tap Left 1; key x
    sleep 0.3; shot c5_teclado
    key Return; sleep 0.4; shot c6_editor
    key Return; sleep 0.6; shot c7_dia
    # Another, later, that only marks the calendar.
    key s; key s s s; key x; sleep 0.3; shot c8_solo_marca
    key Return; sleep 0.6; shot c9_dia_dos
    key z; sleep 0.8; shot c10_calendario_marcado
    # Saved: the emulator again.
    sleep 1; kill $MPID; sleep 1; start; sleep 1
    shot c11_reloj_con_marca
    key Left; sleep 0.8; shot c12_guardado
    key z; sleep 0.5
    while [ "$(date +%-M)" -ne $K ]; do sleep 1; done
    sleep 3; shot c13_suena
    key a; sleep 1; shot c14_apagado
    # It stays on its day once it has rung; deleted from there.
    key Left; sleep 0.8; key x; sleep 0.8; key x; sleep 0.6; shot c15_dia_despues
    key x; sleep 0.4; key a; sleep 0.3; shot c16_borrar
    key x; sleep 0.6; shot c17_borrado
    exit 0
fi

# The clock card as it comes up, then a second later (the hands moving).
sleep 1; shot 1_reloj
sleep 1.5; shot 2_reloj_mas_tarde
# START+SELECT: the measurements, on from here.
xdotool keydown BackSpace; sleep 0.2; key Return; xdotool keyup BackSpace; sleep 0.3
# Winding (phase 2): the second hand held forward, let go, the spring; the
# minute hand (A) and the hour hand (B).
xdotool keydown Up; sleep 2; shot 3_cuerda_segundero
xdotool keyup Up; sleep 0.25; shot 4_muelle
sleep 3
xdotool keydown x; xdotool keydown Up; sleep 2; shot 5_cuerda_minutero
xdotool keyup Up; xdotool keyup x; sleep 4
xdotool keydown z; xdotool keydown Down; sleep 2; shot 6_cuerda_horaria
xdotool keyup Down; xdotool keyup z; sleep 9
# SELECT: the chronographs (phase 3). The stopwatch: R starts it, L laps.
key BackSpace; sleep 0.5; shot 7_cronometro
key s; sleep 1.5; key a; sleep 1.2; key a; sleep 0.8; shot 8_vueltas
# Wound forward more than a turn while it runs: CHEATER, and a lap then is
# a fake one.
xdotool keydown Up; sleep 3.5; key a; xdotool keyup Up; sleep 1.5; shot 9_cheater
# R stops it; the crown (B) takes the fakes and the stamp away.
key s; sleep 0.3; key z; sleep 0.8; shot 10_corona
# Right: the countdown, five minutes. Set to the magnets: up (the second
# hand's), A+up (the minute hand's); R starts it.
key Right; sleep 0.6; shot 11_cuenta_atras
key Up; key Up; xdotool keydown x; sleep 0.1; key Up; xdotool keyup x
sleep 0.3; shot 12_puesta
key s; sleep 2; shot 13_en_marcha
# Left twice: the glass, under the calendar, the same countdown; up turns
# it over.
key Left; sleep 1; key Left; sleep 1.2; shot 14_reloj_de_arena
key Up; sleep 1; shot 15_vuelta
# Back to the countdown: reset, ten seconds, start, and let it run out.
key Right; sleep 1; key Right; sleep 1; key a; sleep 0.3; key Up; key Up; key s; sleep 11.3; shot 16_alarma; shot 16b_alarma; shot 16c_alarma; shot 16d_alarma
key x; sleep 0.8; shot 17_parada
# SELECT: up to the alarms, over the countdown; left, the clock. START:
# setting the time, START keeps it.
key BackSpace; sleep 0.8; shot 17b_alarmas; key Left; sleep 0.8; key Return; sleep 0.6; shot 18_poner_en_hora
key Up; sleep 0.3; key Return; sleep 1.2; shot 19_guardado

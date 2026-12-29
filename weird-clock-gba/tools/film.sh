#!/bin/bash
# film.sh ROM ELF OUT.mp4 [CLIP...]: a minute and a half of the ROM itself,
# as it looks and sounds, gone round with the buttons on the bench: every
# clip, or those named, filmed at the same time and then put together
# (film.py), with the buttons that are held shown under it. SPEAK=en, in
# English, and in New York.
set -e
HERE=$(dirname $0) BUILD=$(dirname $0)/../build
ROM=$1 ELF=$2 OUT=$3; shift 3
WANTED=${*:-.}
# Six hundred megabytes, while it lasts.
RAW=$(mktemp -d)
trap 'rm -r "$RAW"' EXIT
CLIPS=()
if [[ $SPEAK == en ]]; then
    WITH='lang=1 hours12=1 "place=Nueva York"' CITIES='city=Londres city=Tokio city=Madrid city=Sídney' NAME=Work
else
    WITH="" CITIES='"city=Nueva York" city=Tokio city=Londres city=Sídney' NAME=Pan
fi

T() { echo "+$1 10 -$1 $2"; }
# clip NAME WHEN "what is set" [wait]... film: what is done
clip() {
    name=$1 at=$2 set=$3; shift 3
    [[ " $WANTED " == *" $name "* || $WANTED == . ]] || return 0
    CLIPS+=($name)
    ( sav=sav=$RAW/$name.sav
      if [[ $set == new ]]; then sav=; else eval "$BUILD/mksav $RAW/$name.sav hush=0 $WITH $set"; fi
      $BUILD/bench "$ROM" $RAW rtc=$at save=sram $sav "$@" > $RAW/$name.txt || cat $RAW/$name.txt ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.05; done
}
# The first time: which language, and where; the night goes there too.
if [[ $SPEAK == en ]]; then clip o 2026-12-28T19:52:00 new film:o 160 $(T r 50) $(T a 80) $(T R 26) $(T R 40) +d 80 -d 75 $(T a 130)
else clip o 2026-12-28T19:52:00 new film:o 170 $(T a 150) $(T a 130); fi
# Switched on: it sets itself; wound, it springs back; and it strikes two.
clip a 2026-12-29T01:59:53 "tick=1 chimes=1" film:a 140 +u 60 -u 520
# The five mechanisms, the minute falling on the cards.
clip b 2026-12-28T22:14:46 "face=1 flips=1 $CITIES" 480 film:b 60 $(T d 80) $(T d 260) $(T d 100) $(T d 110)
# The sun's shadow, and the official hour's, on a dial made for the place,
# which is another place's when that changes.
clip c 2026-06-21T17:41:50 "face=2" 480 film:c 50 $(T a 80) $(T u 120)
# By night, by the stars; the earth from over both poles and as a globe;
# the Moon, up to a red one, the third eclipse from here; and the planets:
# while it strikes eleven.
clip d 2026-12-28T22:59:48 "face=2 chimes=1 $CITIES" 480 film:d 70 $(T R 110) $(T a 90) $(T a 100) $(T R 60) $(T b 6) $(T b 6) $(T b 480) $(T R 40) +u 130 -u 10 $(T a 110)
# The month, with its moons.
clip e 2026-12-28T22:52:00 "" 480 film:e 20 $(T l 150)
# The stopwatch and its laps, and the glass, turned over.
clip f 2026-12-28T22:52:00 "" 480 film:f 20 $(T s 60) $(T R 80) $(T L 40) $(T L 60) $(T l 50) $(T R 130) $(T u 110)
# A day that breaks before the alarm, and the sum that stops it: worked out
# by looking, once, at what it asks.
ALARM="hush=0 no_rise=1 alarm=0700 dawn=1 mission=1 sound=3 label=$NAME"
RING="+L +R 8 -R -L"
if [[ " $WANTED " == *" g "* || $WANTED == . ]]; then
    eval "$BUILD/mksav $RAW/sum.sav $WITH $ALARM"
    TO_IT="3520 420 250 $RING 80"
    AT=$(arm-none-eabi-nm "$ELF" | awk '/ sum$/{print $1}')
    ANSWER=$("$BUILD/bench" "$ROM" $RAW rtc=2026-12-29T06:58:52 save=sram sav=$RAW/sum.sav $TO_IT peek:$(printf %x $((0x$AT + 32))) | tail -1)
    KEY=4 TYPED=""
    for ((i = 0; i < ${#ANSWER}; i++)); do
        n=${ANSWER:i:1} to=$((n ? n - 1 : 10))
        while ((KEY / 3 < to / 3)); do TYPED+=" +d 5 -d 7"; KEY=$((KEY + 3)); done
        while ((KEY / 3 > to / 3)); do TYPED+=" +u 5 -u 7"; KEY=$((KEY - 3)); done
        while ((KEY % 3 < to % 3)); do TYPED+=" +r 5 -r 7"; KEY=$((KEY + 1)); done
        while ((KEY % 3 > to % 3)); do TYPED+=" +l 5 -l 7"; KEY=$((KEY - 1)); done
        TYPED+=" +a 6 -a 14"
    done
    clip g 2026-12-29T06:58:52 "$ALARM" 3520 film:g 420 250 $RING 80 $TYPED 10 $(T t 150)
fi
# The last three strokes of the year.
clip h 2026-12-31T23:59:42 "" 2690 film:h 750
wait
python3 $HERE/film.py "$OUT" $RAW "${CLIPS[@]}"

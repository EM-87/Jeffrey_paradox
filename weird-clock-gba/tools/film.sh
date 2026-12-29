#!/bin/bash
# film.sh ROM ELF OUT.mp4 [CLIP...]: a couple of minutes of the ROM itself,
# as it looks and sounds, gone round with the buttons on the bench: every
# clip, or those named, filmed at the same time and then put together
# (film.py), with the buttons that are held shown under it. SPEAK=en, in
# English, and in New York.
set -e
HERE=$(dirname $0) BUILD=$(dirname $0)/../build
ROM=$1 ELF=$2 OUT=$3; shift 3
WANTED=${*:-.}
# A thousand megabytes, while it lasts.
RAW=$(mktemp -d)
trap 'rm -r "$RAW"' EXIT
CLIPS=()
if [[ $SPEAK == en ]]; then
    WITH='lang=1 hours12=1 "place=Nueva York"' CITIES='city=Londres city=Tokio city=Madrid city=Sídney' NAME=Work
    RINGS="alarm=0700 label=Work days=62 dawn=4 mission=2 alarm=0930 label=No_rush days=65 rem=202612302000 label=Dinner_with_Ana"
    NOTE="label=Ring_Ana,_it_is_her_birthday" DUSK=2026-06-21T18:20:00 SUNRISE=2026-12-29T07:19:50
else
    WITH="" CITIES='"city=Nueva York" city=Tokio city=Londres city=Sídney' NAME=Pan
    RINGS="alarm=0700 label=Trabajo days=62 dawn=4 mission=2 alarm=0930 label=Sin_prisa days=65 rem=202612302000 label=Cena_en_casa_de_Ana"
    NOTE="label=Llamar_a_Ana,_que_es_su_cumpleaños" DUSK=2026-06-21T19:30:00 SUNRISE=2026-12-29T08:36:50
fi

T() { echo "+$1 10 -$1 $2"; }
# clip NAME WHEN "what is set" [wait]... film: what is done
clip() {
    name=$1 at=$2 set=$3; shift 3
    [[ " $WANTED " == *" $name "* || $WANTED == . ]] || return 0
    CLIPS+=($name)
    ( sav=sav=$RAW/$name.sav
      if [[ $set == new ]]; then sav=; else eval "$BUILD/mksav $RAW/$name.sav hush=0 look=1 $WITH $set"; fi
      $BUILD/bench "$ROM" $RAW rtc=$at save=sram $sav "$@" > $RAW/$name.txt || cat $RAW/$name.txt ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.05; done
}
# The first time: which language, and where; the night goes there too.
if [[ $SPEAK == en ]]; then clip first 2026-12-28T19:52:00 new film:first 160 $(T r 50) $(T a 80) $(T R 26) $(T R 40) +d 80 -d 75 $(T a 130)
else clip first 2026-12-28T19:52:00 new film:first 170 $(T a 150) $(T a 130); fi
# Switched on: it sets itself; wound, it springs back; and it strikes two.
clip hands 2026-12-29T01:59:53 "tick=1 chimes=1" film:hands 140 +u 60 -u 520
# It stands aside for the day, and for the time; and on to the alarms.
clip aside 2026-12-28T22:14:00 "$CITIES $RINGS" 480 film:aside 30 $(T l 120) $(T r 60) $(T r 120) $(T r 70) $(T d 25) $(T a 60)
# The four mechanisms, their colours and their type, the minute falling on
# the cards.
clip digits 2026-12-28T22:14:46 "face=1 digital_style=0 flips=1 $CITIES" 480 film:digits 40 $(T a 40) $(T a 40) $(T d 50) $(T b 40) $(T d 150) $(T a 45) $(T d 110)
# By day, on light stone: the official hour's shadow; and the day run on,
# until the stars come up on the plate, and back.
clip sundial $DUSK "face=2 look=2" 480 film:sundial 40 $(T a 70) +u 105 -u 130
# The earth, come round to where you are; from the side, and turned by hand;
# and from over the pole.
clip earth 2026-12-28T17:30:00 "face=2 hemi_view=3 $CITIES" 480 film:earth 10 $(T R 110) $(T a 60) +a 4 +r 70 -r -a 90 $(T a 100)
# The Moon, up to a red one, the third eclipse from here.
clip moon 2026-12-28T22:54:00 "face=5" 480 film:moon 40 $(T b 6) $(T b 6) $(T b 470)
# The month as the hands have it, the sundial, and the Moon.
clip month 2026-12-28T22:52:00 "$RINGS" 480 film:month 20 $(T l 6) $(T l 100)
clip latin 2026-06-21T12:52:00 "face=2 look=2 note=20260625" 480 film:latin 20 $(T l 6) $(T l 100)
clip moons 2026-12-28T22:52:00 "face=5 $RINGS" 480 film:moons 20 $(T l 6) $(T l 100) $(T d 90)
# A note, on its day.
clip note 2026-12-28T22:14:20 "note=20261228 $NOTE repeat=3" 60 film:note 170 $(T a 80)
# The stopwatch and its laps; that of the faces with no hands; and the
# glass, turned over.
clip laps 2026-12-28T22:52:00 "" 480 film:laps 20 $(T s 60) $(T a 80) $(T b 40) $(T b 60)
clip charts 2026-12-28T22:52:00 "face=1" 480 film:charts 20 $(T s 50) $(T a 70) $(T b 40) $(T b 60)
clip glass 2026-12-28T22:52:00 "face=2" 480 film:glass 10 $(T s 50) $(T a 120) $(T u 110)
# The day that breaks before an alarm, as its editor shows it: ten minutes in
# as many seconds. And one that rings, and the sum that stops it: worked out by
# looking, once, at what it asks.
DOWN="$(T d 12)"
clip dawn 2026-12-28T22:14:20 "alarm=0700 days=62 label=$NAME dawn=4" 400 $(T r 6) $(T r 200) $(T s 60) $DOWN $DOWN $DOWN $DOWN $DOWN $DOWN \
    film:dawn 30 $(T a 570)
ALARM="no_rise=1 alarm=0700 dawn=1 mission=1 sound=3 label=$NAME"
RING="+L +R 8 -R -L"
if [[ " $WANTED " == *" ring "* || $WANTED == . ]]; then
    eval "$BUILD/mksav $RAW/sum.sav hush=0 look=1 $WITH $ALARM"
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
    clip ring 2026-12-29T06:58:52 "$ALARM" 3870 film:ring 70 250 $RING 80 $TYPED 10 $(T t 150)
fi
# And the sun is up: from the dark look to the light one.
clip sunrise $SUNRISE "look=0 $CITIES" 545 film:sunrise 150
# The planets, which sing as they are wound and slow down when let go of; the
# six in tune, after a long way to it.
clip planets 2026-12-28T22:14:20 "face=4" 480 film:planets 30 +u 110 -u 100
clip chord 2026-12-28T22:14:20 "face=4" 480 $(T b 420) film:chord 560
# All the time there is: the dinosaurs' last day; and from the Sun's own, on
# to when there is nothing, and to the beginning again.
clip dinosaurs 2026-12-28T22:14:20 "face=4 song=1" 480 +d 1010 -d 130 film:dinosaurs 20 $(T d 330)
clip round 2026-12-28T22:14:20 "face=4 song=1" 480 +u 770 film:round 380 -u 240
wait
python3 $HERE/film.py "$OUT" $RAW "${CLIPS[@]}"

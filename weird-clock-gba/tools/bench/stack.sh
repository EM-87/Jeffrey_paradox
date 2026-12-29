#!/bin/bash
# stack.sh ROM ELF [SAV]: how deep the stacks get on a walk round every card,
# a face at a time, with a minute that strikes on the way, an alarm with its
# dawn and its sum, and a year's end; with SAV, by those settings.
set -e
T() { echo "+$1 10 -$1 $2"; }
sym() { arm-none-eabi-nm "$ELF" | awk "/ $1\$/{print \$1}"; }
O=$(mktemp -d)
trap 'rm -r "$O"' EXIT
ROM=$1 ELF=$2 SAV=$3 BUILD=$(dirname $0)/../../build
B=$(sym __bss_end) TOP=$(sym __sp_usr)
# walk NAME SAVE'S-SETTINGS TIME KEY...
walk() {
    name=$1 at=$3 sav=$SAV
    [[ -n $sav ]] || { sav=$O/$name.sav; [[ $2 == new ]] || $BUILD/mksav $sav $2; }
    [[ $2 == new ]] && sav=
    shift 3
    ( printf '%-9s %s\n' "$name" "$($BUILD/bench "$ROM" $O rtc=$at save=sram ${sav:+sav=$sav} top:$TOP 5 irq+ paint:$B "$@" depth:$B irq? | tr '\n' ' ')" ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.05; done
}
D="$(T d 12)" U="$(T u 12)" M="$(T r 12)" SOON=2026-12-26T22:59:30
# From any face: its calendar, on the pages and the days, with one opened and
# a note begun, written and kept; and back. Those that stand aside, first to
# one side and to the other, with something of theirs going on and asked what
# the buttons do.
MOVES="+u 40 -u 100 $(T b 100)"
SIDES="$(T l 100) $MOVES $(T r 60) $(T r 100) $MOVES $(T l 60) $(T l 100)"
CAL="$(T l 90) $(T d 60) $(T u 60) $(T a 40) $(T r 40) $(T d 40) $(T L 60) $(T s 60) $(T a 60) $(T t 60) $(T a 40) $(T a 20) $(T t 40) $(T t 60) $(T b 60) $(T b 40) $(T b 90)"
# And its watch: gone, with a lap, wound; and the countdown.
SW="$(T s 90) $(T a 60) $(T b 40) +u 60 -u 60 $(T a 40) $(T b 60) $(T r 90) $(T u 20) $(T a 60) $(T a 30) $(T b 40) $(T l 90) $(T s 90)"
walk hands "face=0" $SOON 400 +u 60 -u 60 +b +u 40 -u -b 60 $SIDES $CAL $SW
walk alarms "face=0 aside=2" $SOON 400 $(T r 90) $(T t 60) $D $D $D $D $(T a 60) $(T a 20) $(T t 60) $D $(T r 60) $(T t 60) $(T a 40) $(T s 60) $(T b 60) $(T b 90)
walk settings "face=0" $SOON 400 $(T t 90) $(T R 40) $(T r 60) $D $M $(T R 40) $(T r 40) $(T R 40) $D $M $(T R 40) $(T R 40) $D $(T a 90) $(T R 40) $(T u 40) $(T b 60) $(T s 90) $(T b 60) $(T b 90)
walk cities "face=0 city=Tokio city=Lima" 2026-06-21T14:14:00 400 $SIDES $CAL $(T R 200) $(T R 200) $(T R 200) $(T a 200)
walk digits "face=1 digital_style=1" $SOON 400 $(T d 200) $(T d 200) $CAL $SW
walk sundial "face=2" 2026-06-21T17:42:00 400 $(T a 200) +u 200 -u 200 +a $(T u 10) -a 200 $(T b 200) $SIDES $CAL $(T s 90) $(T a 200) +u 30 -u 60 $(T s 90)
walk night "face=2" $SOON 400 +d 200 -d 200 +a $(T u 10) -a 200 $(T b 200) $(T s 90) $(T s 90)
walk earth "face=3 city=Tokio city=Lima" 2026-06-21T17:42:00 400 $(T a 200) $(T a 200) $(T u 200) $(T b 200) $SIDES $CAL $SW
walk globe "face=3 hemi_view=2 city=Tokio city=Lima" 2026-06-21T17:41:30 400 +a +r 60 -r +u 40 -u -a 200 $(T a 200) $(T b 200) +a +l 60 -l +d 30 -d -a 900
walk moon "face=5" $SOON 400 +u 90 -u 60 $(T a 300) $(T b 400) $SIDES $CAL $SW
walk eclipse "face=5" 2028-12-31T16:20:00 400 $(T b 400) $SIDES $CAL
walk planets "face=4" $SOON 400 +u 200 -u 60 $(T a 400) $CAL $SW
# All the time there is, both ways, at a stop of each kind; and home.
walk past "face=4" $SOON 400 +d 1040 -d 400 $(T d 300) $(T d 300) $(T b 300) +d 400 -d 400 $(T d 300) $(T a 300)
walk future "face=4" $SOON 400 +u 560 -u 400 $(T u 300) $(T u 300) $(T b 300) +u 300 -u 400 $(T u 300) $(T l 100) $(T b 100)
walk dawn "face=0" 2026-12-26T22:57:20 400 $(T r 6) $(T r 100) $(T t 60) $D $D $D $D $D $D $M $(T a 700) $D $D $D $M $M $(T a 100) $(T a 12) $(T l 12) $(T a 12) $(T t 80) \
    $(T b 100) $(T t 60) $(T l 100) 7800 +L +R 8 -R -L 100 $(T a 60) $(T b 100) $(T L 150)
walk runs-out "face=1" 2026-12-26T22:14:00 300 $(T s 60) $(T r 60) $D $D $D $D $(T a 3700) $(T a 100) $(T s 90)
walk year-end "face=0" 2026-12-31T23:59:42 100 3600 $(T R 200) $(T R 200) $(T R 200) $(T R 200)
walk first new $SOON 260 $(T a 100) $(T r 60) $(T R 60) $(T a 500) $(T r 100)
wait

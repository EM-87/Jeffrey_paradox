#!/bin/bash
# wakes.sh ROM: asleep, with each kind of cartridge, whether it is up in time
# for what rings and for the day that breaks before it, and whether it is
# heard; and the two nights that the clocks are changed. Of all this program
# does, what a bedside clock cannot get wrong.
ROM=$1
B=$(dirname $0)/../../build
O=$(mktemp -d)
n=0
T() { echo "+$1 10 -$1 $2"; }
# A new alarm, for the next hour, with a day of a minute before it or a sum
# to stop it; and to sleep, from the clock.
NEW="400 $(T r 200) $(T R 60)" TO="$(T R 12)" KEEP="$(T t 60) $(T l 100)"
DAWN="$TO $TO $TO $TO $(T u 12)" SUM="$TO $TO $TO $TO $TO $TO $TO $(T u 12)"
SLEEP="$(T t 150) $(T s 150) $(T a 30)"
BOTH="+L +R 8 -R -L"
# what: the name, the clock when it is put on, what is to be said, the wire,
# and what is done; night, with what was set (mksav) before what is done.
run() {
    n=$((n + 1))
    ( got=$($B/bench "$ROM" $O rtc=$at save=sram wire=$wire "$@" | grep -E "^((never )?(lit|heard)|clock)" | tr '\n' ',')
      ok=yes; [[ $got =~ ^$want$ ]] || ok=NO
      printf "%-38s %-3s %s\n" "$name" $ok "$got" > $O/$(printf %02d $n) ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
}
what() { name=$1 at=2026-12-27T$2 want=$3 wire=$4; shift 4; run "$@"; }
night() {
    name=$1 at=$2 want=$3 wire=$4; local sav=$O/set$n.sav set=$5; shift 5
    $B/mksav $sav $set || exit 1
    run sav=$sav 200 $SLEEP "$@"
}
for w in alarm minutes; do
    what "$w: at its time" 02:10:00 "lit at 03:00:0[0-2],heard at 03:00:0[0-2]," $w $NEW $KEEP $SLEEP lit:9000 heard:300
    what "$w: the day before it" 02:10:00 "lit at 02:59:0[0-4],heard at 03:00:0[0-2]," $w $NEW $DAWN $KEEP $SLEEP lit:9000 heard:5000
    what "$w: put off, and again" 02:10:00 "heard at 03:00:0[0-2],lit at 03:05:0[0-9],heard at 03:05:[01][0-9]," $w $NEW $KEEP $SLEEP heard:9000 60 $(T L 120) lit:9000 heard:300
    what "$w: its sum undone" 02:10:00 "heard at 03:00:0[0-2],lit at 03:08:0[0-9],heard at 03:08:[01][0-9]," $w $NEW $SUM $KEEP $SLEEP heard:9000 11000 lit:9000 heard:300
    what "$w: the day after" 02:10:00 "heard at 03:00:0[0-2],lit at 03:00:0[0-9],heard at 03:00:[01][0-9]," $w $NEW $KEEP $SLEEP heard:9000 60 $BOTH 200 $SLEEP lit:9000 heard:300
    # Half past two is not there: it is half past three. Three is, and at once. Half past two twice: once.
    night "$w: in the hour that is skipped" 2026-03-29T01:50:00 "lit at 03:30:0[0-2],heard at 03:30:0[0-2],clock 2026-03-29 .*, 240. s on," $w "alarm=0230" lit:9000 heard:300 clock
    night "$w: just after it" 2026-03-29T01:50:00 "heard at 0[23]:00:0[0-2],clock 2026-03-29 .*, 60. s on," $w "alarm=0300" heard:9000 clock
    night "$w: in the one that comes twice" 2026-10-25T01:50:00 "heard at 02:30:0[0-2],clock 2026-10-25 .*, 240. s on,heard at 02:30:0[0-2],clock 2026-10-26 .*, 9240. s on," $w "alarm=0230" heard:9000 clock 60 $BOTH 200 $SLEEP heard:9000 clock
    night "$w: only on Tuesdays" 2026-12-27T02:10:00 "heard at 03:00:0[0-2],clock 2026-12-29 .*," $w "alarm=0300 days=4 face=5" heard:9000 clock
    night "$w: and a reminder with it" 2026-12-27T02:10:00 "heard at 03:00:0[0-2],never heard, by .*,heard at 03:00:.*," $w "alarm=0300 rem=202612270300" heard:9000 60 $BOTH 8 heard:12 heard:300
done
what "without a wire, in the dark" 02:58:10 "lit at 03:00:0[0-2],heard at 03:00:0[0-2]," none $NEW $KEEP $SLEEP lit:9000 heard:300
what "without it, the day before" 02:58:10 "lit at 02:59:[0-4][0-9],heard at 03:00:0[0-2]," none $NEW $DAWN $KEEP $SLEEP lit:9000 heard:5000
wait
cat $O/[0-9]*
! grep -q " NO " $O/[0-9]*

#!/bin/bash
# wakes.sh ROM: asleep, with each kind of cartridge, whether it is up in time
# for what rings and for the day that breaks before it, and whether it is
# heard. Of all this program does, what a bedside clock cannot get wrong.
ROM=$1
B=$(dirname $0)/../../build/bench
O=$(mktemp -d)
n=0
T() { echo "+$1 10 -$1 $2"; }
# A new alarm, for the next hour, with a day of a minute before it or a sum
# to stop it; and to sleep, from the clock.
NEW="400 $(T r 200) $(T R 60)" TO="$(T R 12)" KEEP="$(T t 60) $(T l 100)"
DAWN="$TO $TO $TO $TO $(T u 12)" SUM="$TO $TO $TO $TO $TO $TO $TO $(T u 12)"
SLEEP="$(T t 150) $(T s 150) $(T a 30)"
BOTH="+L +R 8 -R -L"
# what: the name, the clock when it is put on, what is to be said, and what is done.
what() {
    name=$1 at=$2 want=$3 wire=$4; shift 4; n=$((n + 1))
    ( got=$($B "$ROM" $O rtc=2026-12-27T$at save=sram wire=$wire "$@" | grep -E "^(never )?(lit|heard)" | tr '\n' ',')
      ok=yes; [[ $got =~ ^$want$ ]] || ok=NO
      printf "%-34s %-3s %s\n" "$name" $ok "$got" > $O/$(printf %02d $n) ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
}
for w in alarm minutes; do
    what "$w: at its time" 02:10:00 "lit at 03:00:0[0-2],heard at 03:00:0[0-2]," $w $NEW $KEEP $SLEEP lit:9000 heard:300
    what "$w: the day before it" 02:10:00 "lit at 02:59:0[0-4],heard at 03:00:0[0-2]," $w $NEW $DAWN $KEEP $SLEEP lit:9000 heard:5000
    what "$w: put off, and again" 02:10:00 "heard at 03:00:0[0-2],lit at 03:05:0[0-9],heard at 03:05:[01][0-9]," $w $NEW $KEEP $SLEEP heard:9000 60 $(T L 120) lit:9000 heard:300
    what "$w: its sum undone" 02:10:00 "heard at 03:00:0[0-2],lit at 03:08:0[0-9],heard at 03:08:[01][0-9]," $w $NEW $SUM $KEEP $SLEEP heard:9000 11000 lit:9000 heard:300
    what "$w: the day after" 02:10:00 "heard at 03:00:0[0-2],lit at 03:00:0[0-9],heard at 03:00:[01][0-9]," $w $NEW $KEEP $SLEEP heard:9000 60 $BOTH 200 $SLEEP lit:9000 heard:300
done
what "without a wire, in the dark" 02:58:10 "lit at 03:00:0[0-2],heard at 03:00:0[0-2]," none $NEW $KEEP $SLEEP lit:9000 heard:300
what "without it, the day before" 02:58:10 "lit at 02:59:[0-4][0-9],heard at 03:00:0[0-2]," none $NEW $DAWN $KEEP $SLEEP lit:9000 heard:5000
wait
cat $O/[0-9]*
! grep -q " NO " $O/[0-9]*

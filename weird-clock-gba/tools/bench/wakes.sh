#!/bin/bash
# wakes.sh ROM: asleep, with each kind of cartridge, whether it is up in time
# for what rings and for the day that breaks before it, whether it is heard,
# and for how long it is awake; the same for the hours it strikes; the two nights that the clocks are changed; and, awake, things that
# ring one on top of another. Of all this program does, what a bedside clock
# cannot get wrong.
ROM=$1
B=$(dirname $0)/../../build
O=$(mktemp -d)
trap 'rm -r "$O"' EXIT
n=0
T() { echo "+$1 10 -$1 $2"; }
# A new alarm, for the next hour, with a day of a minute before it or a sum
# to stop it; and to sleep, from the clock. The first press only moves it to
# one side.
NEW="400 $(T r 6) $(T r 200) $(T t 60)" TO="$(T d 12)" KEEP="$(T t 60) $(T l 100)"
DAWN="$TO $TO $TO $TO $TO $TO $(T r 12)" SUM="$TO $TO $TO $TO $TO $TO $TO $TO $TO $(T r 12)"
SLEEP="$(T t 150) $(T s 150) $(T a 30)" DARK="$(T t 150) $(T s 150) $(T r 20) $(T a 30)"
# Nothing else is to be heard.
QUIET="tick=0 beep=0 flips=0"
BOTH="+L +R 8 -R -L"
# what: the name, the clock when it is put on, what is to be said, the wire,
# and what is done; with, with what was set (mksav) before what is done; and
# night, asleep as well.
run() {
    n=$((n + 1))
    ( got=$($B/bench "$ROM" $O rtc=$at save=sram wire=$wire "$@" | grep -E "^((never )?(lit|heard)|clock|awake)" | tr '\n' ',')
      ok=yes; [[ $got =~ ^$want$ ]] || ok=NO
      printf "%-38s %-3s %s\n" "$name" $ok "$got" > $O/$(printf %02d $n) ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
}
$B/mksav $O/none.sav $QUIET
what() { name=$1 at=2026-12-27T$2 want=$3 wire=$4; shift 4; run sav=$O/none.sav "$@"; }
with() {
    name=$1 at=$2 want=$3 wire=$4; local sav=$O/set$n.sav set=$5; shift 5
    $B/mksav $sav $QUIET $set || exit 1
    run sav=$sav 200 "$@"
}
night() { local a=("${@:1:5}"); shift 5; with "${a[@]}" $SLEEP "$@"; }
for w in alarm minutes; do
    what "$w: at its time" 02:10:00 "lit at 03:00:0[0-2],heard at 03:00:0[0-2]," $w $NEW $KEEP $SLEEP lit:9000 heard:300
    what "$w: the day before it" 02:10:00 "lit at 02:59:0[0-4],heard at 03:00:0[0-2]," $w $NEW $DAWN $KEEP $SLEEP lit:9000 heard:5000
    what "$w: put off, and again" 02:10:00 "heard at 03:00:0[0-2],lit at 03:05:0[0-9],heard at 03:05:[01][0-9]," $w $NEW $KEEP $SLEEP heard:9000 60 $(T a 120) lit:9000 heard:300
    what "$w: its sum undone" 02:10:00 "heard at 03:00:0[0-2],lit at 03:08:0[0-9],heard at 03:08:[01][0-9]," $w $NEW $SUM $KEEP $SLEEP heard:9000 11000 lit:9000 heard:300
    what "$w: the day after" 02:10:00 "heard at 03:00:0[0-2],lit at 03:00:0[0-9],heard at 03:00:[01][0-9]," $w $NEW $KEEP $SLEEP heard:9000 60 $BOTH 200 $SLEEP lit:9000 heard:300
    # Half past two is not there: it is half past three. Three is, and at once. Half past two twice: once.
    night "$w: in the hour that is skipped" 2026-03-29T01:50:00 "lit at 03:30:0[0-2],heard at 03:30:0[0-2],clock 2026-03-29 .*, 240. s on," $w "alarm=0230" lit:9000 heard:300 clock
    night "$w: just after it" 2026-03-29T01:50:00 "heard at 0[23]:00:0[0-2],clock 2026-03-29 .*, 60. s on," $w "alarm=0300" heard:9000 clock
    night "$w: in the one that comes twice" 2026-10-25T01:50:00 "heard at 02:30:0[0-2],clock 2026-10-25 .*, 240. s on,heard at 02:30:0[0-2],clock 2026-10-26 .*, 9240. s on," $w "alarm=0230" heard:9000 clock 60 $BOTH 200 $SLEEP heard:9000 clock
    night "$w: only on Tuesdays" 2026-12-27T02:10:00 "heard at 03:00:0[0-2],clock 2026-12-29 .*," $w "alarm=0300 days=4 face=5" heard:9000 clock
    # The hours, struck asleep: up a minute before each, and stopped again once
    # it is over; not at night, if they are not to be heard then; and to save
    # the battery, never.
    night "$w: the hours it strikes" 2026-12-27T15:10:00 "awake . s,heard at 16:00:0[0-2],awake [3-6]. s,heard at 17:00:0[0-2],awake [3-6]. s," $w "chimes=1" awake heard:9000 awake 1200 heard:9000 awake
    night "$w: none until it is day" 2026-12-27T21:40:00 "awake . s,heard at 07:00:0[0-2],awake [3-6]. s," $w "chimes=1 hush=2" awake heard:9000 awake
    night "$w: none to save the battery" 2026-12-27T15:10:00 "awake 14 s,never heard, by .*,heard at 08:00:0[0-2],awake [3-6]. s," $w "chimes=3 saver=1 alarm=0800" 300 awake heard:12 heard:9000 awake
    # A note that has an hour, which is put away as soon as it is seen, and rings all the same.
    with "$w: and a note with it" 2026-12-27T02:10:00 "heard at 03:00:0[0-2],never heard, by .*,heard at 03:00:.*," $w "alarm=0300 rem=202612270300" 200 $(T a 100) $SLEEP heard:9000 60 $BOTH 8 heard:12 heard:300
done
# Two a minute apart, and the first left to ring for two; both put off; and one
# put off that began while the countdown was sounding.
with "one while another rings" 2026-12-27T06:59:40 "heard at 07:00:0[0-2],heard at 07:02:1.," none "alarm=0700 alarm=0701" heard:3000 7800 $BOTH 60 heard:600
with "two put off" 2026-12-27T06:59:40 "heard at 07:00:0[0-2],heard at 07:04:0[0-2],heard at 07:05:0[0-3],heard at 07:09:0[0-3]," none "alarm=0700 alarm=0704" \
    heard:3000 $(T a 60) heard:20000 $(T a 60) heard:20000 $BOTH 60 heard:20000
with "put off over the countdown" 2026-12-27T06:54:30 "heard at 06:59:4.,heard at 07:05:[01].," none "alarm=0700" 300 $(T s 200) $(T r 200) $(T a 60) heard:20000 1500 $(T a 60) heard:20000
what "without a wire, in the dark" 02:58:10 "lit at 03:00:0[0-2],heard at 03:00:0[0-2]," none $NEW $KEEP $DARK lit:9000 heard:300
what "without it, the day before" 02:58:10 "lit at 02:59:[0-4][0-9],heard at 03:00:0[0-2]," none $NEW $DAWN $KEEP $DARK lit:9000 heard:5000
# Asleep it was told, and it does not know how to call: until a button does.
what "without it, asleep" 02:10:00 "lit at 08:0[0-9]:..,clock 2026-12-27 .*, 2.... s on,awake [2-4]. s," none $NEW $KEEP tap:21000,r $SLEEP lit:9000 clock awake
# By itself, only dark: it is not to be lost.
with "without it, by itself" 2026-12-27T06:50:00 "never lit, by .*,lit at 07:00:0[0-2],heard at 07:00:0[0-2]," none "nap=1 alarm=0700" 6000 lit:60 lit:40000 heard:300
# In the dark the hours strike all the same.
with "without it, the hours" 2026-12-27T15:57:00 "never lit, by .*,heard at 16:00:0[0-2],never lit, by .*," none "chimes=1" $DARK lit:200 heard:20000 lit:60
wait
cat $O/[0-9][0-9]
echo "yes: $(cat $O/[0-9][0-9] | grep -c " yes "), no: $(cat $O/[0-9][0-9] | grep -c " NO ")"
! grep -q " NO " $O/[0-9][0-9]

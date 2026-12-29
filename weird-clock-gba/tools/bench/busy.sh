#!/bin/bash
# busy.sh ROM [SAV]: how busy the processor is on each card at rest, and how
# long each move takes it: the busy frames of the first sixty after the key.
B=$(dirname $0)/../../build/bench
O=$(mktemp -d)
trap 'rm -r "$O"' EXIT
ROM=$1 SAV=${2:-$O/set.sav} AT=${RTC:-2026-12-26T22:14:00}
[ -n "$2" ] || ${B%bench}mksav $SAV
n=0
T() { echo "+$1 10 -$1 $2"; }
run() {
    name=$1; shift; n=$((n + 1))
    ( $B "$ROM" $O rtc=$AT save=sram sav=$SAV 400 "$@" | awk -v name="$name" '
        /%/ { for (i = 1; i <= NF; i++) { v = $i + 0; sum += v; if (v > max) max = v; if (i <= 60 && v >= 60) { busy++; last = i } } k += NF }
        END { printf "%-18s %5.1f %%, at most %3d %%; busy frames %2d, the last the %d\n", name, sum / k, max, busy, last }' > $O/$(printf %02d $n) ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
}
run clock              busy:120
run clock-digital      +R busy:60 -R
run digital            $(T R 200) busy:180
run digital-sundial    $(T R 200) +R busy:90 -R
run sundial            $(T R 200) $(T R 200) busy:120
run sundial-earth      $(T R 200) $(T R 200) +R busy:60 -R
run earth              $(T R 200) $(T R 200) $(T R 200) busy:120
run earth-moon         $(T R 200) $(T R 200) $(T R 200) +R busy:60 -R
run moon               $(T L 200) $(T L 300) busy:120
run moon-travelling    $(T L 200) $(T L 300) +u 60 busy:60 -u
run moon-planets       $(T L 200) $(T L 300) +R busy:60 -R
run planets            $(T L 200) busy:120
run planets-clock      $(T L 200) +R busy:60 -R
run planets-wound      $(T L 200) +u 60 busy:60 -u
run clock-calendar     +l busy:60 -l
run calendar           $(T l 200) busy:120
run calendar-month     $(T l 200) +d busy:60 -d
run clock-alarms       +r busy:60 -r
run alarms-editor      $(T r 200) +R busy:60 -R
run editor-minute      $(T r 200) $(T R 200) +u busy:60 -u
run clock-stopwatch    +s busy:60 -s
run stopwatch          $(T s 200) busy:120
run stopwatch-going    $(T s 200) $(T R 60) busy:120
run stopwatch-lap      $(T s 200) $(T R 60) +L busy:60 -L
run stopwatch-wound    $(T s 200) +u 60 busy:60 -u
run stopwatch-down     $(T s 200) +r busy:60 -r
run stopwatch-glass    $(T s 200) +l busy:60 -l
run glass-going        $(T s 200) $(T l 200) $(T R 60) busy:120
run glass-turned       $(T s 200) $(T l 200) $(T R 60) +u busy:60 -u
run clock-settings     +t busy:60 -t
run settings-row       $(T t 200) +d busy:60 -d
run settings-theme     $(T t 200) $(T R 200) +r busy:60 -r
run clock-wound        +u 60 busy:60 -u
run clock-hour-wound   +b +u 60 busy:60 -u -b
wait
cat $O/[0-9][0-9]

#!/bin/bash
# stack.sh ROM ELF [SAV]: how deep the stacks get on a walk round every card,
# with a minute that strikes on the way; with SAV, by those settings.
set -e
T() { echo "+$1 10 -$1 $2"; }
sym() { arm-none-eabi-nm "$ELF" | awk "/ $1\$/{print \$1}"; }
O=$(mktemp -d)
trap 'rm -r "$O"' EXIT
ROM=$1 ELF=$2 SAV=${3:-$O/set.sav} BUILD=$(dirname $0)/../../build
[ -n "$3" ] || $BUILD/mksav $SAV
B=$(sym __bss_end)
go() {
    at=$1; shift
    $BUILD/bench "$ROM" $O rtc=$at save=sram ${SAV:+sav=$SAV} top:$(sym __sp_usr) 5 irq+ paint:$B "$@" depth:$B irq?
}
W="400 $(T R 60) $(T R 90) $(T R 90) $(T R 90) $(T u 200) $(T R 60) \
 $(T l 60) $(T d 60) $(T a 60) $(T R 60) $(T a 60) $(T b 30) $(T b 30) $(T b 60) $(T r 100) $(T R 60) $(T R 20) $(T R 20) $(T a 60) $(T a 20) $(T t 30) $(T t 60) \
 $(T b 100) $(T s 100) $(T R 60) $(T L 60) $(T l 100) $(T R 60) $(T u 60) $(T r 60) $(T r 100) $(T s 100) $(T l 100) $(T t 60) $(T d 20) $(T r 60) $(T R 60) $(T r 60) $(T R 60) $(T r 60) $(T s 60)"
go 2026-12-26T22:59:30 $W &
go 2026-06-21T14:14:00 400 $(T R 60) $(T R 90) $(T a 90) $(T R 90) $(T a 90) $(T a 90) &
# An alarm's day, tried and then in earnest, and its sum; and a year's end.
N="$(T R 12)"
go 2026-12-26T22:57:20 400 $(T r 200) $(T R 60) $N $N $N $N $(T u 12) $(T a 700) $N $N $N $(T u 12) $(T u 12) $(T a 100) $(T a 12) $(T t 80) \
    $(T b 100) $(T t 60) $(T l 100) 7800 +L +R 8 -R -L 100 $(T a 60) $(T b 100) $(T L 150) &
go 2026-12-27T00:30:00 400 $(T L 200) $(T L 300) +u 200 -u 60 $(T d 60) $(T a 400) $(T b 400) $(T b 200) $(T R 100) $(T L 100) $(T L 100) &
( SAV=; go 2026-12-26T22:14:00 300 $(T r 40) $(T a 100) $(T R 40) $(T d 60) $(T a 200) ) &
go 2026-12-31T23:59:42 100 3600 $(T R 200) $(T R 200) $(T R 200) $(T R 200) &
wait

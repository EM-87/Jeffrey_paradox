#!/bin/bash
# pictures.sh ROM OUTDIR [en]: the manual's pictures (README.md; or the English
# one's, README.en.md), of the ROM on the bench with something in it: twice as
# large, and few colours, for they are kept in git.
set -e
B=$(dirname $0)/../build
ROM=$1 OUT=$2
if [[ $3 == en ]]; then
    HOME_SET="lang=1 hours12=1 place=Londres" ALSO=Madrid ENGLISH="+r 10 -r 40"
    HALF_IN=2029-12-20T21:33:00 JOB=Work LAZY=No_rush PILL=Pill DINNER=Dinner DENTIST=Dentist GRAPES=Buy_grapes
else
    HOME_SET="" ALSO=Londres ENGLISH=""
    HALF_IN=2029-12-20T22:33:00 JOB=Trabajo LAZY=Sin_prisa PILL=Pastilla DINNER=Cena DENTIST=Dentista GRAPES=Comprar_uvas
fi
mkdir -p "$OUT"
RAW=$(mktemp -d)
trap 'rm -r "$RAW"' EXIT

T() { echo "+$1 10 -$1 $2"; }
# What was set (mksav), when it is switched on, and what is done; every @ in
# it is a picture.
pic() {
    local set=$1 at=$2; shift 2
    n=$((n + 1))
    ( $B/mksav $RAW/$n.sav $HOME_SET $set
      $B/bench "$ROM" $RAW rtc=$at save=sram wire=none sav=$RAW/$n.sav "$@" > /dev/null ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
}
CITIES="city=Nueva_York city=Tokio city=$ALSO city=Sídney"
NIGHT=2026-12-26T22:14:20 MORNING=2026-12-26T10:08:25

$B/bench "$ROM" $RAW rtc=$MORNING save=sram 300 $ENGLISH @bienvenida $(T a 130) @donde_estas > /dev/null &
pic "$CITIES alarm=1230 rem=202612261800" $MORNING 620 @agujas
for k in 0:segmentos 1:imprenta 3:rodillos; do pic "face=1 digital_style=${k%:*}" $MORNING 620 @digital_${k#*:}; done
pic "face=1 digital_style=0 ink=1 look=2" $MORNING 620 @digital_cristal
pic "face=1 digital_style=2 $CITIES" 2026-12-26T10:08:45 911 @digital_paletas
pic "face=2 sun_civil=1" 2026-06-21T17:42:00 620 @sol
pic "face=2" $NIGHT 620 @nocturnal
pic "face=3 $CITIES" $NIGHT 620 @tierra
pic "face=3 hemi_view=2" 2026-06-21T12:30:00 620 @globo
pic "face=5" 2026-12-17T21:30:00 620 @luna
pic "face=5" $HALF_IN 620 @eclipse
pic "face=5" $NIGHT 620 $(T b 20) $(T b 20) $(T b 700) @eclipse_total
pic "face=4" $NIGHT 620 @planetas

WORK="alarm=0700 label=$JOB days=62 dawn=4 mission=2"
ALARMS="$WORK alarm=0930 label=$LAZY days=65 sound=3 alarm=2100 label=$PILL"
pic "$ALARMS" $NIGHT 200 $(T r 200) 300 @alarmas $(T a 200) @alarma
pic "$WORK days=127" 2026-12-28T06:54:30 9300 @amanecer 10800 @suena +L +R 8 -R -L 60 $(T a 12) $(T d 12) $(T a 40) @mision
pic "rem=202612241930 label=$DINNER rem=202612280900 label=$DENTIST rem=202612311030 label=$GRAPES rem=202612312100 label=$DINNER rem=202612182000" $NIGHT \
    200 $(T l 200) 300 @calendario $(T a 30) $(T d 30) $(T l 20) $(T l 20) $(T a 100) @dia $(T a 100) @recordatorio
pic "" $NIGHT 200 $(T s 200) $(T R 700) $(T L 500) $(T L 460) $(T L 330) @cronometro +a +u 60 +L 4 -L 6 @tramposo -u -a
pic "" $NIGHT 200 $(T s 200) $(T r 200) $(T R 6400) @cuenta_atras
pic "" $NIGHT 200 $(T s 200) $(T l 200) $(T R 7200) @arena +u 15 @arena_vuelta -u 20

pic "$CITIES" $NIGHT 200 $(T t 120) $(T d 20) $(T d 60) @ajustes_reloj $(T a 200) @lugares
pic "theme=1 shape=1 numerals=1" $NIGHT 200 $(T t 120) $(T R 60) $(T d 20) $(T d 20) $(T d 60) @ajustes_esfera $(T R 60) @ajustes_sonido $(T R 60) $(T d 20) $(T d 60) @ajustes_noche
pic "$WORK days=127" $NIGHT 200 $(T t 120) $(T a 200) @en_hora $(T b 100) $(T s 120) @dormir
# Themes and shapes, a dial of each.
pic "theme=0" $MORNING 620 @tema_1
pic "theme=1 shape=1 numerals=1" $MORNING 620 @tema_2
pic "theme=2 shape=2" $MORNING 620 @tema_3
pic "theme=3 shape=3 hours24=1" $MORNING 620 @tema_4
pic "theme=4 shape=0 numerals=1" $MORNING 620 @tema_5
pic "theme=5 shape=4" $MORNING 620 @tema_6
pic "" 2026-12-31T23:59:20 2850 @campanadas 1900 @feliz
wait

few() { convert "$1" +dither -colors 256 -define png:compression-level=9 PNG8:"$2"; }
for f in $RAW/*.ppm; do
    name=$(basename $f .ppm)
    [[ $name == tema_* ]] && continue
    ( convert $f -filter point -resize 200% $RAW/$name.png; few $RAW/$name.png "$OUT/$name.png" ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
done
wait
# Six in one, three by two.
six() {
    local to=$1; shift
    montage "${@/#/$RAW/}" -filter point -resize 200% -tile 3x2 -geometry +6+6 -background '#30343E' $RAW/six.png
    few $RAW/six.png "$OUT/$to.png"
}
six caras agujas.ppm digital_paletas.ppm nocturnal.ppm tierra.ppm luna.ppm planetas.ppm
six temas tema_1.ppm tema_2.ppm tema_3.ppm tema_4.ppm tema_5.ppm tema_6.ppm
echo "$(ls "$OUT"/*.png | wc -l) pictures in $OUT, $(du -ch "$OUT"/*.png | tail -1 | cut -f1)"

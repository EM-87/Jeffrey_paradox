#!/bin/bash
# pictures.sh ROM OUTDIR [en]: the manual's pictures (README.md; or the English
# one's, README.en.md), of the ROM on the bench with something in it: twice as
# large, and few colours, for they are kept in git. There is one night of the
# year that is not told of in it (gba/party.c).
set -e
B=$(dirname $0)/../build
ROM=$1 OUT=$2
if [[ $3 == en ]]; then
    HOME_SET="lang=1 hours12=1 place=Londres" ALSO=Madrid ENGLISH="+r 10 -r 40"
    HALF_IN=2029-12-20T21:33:00 DUSK=2026-06-21T22:08:00 JOB=Work LAZY=No_rush PILL=Pill DINNER=Dinner_at_Ana\'s DENTIST=Dentist,_and_take_the_X-ray
    CALL=Ring_Ana,_it_is_her_birthday BREAD=Bread
else
    HOME_SET="" ALSO=Londres ENGLISH=""
    HALF_IN=2029-12-20T22:33:00 DUSK=2026-06-21T22:20:00 JOB=Trabajo LAZY=Sin_prisa PILL=Pastilla DINNER=Cena_en_casa_de_Ana DENTIST=Dentista,_con_la_radiografía
    CALL=Llamar_a_Ana,_que_es_su_cumpleaños BREAD=Pan
fi
mkdir -p "$OUT"
RAW=$(mktemp -d)
trap 'rm -r "$RAW"' EXIT

# A key for ten frames, and then so many more; and twice, for a face that
# would stop to one side to go on to the card beside it.
T() { echo "+$1 10 -$1 $2"; }
PAST() { echo "$(T $1 6) $(T $1 $2)"; }
# What was set (mksav), when it is switched on, and what is done; every @ in
# it is a picture.
pic() {
    local set=$1 at=$2; shift 2
    n=$((n + 1))
    ( $B/mksav $RAW/$n.sav look=1 $HOME_SET $set
      $B/bench "$ROM" $RAW rtc=$at save=sram wire=none sav=$RAW/$n.sav "$@" > /dev/null ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
}
CITIES="city=Nueva_York city=Tokio city=$ALSO city=Sídney"
NIGHT=2026-12-26T22:14:20 MORNING=2026-12-26T10:08:25

$B/bench "$ROM" $RAW rtc=$NIGHT save=sram 300 $ENGLISH @bienvenida $(T a 130) @donde_estas > /dev/null &
# The faces.
pic "$CITIES alarm=1230 rem=202612271800" $MORNING 620 @agujas
pic "" $MORNING 620 @oscura
pic "look=2" $MORNING 620 @clara
pic "face=1 digital_style=0" $MORNING 620 @d1
pic "face=1 digital_style=2 ink=1 $CITIES" 2026-12-26T10:08:45 911 @d2
pic "face=1 digital_style=3 ink=2" $MORNING 620 @d3
pic "face=1 digital_style=1 ink=3 weight=1" $MORNING 620 @d4
pic "face=1 digital_style=0 ink=4" $MORNING 620 @d5
pic "face=1 digital_style=2 look=2" $MORNING 620 @d6
pic "face=2 sun_civil=1 look=2" 2026-06-21T17:42:00 620 @sol
pic "face=2" $DUSK 620 @crepusculo
pic "face=2" $NIGHT 620 @nocturnal
pic "face=3 hemi_view=3 $CITIES" $NIGHT 620 @tierra
pic "face=3 hemi_view=2" 2026-06-21T10:30:00 620 @globo
pic "face=3 hemi_view=0 $CITIES" 2026-06-21T10:30:00 620 @polo
pic "face=5" 2026-12-17T21:30:00 620 @luna
pic "face=5" $HALF_IN 620 @eclipse
pic "face=5" $NIGHT 620 $(T b 20) $(T b 20) $(T b 700) @eclipse_total
pic "face=4" $NIGHT 620 @planetas $(T b 1500) @acorde
# All the time there is: from the planets, past the end of their calendar.
pic "face=4 song=0" $NIGHT 400 +d 1010 -d 60 $(T d 700) @t3 $(for i in 1 2 3 4 5; do T d 60; done) $(for i in 1 2 3 4; do T d 60; done) $(T d 700) @t2 $(T d 60) $(T d 60) $(T d 60) $(T d 700) @t1
pic "face=4 song=0" $NIGHT 400 +u 560 -u 60 $(T u 60) $(T u 60) $(T u 700) @t4 $(T u 60) $(T u 700) @t5 $(T u 60) $(T u 640) @t6
# To one side: with the day, and with the time.
BUSY="$CITIES alarm=0730 label=$JOB days=62 rem=202612302000 label=$DINNER"
pic "$BUSY" $NIGHT 400 $(T l 600) @l1
pic "face=5 $BUSY" $NIGHT 400 $(T l 600) @l2
pic "face=2 look=2 $BUSY" 2026-06-21T17:42:00 400 $(T r 600) @l3
pic "face=3 hemi_view=3 $BUSY" $NIGHT 400 $(T r 600) @l4

# What rings.
WORK="alarm=0700 label=$JOB days=62 dawn=4 mission=2"
pic "$WORK alarm=0930 label=$LAZY days=65 sound=3 alarm=2100 label=$PILL" $NIGHT 200 $(PAST r 200) 300 @alarmas $(T s 200) @alarma
pic "$WORK days=127" 2026-12-28T06:54:30 9300 @amanecer 10800 @suena +L +R 8 -R -L 60 $(T a 12) $(T d 12) $(T a 40) @mision
# The notes, and each face's calendar.
NOTES="rem=202612241930 label=$DINNER rem=202612280900 label=$DENTIST note=20261230 label=$BREAD rem=202612182000"
pic "note=20261226 label=$CALL repeat=3 $NOTES" $NIGHT 500 @nota
pic "$NOTES" $NIGHT 200 $(PAST l 200) 300 @k1 $(T a 30) $(T r 20) $(T r 20) $(T a 100) @dia $(T a 100) @editor_nota
pic "face=1 $NOTES" $NIGHT 200 $(T l 200) 300 @k2
pic "face=2 look=2 $NOTES" $NIGHT 200 $(PAST l 200) 300 @k3
pic "face=5 $NOTES" $NIGHT 200 $(PAST l 200) 300 @k4
# The watches.
LAPS="$(T b 500) $(T b 460) $(T b 330)"
pic "" $NIGHT 200 $(T s 200) $(T a 690) $LAPS 400 @cronometro +u 330 -u 100 $(T b 600) @tramposo
pic "face=1 ink=1" $NIGHT 200 $(T s 200) $(T a 690) $LAPS 400 @carta
pic "" $NIGHT 200 $(T s 200) $(T r 200) $(T a 6400) @cuenta_atras
pic "face=2" $NIGHT 200 $(T s 200) $(T a 7200) @arena +l 15 @arena_vuelta -l 20

# What can be set.
pic "$CITIES" $NIGHT 200 $(T t 120) $(T d 20) $(T d 60) @ajustes_reloj $(T a 200) @lugares
pic "theme=1 shape=1 numerals=1" $NIGHT 200 $(T t 120) $(T R 60) $(T d 20) $(T d 20) $(T d 60) @ajustes_esfera $(T R 60) @ajustes_sonido $(T R 60) @ajustes_noche
pic "$WORK days=127" $NIGHT 200 $(T t 120) $(T a 200) @en_hora $(T b 100) $(T s 120) @dormir
pic "nap=2" $NIGHT 200 $(T t 120) $(T L 60) $(T d 20) $(T d 60) @ajustes_bateria
# Themes and shapes, a dial of each.
pic "theme=0" $MORNING 620 @tema_1
pic "theme=1 shape=1 numerals=1" $MORNING 620 @tema_2
pic "theme=2 shape=2" $MORNING 620 @tema_3
pic "theme=3 shape=3 hours24=1" $MORNING 620 @tema_4
pic "theme=4 shape=0 numerals=1" $MORNING 620 @tema_5
pic "theme=5 shape=4" $MORNING 620 @tema_6
wait

few() { convert "$1" +dither -colors 256 -define png:compression-level=9 PNG8:"$2"; }
# So many in one, in so many columns.
together() {
    local to=$1 wide=$2; shift 2
    ( montage "${@/#/$RAW/}" -filter point -resize 200% -tile ${wide}x -geometry +6+6 -background '#30343E' $RAW/$to.all.png
      few $RAW/$to.all.png "$OUT/$to.png" ) &
}
for f in $RAW/*.ppm; do
    name=$(basename $f .ppm)
    case $name in tema_*|oscura|clara|digital_|[dtlk][0-9]) continue;; esac
    ( convert $f -filter point -resize 200% $RAW/$name.png; few $RAW/$name.png "$OUT/$name.png" ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.02; done
done
together caras 3 agujas.ppm d2.ppm nocturnal.ppm tierra.ppm luna.ppm planetas.ppm
together temas 3 tema_1.ppm tema_2.ppm tema_3.ppm tema_4.ppm tema_5.ppm tema_6.ppm
together aspectos 2 oscura.ppm clara.ppm
together digitos 3 d1.ppm d2.ppm d3.ppm d4.ppm d5.ppm d6.ppm
together a_un_lado 2 l1.ppm l3.ppm l2.ppm l4.ppm
together tiempo 3 t1.ppm t2.ppm t3.ppm t4.ppm t5.ppm t6.ppm
together calendarios 2 k1.ppm k2.ppm k3.ppm k4.ppm
wait
echo "$(ls "$OUT"/*.png | wc -l) pictures in $OUT, $(du -ch "$OUT"/*.png | tail -1 | cut -f1)"

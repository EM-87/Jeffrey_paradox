#!/bin/bash
# shots.sh ROM OUTDIR [SCENE...]: the ROM on the bench (bench/bench.c), gone
# round with the buttons and photographed: every scene, or those named, at
# the same time. OUTDIR/scene_n_what.png, three times as large. WITH, what is
# set (bench/mksav.c): WITH="lang=1 hours12=1", all of it in English; HAS,
# what one scene has besides.
set -e
BUILD=$(dirname $0)/../build
ROM=$1 OUT=$2; shift 2
WANTED=${*:-.}
mkdir -p "$OUT"
RAW=$(mktemp -d)
trap 'rm -r "$RAW"' EXIT
"$BUILD/mksav" $RAW/set.sav $WITH
HAS=

# A key for ten frames, and then so many more; twice, for a face that would
# stop to one side to go on to the card beside it; two at a time; and one held.
T() { echo "+$1 10 -$1 $2"; }
PAST() { echo "$(T $1 6) $(T $1 $2)"; }
TT() { echo "+$1 +$2 10 -$2 -$1 $3"; }
scene() {
    name=$1 sav=sav=$RAW/set.sav; shift
    [[ " $WANTED " == *" $name "* || $WANTED == . ]] || return 0
    [[ $1 == new ]] && { sav=; shift; }
    [[ -n $HAS ]] && { "$BUILD/mksav" $RAW/$name.sav $WITH $HAS; sav=sav=$RAW/$name.sav; }
    mkdir -p $RAW/$name
    ( "$BUILD/bench" "$ROM" $RAW/$name save=sram $sav "$@" > $RAW/$name.txt || cat $RAW/$name.txt
      for f in $RAW/$name/*.ppm; do convert $f -filter point -resize 300% "$OUT/${name}_$(basename $f .ppm).png"; done ) &
    while [ $(jobs -rp | wc -l) -ge $(nproc) ]; do sleep 0.05; done
}
NIGHT="rtc=2026-12-26T22:14:00 400" DAY="rtc=2026-06-21T17:42:00 400"

# With nothing kept: which language, where, and with no clock to ask, when.
scene bienvenida new rtc=2026-12-26T22:14:00 26 @1_en_reposo 260 @2_idioma $(T r 40) @3_idioma $(T a 100) @4_lugar $(T R 60) @5_letra $(T b 100) $(T l 40) $(T a 100) @6_lugar $(T a 200) @7_reloj
scene bienvenida_sin_reloj new rtc=none 260 @1_idioma $(T r 40) $(T a 100) $(T R 8) $(T R 8) $(T d 60) @2_lugar $(T a 100) @3_hora $(T t 200) @4_reloj
scene arranque rtc=2026-12-26T22:14:00 26 @1_en_reposo 24 @2_se_pone 12 @3_se_pone 40 @4_en_hora
scene caras $NIGHT @1_agujas $(T R 250) @2_segmentos $(T d 250) @3_imprenta $(T d 250) @4_paletas $(T d 250) @5_rodillos $(T a 250) $(T b 250) @6_blancos_y_finos \
    $(T R 250) @7_nocturnal $(T R 250) @8_tierra $(T a 300) @9_globo $(T R 300) @a_luna $(T R 250) @b_planetas
# To one side, with what there is to know of the day, of that Moon or of that
# place; and to the other, with the time, what rings next and the other cities.
HAS="city=Tokio city=Nueva_York city=Londres city=Sídney alarm=0730 label=Trabajo days=62 rem=202612302000 label=Cena_de_cumpleaños_de_Ana"
scene a_un_lado $NIGHT +l 10 -l 6 @1_de_camino 200 @2_agujas_dia $(T b 100) @3_pistas 500 $(T r 100) $(T r 200) @4_agujas_hora +u 60 @5_cuerda -u 200 $(T R 60) $(T R 300) @6_sol_hora \
    $(T l 100) $(T l 300) @7_sol_dia $(T R 500) @8_tierra_dia $(T u 300) @9_otra_ciudad $(T R 400) @a_luna_dia +u 60 -u 200 @b_otro_dia $(T r 100) $(T r 300) @c_luna_hora
HAS=
scene dia $DAY @1_agujas $(T R 250) $(T R 250) @2_reloj_de_sol $(T a 250) @3_azul $(T R 250) @4_tierra $(T u 300) @5_otra_ciudad
# The earth coming round to where you are; turned by hand, and on its way
# back; and rolling to another way of looking at it, and to another city.
HAS="face=3 city=Nueva_York city=Tokio"
scene globo rtc=2026-06-21T10:30:00 44 @1_llega 400 +a +r 40 @2_girando -r -a 60 @3_vuelve 500 $(T a 14) @4_rueda 300 @5_globo $(T a 300) @6_norte +a +l 40 @7_otra_hora -l -a 500 \
    $(T b 300) @8_sin_horas $(T a 300) @9_sur $(T a 300) $(T u 10) @a_a_otra_ciudad 300 @b_otra_ciudad
HAS=
# Tonight's moon, held as it hangs there; travelling, landed on another day,
# upright, and home.
scene luna $NIGHT $(T L 200) $(T L 300) @1_esta_noche +u 80 @2_viajando -u 60 @3_otro_dia $(T a 300) @4_de_vuelta $(T d 200) @5_ayer
# To the next eclipse, and the next, and back; one as it happens; and how the
# calendar tells of it.
scene eclipse $NIGHT $(T L 200) $(T L 300) $(T b 60) @1_de_camino 500 @2_el_proximo $(T b 400) @3_otro $(T b 400) @4_total $(T a 400) @5_de_vuelta
scene eclipse_en_directo rtc=2029-12-20T22:35:00 400 $(T L 200) $(T L 500) @1_entrando $(T R 60) $(T R 200) $(PAST l 200) $(T a 100) @2_mes $(T a 100) @3_dia
scene cuerda $NIGHT +u 60 @1_segundero 60 -u 12 @2_muelle 200 +b +u 80 @3_horaria -u -b 12 @4_vuelve
DOWN="$(T d 12)" MORE="$(T r 12)" BOTH="+L +R 8 -R -L"
scene alarmas $NIGHT $(PAST r 200) @1_ninguna $(T t 80) @2_nueva $DOWN $DOWN $DOWN $DOWN $(T a 60) @3_teclado \
    $(T a 20) $(T r 20) $(T a 20) $(T t 60) $DOWN $(T r 60) @4_sonido $(T t 80) @5_lista $(T a 20) @6_apagar 200 $(T s 80) $(T u 40) @7_borrar
# Those it comes with, all off: going down them, and one on and off again.
scene de_fabrica new rtc=2026-12-26T22:14:00 260 $(T a 100) $(T a 500) $(PAST r 200) @1 $(T a 60) @2_puesta $DOWN $DOWN $DOWN $DOWN 60 @3 $(T u 12) $(T u 12) $(T u 12) $(T u 12) $(T a 40) @4_solo_la_proxima
scene suena rtc=2026-12-26T22:59:30 400 $(PAST r 200) $(T t 60) $(T t 60) $(T l 100) 1300 @1 8 @2 8 @3 40 @4 $(T a 200) @5_pospuesta
# An alarm with a day that breaks before it and a sum to stop it: tried from
# its editor, and then in earnest, put off, and called off from the list.
scene despertar rtc=2026-12-26T22:57:20 400 $(PAST r 200) $(T t 60) $DOWN $DOWN $DOWN $DOWN $DOWN $DOWN $MORE @1_amanecer $(T a 170) @2_prueba 130 @3_prueba 130 @4_prueba 320 \
    $DOWN $DOWN $DOWN $MORE $MORE @5_mision $(T a 100) @6_prueba $(T a 12) $(T l 12) $(T a 12) @7_escrita $(T t 14) @8_mal 60 $(T b 100) $(T t 60) $(T l 100) \
    4500 @9_amanece 900 @a_amanece 900 @b_amanece 1300 @c_suena $BOTH 100 @d_cuenta $(T b 100) $(T a 150) $(PAST r 200) @e_vuelve $(T a 60) @f_quitada
scene calendario $NIGHT $(PAST l 200) @1_mes $(T a 40) @2_dias $(T a 80) @3_dia $(T t 80) @4_nueva $(T a 60) @5_teclado $(T a 20) $(T r 20) $(T a 20) $(T s 20) $(T a 20) \
    $(T t 60) $DOWN $DOWN $DOWN $MORE @6_con_hora $(T t 80) @7_guardada $(T b 80) @8_marcada $(T b 60) $(T L 60) @9_mes_pasado
# Each face's own: the digits', the sundial's, and the Moon's, which is not of
# months: its wreath as it fills, a day of it, and the moon after.
HAS="note=20261230 label=Pan rem=202612310930 label=Uvas rem=202612312000 label=Cena note=20270106 label=Reyes"
scene calendarios $NIGHT $(T R 250) $(T l 200) @1_digitos $(T a 30) $(T r 30) @2_un_dia $(T b 30) $(T b 200) $(T R 250) $(PAST l 200) @3_latino $(T a 30) $(T l 30) @4_como_lo_decian \
    $(T b 30) $(T b 200) $(T R 250) $(T R 250) $(T l 6) +l 6 -l 12 @5_lunar_llega 60 @6_lunar $(T a 40) $(T r 40) @7_otra_noche $(T b 40) $(T d 6) @8_la_que_viene 40 @9_ya
scene calendario_eclipse rtc=2028-12-29T20:00:00 400 $(T L 200) $(T L 300) $(PAST l 100) @1 $(T a 40) $(T r 20) $(T r 60) @2_luna_azul
HAS=
# The notes of a day, as they come up; those of one gone by; and one that rings.
HAS="note=20261226 label=Llamar_a_Ana,_que_es_su_cumpleaños repeat=3 rem=202612262330 label=Sacar_la_basura rings=0 note=20261220 label=Pagar_el_seguro_del_coche_y_la_ITV,_que_caduca_en_enero rem=202612311030 label=Comprar_uvas"
scene notas $NIGHT @1_sale 60 @2_primera $(T a 200) @3_segunda $(T a 200) @4_reloj $(PAST l 200) @5_mes $(T a 40) $(T l 20) $(T l 20) $(T l 20) $(T l 20) $(T l 20) $(T l 40) @6_pasado \
    $(T a 80) @7_lista $(T a 80) @8_leida $(T s 40) @9_borrar $(T b 40) $(T b 80) @a_lista
HAS="rem=202612262330 label=Dentista,_con_la_radiografía_y_el_volante lead=30"
scene nota_suena rtc=2026-12-26T22:59:30 300 $(T b 200) 1500 @1 $(T a 200) @2_pospuesta
HAS=
scene cronometro $NIGHT $(T s 200) @1_parado $(T a 150) $(T b 130) $(T b 120) @2_vueltas +u 330 -u 100 $(T b 60) @3_tramposo $(T a 60) $(T b 60) $(T b 60) @4_corona
scene cuenta $NIGHT $(T s 200) $(T r 200) @1_puesta $(T d 20) $(T d 20) $(T d 20) $(T d 20) $(T t 40) @2_horas $(T t 40) @3_segundos $(T a 200) @4_marcha 3400 @5_suena 8 @6_suena $(T a 100) @7_termino
# The faces with no hands have them as charts.
scene futurista $NIGHT $(T R 250) $(T s 200) @1_parado $(T a 150) $(T b 130) $(T b 120) @2_vueltas +u 330 -u 100 $(T b 60) @3_tramposo $(T a 60) $(T b 60) $(T b 60) @4_a_cero \
    $(T r 60) @5_cuenta $(T d 20) $(T d 20) $(T d 20) $(T d 20) $(T a 200) @6_marcha 3400 @7_suena $(T a 100) @8_termino
scene arena $NIGHT $(T R 250) $(T R 250) $(T s 200) @1_parado $(T d 60) @2_mas $(T u 60) $(T a 900) @3_marcha +u 8 @4_vuelta 7 @5_vuelta 7 @6_vuelta -u 60 @7_del_otro
scene ajustes $NIGHT $(T t 200) @1_reloj $(T R 60) @2_esfera $(T r 40) $(T d 20) $(T r 40) @3_forma $(T d 20) $(T d 20) $(T r 40) @4_romanos $(T R 60) $(T r 60) @5_sonido \
    $(T R 60) $(T d 20) $(T d 40) @6_noche $(T s 120) @7_dormir $(T b 80) $(T R 60) @8_bateria $(T R 60) $(T a 120) @9_en_hora $(T b 100) $(T d 30) $(T a 200) @a_lugares $(T b 100) $(T b 200) @b_agujas
scene ciudades $NIGHT $(T t 120) $(T d 20) $(T d 20) $(T r 20) $(T d 20) $(T r 20) $(T d 20) $(T r 20) $(T d 20) $(T r 60) @1_ajustes $(T a 160) @2_mapa $(T b 100) \
    $(T b 60) @3_pistas 500 @4_agujas $(T R 60) @5_pistas 400 @6_digitos $(T d 400) $(T d 400) @7_paletas $(T R 250) $(T R 400) @8_tierra $(T a 400) @9_globo $(T a 400) @a_norte
# The last night of a year: a grape a minute, the quarters, the strokes.
LAST="rtc=2026-12-31T23:59:42 100"
scene nochevieja rtc=2026-12-31T23:54:30 1000 @1_uvas 17900 @2_cuartos 1500 @3_campanadas 2300 @4_feliz
scene nochevieja_digitos $LAST $(T R 500) @1_cuartos 1100 @2_campanadas 1900 @3_feliz
scene nochevieja_caras $LAST $(T L 150) @1_planetas $(T L 150) @2_luna $(T L 150) @3_tierra $(T L 150) @4_nocturnal 2740 @5_feliz
# In English, only a countdown; to be asked for with WITH="lang=1".
scene new_year $LAST 280 @1_ten 500 @2_two 200 @3_happy $(T R 300) @4_digits
scene sin_reloj rtc=none 200 @1 $(T t 300) @2 $(T t 100) $(T s 120) @3_dormir
wait
echo "$(ls "$OUT"/*.png | wc -l) photographs in $OUT"

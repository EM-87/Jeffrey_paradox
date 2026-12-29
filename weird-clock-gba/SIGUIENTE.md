# Para seguir

El port está completo ([`README.md`](README.md)) y las decisiones, en
[`PLAN.md`](PLAN.md). Esto es lo que falta y cómo retomarlo.

## Lo que falta

**Probar en la consola** lo que solo se ha visto en el emulador. Por orden de riesgo:

1. Dormir: START y SELECT. Que se despierte con un botón y con la hora bien.
2. A oscuras, con una alarma puesta para dentro de unos minutos: que suene.
3. El sonido por el altavoz: START → Sonido, y A sobre cada fila.
4. Poner en hora, apagar y encender: que la hora siga ahí.
5. La Luna y los planetas viajando: que no haya tirones.
6. Nochevieja: START → Reloj → Nochevieja → A.
7. Una partida de una versión anterior: que las alarmas sigan.

**Terminar el reloj en inglés,** que está a medias: es el siguiente paso, y tiene su
apartado más abajo.

**Ideas,** si se quiere seguir: la sombra de la Tierra sobre la Luna en los eclipses, y
el calendario del año entero con sus lunas.

## El reloj en inglés, a medias

Lo escrito está en [`pendiente/ingles.patch`](pendiente/ingles.patch), hecho sobre `134ba86`.
**Con él puesto todavía no compila**; por eso va aparte. Desde la raíz del repositorio:

```bash
git apply weird-clock-gba/pendiente/ingles.patch
```

```bash
cd weird-clock-gba && python3 tools/gen_fonts.py src/fonttab.h assets/fonts.bin
```

```bash
pip install --target /tmp/husos tzdata && python3 tools/gen_places.py /tmp/husos/tzdata/zoneinfo
```

**Hecho:** las palabras en los dos idiomas (`words.h`, con `T("español", "english")`), la hora
en 12 o 24, los 677 lugares con su nombre, su orden y su país en inglés, el guardado
(versión 12), los ajustes, la lista de lugares, el reloj mundial y la puesta en hora.

**Falta,** por orden:

1. Los textos de `src/`: alarmui, remindui, napui, keyboard, mission, moon, orrery, sundial,
   hemisphere, newyear, skyevents, calendar, screens y digital. Y de `gba/`: help, ringing y
   watches. La redacción inglesa es la de los `strings.xml` de la app.
2. Lo que cambia de nombre: `w_hhmm` es `w_hour`, o `hour_put` en letra grande; los nombres de
   días y meses llevan `[lang]` delante; `->name` de un lugar es `place_name()`; `w_in` pide
   si ha de ser breve; y el sello es `T(ENGRAVED_CHEATER, ENGRAVED_CHEATER_EN)`.
3. `apply_look`, en `gba/faces.c`, tiene que poner `lang` y `hours12` desde el guardado.
4. Las pistas (`gba/sprites.h`), con un texto por idioma.
5. La esfera digital en 12 horas: de 01 a 12, con el sol detrás por la tarde y la luna por la
   mañana, como en la app.
6. El primer arranque, sin nada guardado: elegir idioma, luego el lugar, y la hora si el
   cartucho no tiene reloj. `place_twelve()` dice dónde se escriben 12 horas. Los guiones de
   `tools/` arrancan sin partida: necesitarán una hecha con `mksav`.
7. Nochevieja pasa de «Reloj» a «Sonido»: cambiar el camino en `tools/shots.sh`, en
   `tools/film.sh`, en `tools/pictures.sh` y en el manual.
8. Pruebas: el guardado de la 11 a la 12, el orden en los dos idiomas y que todo quepa. Las
   fotos en español tienen que salir como las de `134ba86`, salvo las de los ajustes.

## Antes de dar algo por bueno

```bash
make test gba
```

```bash
make shots wakes measure
```

- `make wakes` tiene que decir `yes: 25, no: 0`.
- `make measure` mide también la pila: la del programa no debe acercarse a su límite.
- Las fotos de `build/shots/` se miran una a una. Si cambia algo que salga en el manual,
  `make pictures`.

La ROM tiene un tope propio de 4 MB, y la memoria externa está casi llena: las tres copias
de la pantalla ocupan 225 de los 256 KB.

## Lo acordado

- La referencia es Weird Clock de Android 40.40 (`a982a8b`). Fuera quedan el módulo ETA, la
  clave de Play Store y el reloj de un electrón.
- Se trabaja en la rama `claude/amazing-hopper-uv2q0p`, sin pull request mientras no se pida.

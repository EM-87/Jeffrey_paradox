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

## El reloj en inglés: lo que falta

Está entero en los dos idiomas, con la hora en 12 o en 24: `T("español", "english")`, los
677 lugares, los ajustes, las pistas y el guardado (versión 12). Falta, por orden:

1. El primer arranque, sin nada guardado: elegir idioma, luego el lugar, y la hora si el
   cartucho no tiene reloj. `place_twelve()` dice dónde se escriben 12 horas. Los guiones de
   `tools/` que arrancan sin partida necesitarán una hecha con `mksav`.
2. Nochevieja está ahora en «Sonido»: cambiar el camino en `tools/film.sh`, en
   `tools/pictures.sh` y en el manual.
3. El manual, con lo nuevo, y sus fotos.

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

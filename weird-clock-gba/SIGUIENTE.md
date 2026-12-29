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
6. Nochevieja: START → Sonido → Nochevieja → A.
7. Una partida de una versión anterior: que las alarmas sigan, y que no pregunte el idioma.
8. El primer arranque, sin partida: que pregunte una sola vez.

**Ideas,** si se quiere seguir: la sombra de la Tierra sobre la Luna en los eclipses, y
el calendario del año entero con sus lunas.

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
  `make pictures`, y se corrigen los dos manuales.
- Lo que se escriba en pantalla va en los dos idiomas, y a 12 y a 24 horas:
  `WITH="lang=1 hours12=1" ./tools/shots.sh build/weirdclock.gba build/shots_en`.

La ROM tiene un tope propio de 4 MB, y la memoria externa está casi llena: las tres copias
de la pantalla ocupan 225 de los 256 KB.

## Lo acordado

- La referencia es Weird Clock de Android 40.40 (`a982a8b`). Fuera quedan el módulo ETA, la
  clave de Play Store y el reloj de un electrón.
- Se trabaja en la rama `claude/amazing-hopper-uv2q0p`, sin pull request mientras no se pida.

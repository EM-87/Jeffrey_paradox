# Para seguir

El port está completo ([`README.md`](README.md)) y las decisiones, en
[`PLAN.md`](PLAN.md). Esto es lo que falta y cómo retomarlo.

## Lo que falta

**Probar en la consola** la ROM 14, que solo se ha visto en el emulador. Por orden de
riesgo:

1. Con la partida de la 13b: que las alarmas sigan, que no pregunte el idioma, y que en los
   huecos libres aparezcan las de ejemplo, apagadas.
2. Dormir: START y SELECT. Que se despierte con un botón y con la hora bien.
3. A oscuras, con una alarma puesta para dentro de unos minutos: que suene.
4. Los planetas por el altavoz: que lo que cantan suene limpio mientras se viaja.
5. Que no haya tirones: el globo girado con A y la cruceta, los planetas y su tiempo
   entero, el día corriendo en el reloj de sol.
6. El aspecto claro (START → Noche → Aspecto): que se lea todo en esa pantalla.
7. Una nota para hoy: que salga en su papel al volver a encender.
8. Poner en hora, apagar y encender: que la hora siga ahí.

**Una idea,** si se quiere seguir: el calendario del año entero con sus lunas.

## La revisión del 29 de diciembre

Lo que salió al repasar la ROM 13b en la consola. Está hecho todo, en la 14.

**Batería y sueño**

- [x] «Dormir ahora» duerme la consola de verdad, no solo a oscuras.
- [x] Dormida sola, que despierte un minuto antes de una alarma o de las campanadas y se
  vuelva a dormir después (con un cartucho que sepa llamarla).
- [x] Con la pantalla quieta, el procesador a cero.
- [x] Un modo de ahorro que se entienda: sin segundero ni sonidos, un refresco por minuto.

**Mandos.** L y R son los botones más incómodos: solo para lo que está fuera de la tarjeta.

- [x] Lista de alarmas: A enciende y apaga; ni L ni R; SELECT no tiene por qué ir a la
  cuenta atrás.
- [x] Editor de alarma: ↑ ↓ cambian de campo y ← → el valor.
- [x] Teclado: B borra y A escribe, bien; pensar otra vez L, R y SELECT.
- [x] Reloj de sol: que cambiar de ciudad no sea tan fácil como ↑ ↓. Ahora es A mantenida
  con ↑ ↓; y ↑ ↓ solas hacen correr el día, que al soltarlas vuelve a su hora.

**Alarmas**

- [x] Iconos en cada tarjeta, como en Android: sol o luna, amanecer, misión.
- [x] Las alarmas de ejemplo de Android, apagadas, para no empezar con la lista vacía. Sin
  las de varias tomas.

**Calendario**

- [x] Uno para cada cara: con lunas y cielo en las agujas; solo números en los dígitos;
  en romanos y en latín en el reloj de sol; y lunar en la Luna, donde una página no es un
  mes sino una lunación.
- [x] Un día abre notas, no alarmas: primero el texto, y sonar es secundario. Y ese día
  hay que enseñarla.
- [x] Los días pasados, atenuados o tachados, y sin poder añadirles nada.

**Cronómetros.** Cada cara, el suyo, como en Android.

- [x] Las agujas, el que hay. Los dígitos y la Tierra, el futurista. El reloj de sol, el
  reloj de arena, que deja de ser una tarjeta.

**Caras**

- [x] Claro de día y oscuro de noche, por horario: fondo y esferas. En el reloj de sol, la
  sombra sobre claro.
- [x] El globo se gira a voluntad (A y la cruceta), con inercia, y rueda hasta la ciudad que
  se elige; y al llegar a la tarjeta, hasta la tuya.
- [x] Desde los polos, sin el anillo de horas y más grande (B).
- [x] Planetas: inercia al soltar, los sonidos de Kepler y algún premio: copas al alinearse,
  los anillos y el Sol encendidos en un acorde, y B, que lleva al siguiente.
- [x] Planetas: todo el tiempo del universo, como en la 40.45.
- [x] Dígitos: el color a elegir con A (celeste, blanco, verde, rojo y el naranja que era
  del Lumitime, que se va); la letra, media, fina o negra, con B; de día, papel y cristal.
- [x] Tarjetas: más grandes y más juntas, y las bisagras más discretas.
- [x] Una segunda pulsación de ← o →: la primera aparta la esfera y enseña al lado lo que no
  cabía (`gba/aside.c`, `src/beside.c`); la segunda va a la tarjeta, y la contraria la
  devuelve al centro. En las agujas, el sol, la Luna y la Tierra: los dígitos y los planetas
  ocupan todo. Se queda donde se la deja. Es un experimento: para quitarlo basta con que
  `stands()` diga siempre que no.
- [x] Más animaciones: la cara que se hace a un lado, los segmentos que se encienden al
  llegar, el día que corre en el reloj de sol y el nocturnal que se abre sobre el plato, el
  globo que rueda y los planetas que frenan.

**Lo demás**

- [x] Un motor de sonido que calcule en la consola lo que cantan los planetas. Las campanas
  y el tictac salen de las mismas fórmulas, pero ya calculados (`tools/gen_sounds.py`): en
  directo gastarían de quince a cuarenta veces más batería y sonarían igual.
- [x] Tictac, bip y tarjetas, encendidos de fábrica.
- [x] Nochevieja, escondida: sin ajuste y siempre puesta. En español con uvas; en inglés,
  cuenta atrás y confeti.
- [x] Un resplandor hacia dentro, muy suave, en la casilla elegida (`box_lit`, en
  `src/shape.c`): tres píxeles que se apagan, en todas las listas, los editores y los
  calendarios. También es un experimento: `LET_IN` a cero lo quita.

## Antes de dar algo por bueno

```bash
make test gba
```

```bash
make shots wakes measure
```

- `make wakes` tiene que decir `yes: 34, no: 0`.
- `make measure` mide también la pila: la del programa no debe acercarse a su límite.
- Las fotos de `build/shots/` se miran una a una. Si cambia algo que salga en el manual,
  `make pictures`, y se corrigen los dos manuales.
- Lo que se escriba en pantalla va en los dos idiomas, y a 12 y a 24 horas:
  `WITH="lang=1 hours12=1" ./tools/shots.sh build/weirdclock.gba build/shots_en`.

La ROM pasa de los 4 MB y puede llegar a 32. Lo que está casi lleno es la memoria: en la
externa, las tres copias de la pantalla ocupan 225 de los 256 KB; y en la interna los
bucles de cada tarjeta se turnan (`gba/parts.c`).

## Lo acordado

- La referencia es Weird Clock de Android 40.40 (`a982a8b`), y la 40.45 (`f8c1b08`) para la
  inercia y todo el tiempo que hay. Fuera quedan el módulo ETA, la clave de Play Store y el reloj de un
  electrón.
- Se trabaja en la rama `claude/amazing-hopper-uv2q0p`, sin pull request mientras no se pida.

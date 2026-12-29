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

**Una idea,** si se quiere seguir: el calendario del año entero con sus lunas.

## La revisión del 29 de diciembre

Lo que salió al repasar la ROM 13b en la consola. Se tacha lo hecho.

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
- [ ] Una segunda pulsación de ← o →: la primera aparta la esfera y enseña al lado hora,
  fecha y lo demás. En las agujas, la Tierra, la Luna y quizá el sol. El mapa de tarjetas
  sobra o se cambia.
- [ ] Más animaciones.

**Lo demás**

- [x] Un motor de sonido que calcule en la consola lo que cantan los planetas. Las campanas
  y el tictac salen de las mismas fórmulas, pero ya calculados (`tools/gen_sounds.py`): en
  directo gastarían de quince a cuarenta veces más batería y sonarían igual.
- [x] Tictac, bip y tarjetas, encendidos de fábrica.
- [x] Nochevieja, escondida: sin ajuste y siempre puesta. En español con uvas; en inglés,
  cuenta atrás y confeti.
- [ ] Un resplandor hacia dentro, muy suave, en la casilla elegida.

### Por dónde va: la segunda pulsación

Hecho: la interfaz (`src/beside.h`), el cuerpo fino de cifras para la hora grande (`F_LIGHT`)
y los formularios sobre otro color que el de la página (`form_page_on`). No lo usa nada
todavía. Falta, en este orden:

1. `src/beside.c`: los paneles, en los dos idiomas y a 12 y 24 horas. Una columna de unos 71
   píxeles contra el borde (x de 163 a 234, o de 6 a 77), con una raya hacia y = 80; la línea
   que no quepa toma lo que la cara deja a esa altura.
   - Hacia el calendario, **el día**: arriba, alineados al borde, la hora, el número grande,
     el día de la semana y el mes; debajo, sol, luna, semana, día del año y la primera nota.
     En la Luna y en la Tierra, lo que hoy dicen sus esquinas.
   - Hacia las alarmas, **la hora** en grande, la fecha, la ciudad, lo próximo que suena y
     las otras ciudades en una tabla.
2. `gba/aside.c`: la cara se desliza unos 40 píxeles (el cuadrado más; el hexágono menos) y
   el panel sale por bloques, de la página al color. La segunda pulsación lleva a la tarjeta
   de al lado; la contraria devuelve la cara al centro. Donde se deja, se queda: un byte más
   en el guardado, que sigue siendo el de la versión 13.
3. Primero las agujas, que ya saben deslizarse (`HAND_OVER`); luego la Luna y la Tierra, con
   el desplazamiento de la pantalla; y el reloj de sol si queda bien. Dígitos y planetas,
   como están.
4. Las pistas, las fotos y los recorridos del banco, a dos pulsaciones.

Después, el resplandor, y los documentos, las capturas, el vídeo y la ROM.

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

La ROM tiene un tope propio de 4 MB, y la memoria externa está casi llena: las tres copias
de la pantalla ocupan 225 de los 256 KB.

## Lo acordado

- La referencia es Weird Clock de Android 40.40 (`a982a8b`). Fuera quedan el módulo ETA, la
  clave de Play Store y el reloj de un electrón.
- Se trabaja en la rama `claude/amazing-hopper-uv2q0p`, sin pull request mientras no se pida.

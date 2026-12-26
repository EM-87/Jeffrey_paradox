# Maqueta gráfica de Weird Clock para GBA

Una maqueta, no el port. Contesta a una pregunta: ¿se ven bien las esferas de
Weird Clock en los 240×160 de la GBA, y caben en su procesador? Las decisiones
y las conclusiones están en [`../PLAN.md`](../PLAN.md).

El núcleo de dibujo (`src/`) es C99 sin nada de GBA: el mismo código saca las
imágenes en el PC y dibuja en la consola. Todo es aritmética entera (punto
fijo Q8, senos en tabla Q14) con antialias por cobertura.

## Las cinco escenas

| # | Escena | La pregunta |
|---|---|---|
| 1 | Esfera de 160 + panel de 80 | La distribución por defecto: ¿se lee? |
| 2 | Esfera de 160 + subesfera de 80 | ¿Sirve una subesfera de 80 px (reloj mundial, orrery pequeño)? |
| 3 | Dos esferas de 120 | ¿Caben dos esferas iguales? |
| 4 | 24 horas, numerales de 3×5 | ¿Se leen 24 numerales en 160 px? |
| 5 | Hexágono con romanos | ¿Funcionan las formas poligonales y los romanos? |

Las imágenes del PC están en `capturas/escena_*.png` (a 3×, píxel a píxel) y
las de la ROM en mGBA en `capturas/mgba_*.png`.

## Compilar

```bash
make
```

Compila el programa del PC (con AddressSanitizer y UBSan) y deja las cinco
escenas en `build/png/`. Necesita `gcc` y ImageMagick.

```bash
make gba
```

Deja `build/weirdclock_mockup.gba` con la cabecera arreglada por `gbafix`
(arranca en hardware). Necesita `arm-none-eabi-gcc` (en Ubuntu,
`gcc-arm-none-eabi` y `libnewlib-arm-none-eabi`).

```bash
make shots
```

Arranca la ROM en mGBA sobre una pantalla virtual, pulsa botones y guarda
fotos en `build/shots/`. Necesita `mgba-sdl`, `xvfb` y `xdotool`.

## Controles de la ROM

Son de la maqueta, no los de la app (los de la app están en el plan).

| Botón | Hace |
|---|---|
| Izquierda / derecha | Escena anterior / siguiente |
| Arriba / abajo | Tema de la esfera principal |
| A | Segundero a saltos / continuo |
| SELECT | Tiempo a ×1 / ×60, para ver moverse las manecillas |
| START | Enseña u oculta las medidas |
| B | Banco: lo que cuesta un trazo |
| L | Corrección de color: sin, gamma 1,3, 1,6, 2,0 |
| R | Carta de color / vuelta al reloj |

La hora no es la del cartucho: arranca el viernes 18 de diciembre de 2026 a
las 10:09:30 y cuenta los ciclos de la consola.

## Las medidas en pantalla

`MAN 88% PAN 36% C 11% E 239MS` significa:

- **MAN**: el peor fotograma del último segundo redibujando manecillas, en
  % de un fotograma (280.896 ciclos). Más de 100 % es un fotograma perdido.
- **PAN**: lo mismo para el panel (los segundos, o todo al cambiar el minuto).
- **C**: copiar lo cambiado a la pantalla en el borrado vertical.
- **E**: lo que tardó en dibujarse la esfera sin manecillas al entrar en la
  escena o cambiar de tema.

Con corrección, la línea acaba en `G1`, `G2` o `G3`. La corrección se aplica
al copiar a la pantalla (una tabla de 32 entradas por canal, en código ARM en
la RAM interna), así que sube la cifra **C**: unos 30–40 % en vez de 7–13 %.
El fotograma en que se cambia copia la pantalla entera, unos cinco
fotogramas.

La carta (R) tiene rampas de 32 niveles de gris, rojo, verde y azul, los
colores puros, los cuatro colores de página y texto de la app, y los de cada
tema: esfera, aro, marcas, numerales, horaria, minutero, segundero y marca de
alarma. Se ve con la corrección elegida. Sirve para separar lo que hace la
cámara de lo que hace la pantalla.

El banco (B) escribe `PUNTO n BARRA100 m CIC`: los ciclos de un trazo que no
cubre casi nada (lo que cuesta prepararlo) y de una barra de 100 píxeles.

## Archivos

- `src/render.c`: trazos con antialias, siete segmentos, esferas, manecillas.
- `src/font.c`: las fuentes de 5×7 y 3×5, dibujadas a mano.
- `src/scenes.c`: las cinco escenas y sus paneles.
- `src/sintab.h`: tabla de senos, generada por `tools/gen_sintab.py`.
- `host/main.c`: el programa del PC.
- `gba/main.c`: la ROM. Modo 3; la escena sin manecillas y el fotograma que
  se compone viven en la RAM externa, y solo se copian a la pantalla los
  rectángulos que cambian.
- `gba/crt0.s`, `gba/gba.ld`: del port del Tetris (historia de este
  repositorio, commit `d1f252b`), con otro título.
- `tools/gbafix/`: la herramienta de devkitPro para la cabecera (LGPL, ver
  su README).
- `tools/shots.sh`: las fotos en mGBA.

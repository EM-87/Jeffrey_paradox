# Maqueta gráfica de Weird Clock para GBA

Una maqueta, no el port. Contesta a una pregunta: ¿se ven bien las esferas de
Weird Clock en los 240×160 de la GBA, y caben en su procesador? Contestó que sí
([lo que midió](#lo-que-midió)), y así quedó, tal como se midió. El port siguió
por su cuenta: sus decisiones están en [`../PLAN.md`](../PLAN.md).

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

Son de la maqueta, no los del port.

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

## Lo que midió

La maqueta dibuja cinco escenas con el mismo código en el PC (PNG) y
en la GBA (ROM), con las proporciones, colores y tamaños de la app de Android:
- largos y anchos de las manecillas, de `ClockView`;
- colores de `ClockTheme`;
- `DIAL_FILL` de 0,92.

| Escena | PC | mGBA |
|---|---|---|
| Esfera de 160 + panel | ![](capturas/escena_1.png) | ![](capturas/mgba_1_panel.png) |
| Esfera de 160 + subesfera de 80 | ![](capturas/escena_2.png) | |
| Dos esferas de 120 | ![](capturas/escena_3.png) | ![](capturas/mgba_3_dos_de_120.png) |
| 24 horas, numerales de 3×5 | ![](capturas/escena_4.png) | |
| Hexágono romano | ![](capturas/escena_5.png) | ![](capturas/mgba_5_hexagono_claro.png) |

### Cómo dibuja

- **Modo 3:** la pantalla es un mapa de bits RGB555, para que el antialias
  mezcle colores de verdad. Una paleta de 256 colores no puede mezclar un
  segundero rojo sobre un minutero blanco.
- **Dos copias de la pantalla en la RAM externa:** la escena sin manecillas,
  dibujada una vez al entrar o cambiar de tema, y el fotograma que se compone.
- **Cada fotograma solo toca rectángulos:** donde estaba y donde está cada
  manecilla que se movió, y los segundos del panel. Se copian a la pantalla en
  el borrado vertical.
- **El bucle de cada trazo va en código ARM en la RAM interna**, como la IA del
  Tetris.

### Medidas

Tomadas en mGBA 0.10.2 con el contador de ciclos de la consola. **En una GBA
de verdad (EZ-Flash IV, 26-12-2026) coinciden**: escena 1, panel 36 % igual,
esfera 243 ms frente a 239 ms. Las manecillas dieron 46 %; el peor caso
depende del ángulo del segundero, así que la tabla vale para planificar.

| Escena | Manecillas (peor fotograma) | Panel | Esfera al entrar |
|---|---|---|---|
| 1. 160 + panel, a saltos | 88 % | 36 % los segundos, 131 % al cambiar el minuto | 0,24 s |
| 1. Segundero continuo, ×60 | 121 % | | |
| 2. 160 + subesfera de 80 | 70 % | 37 % | 0,32 s |
| 3. Dos de 120 | 73 % | 1 % | 0,31 s |
| 4. 24 horas | 49 % | 36 % | 0,26 s |
| 5. Hexágono | 48 % | 36 % | 0,54 s |

Un trazo cuesta unos **2.600 ciclos de preparación** (casi todo, divisiones
por software: la GBA no tiene instrucción de dividir) y unos **44 ciclos por
píxel**. Con el bucle leído del cartucho en Thumb, en vez de en la RAM interna
en ARM, todo iba entre 1,6 y 2 veces más lento.

Por el camino salieron cuatro trampas que el port tiene que evitar desde el
principio:
- **Divisiones por fila de cada trazo:** costaban 8 fotogramas por tic.
- **Divisiones de 64 bits:** miles de ciclos cada una.
- **Una función que el compilador dejó en el cartucho**, llamada desde la RAM
  interna para cada píxel.
- **Una división por píxel al dibujar el hexágono:** 6 segundos.

Todas están corregidas, y cada corrección se comprobó idéntica píxel a píxel a
la imagen original.

### Conclusiones

**Aspecto:**
- **La esfera de 160 se lee bien** con numerales de 5×7, marcas de minuto y
  las proporciones de Android. Los temas y el hexágono funcionan.
- **Los numerales de 3×5** (24 horas y subesfera) se leen, en el emulador y
  en la consola.
- **Los romanos a 120 px** caben justos.
- **El segundero de la subesfera de 80** es una línea de un píxel.
- **En una GBA SP AGS-101 se ve bien** (tema Medianoche, a simple vista). Se
  lee todo, el rojo del segundero y el cian destacan, y el antialias se ve
  suave.
- **La carta de color** se fotografió en los cuatro modos con tres luces
  (brillo bajo a oscuras, brillo alto a oscuras, brillo alto con la
  habitación iluminada). Conclusiones:
  - **A ojo, la pantalla distingue el primer escalón de la rampa de grises
    (nivel 1 de 31) del negro**, a oscuras con brillo bajo, con la
    habitación iluminada y brillo bajo, y aún mejor con brillo alto. El gris
    azulado y los oscuros fundidos de las fotos son de la cámara, no de la
    pantalla.
  - **Decisión: sin corrección de color y temas tal cual.** La corrección de
    gamma solo junta niveles oscuros en el negro (en las fotos, con gamma
    1,6 y 2,0, la esfera de Medianoche y la página quedan del mismo color),
    así que no se usa.
  - **Para leer fotos de la pantalla:** la carta (R, sin corrección) sirve de
    referencia de calibración de la cámara. Lo que en una foto parezca
    fundido o grisáceo se compara con la carta en la misma luz antes de
    tocar un color.
  - Los colores claros y saturados se ven bien en las tres luces.

**Rendimiento:**
- **Un reloj que marca segundos a saltos cabe:** un fotograma pesado por
  segundo, que no se ve porque no se mueve nada más.
- **Con el segundero continuo a 60 fps, tal como está, no**: va a unos 30 fps.
  En la SP se ve bien y sin fallos, pero para una animación de verdad a
  60 fps (cuerda, muelle) hay margen que ganar.
  Opciones, por orden de rentabilidad:
  1. Dígitos de siete segmentos dibujados una vez y copiados, en vez de
     trazados cada vez: el panel pasaría del 36 % a casi nada.
  2. Tablas de recíprocos en vez de divisiones al preparar cada trazo.
  3. Rectángulos sucios más ajustados: una manecilla en diagonal hoy marca
     todo su cuadrado.
  4. El segundero como sprite afín por hardware: coste cero, pero sin
     antialias.
- **Dibujar la esfera tarda entre un cuarto y medio segundo:** aceptable al
  cambiar ajustes. Si molesta, se mueve a la RAM interna.

**Memoria:**
- **El modo 3 con dos copias en la RAM externa ocupa 150 de sus 256 KB.** Es
  incompatible con el multiboot. Si el multiboot importa, la alternativa es el
  modo 4 (paleta, 38 KB por página) con rampas de color por tinta, o sprites.
  Se decide antes de escribir el renderizador del port.

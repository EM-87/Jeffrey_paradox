# Para retomar el port de Weird Clock a GBA

Pega esto al empezar una sesión nueva cuando la app de Android deje las manos
libres.

---

Vamos a portar Weird Clock (la app de Android de `weird-clock/`) a Game Boy
Advance. Antes de nada:

1. Lee `weird-clock-gba/PLAN.md`: lo decidido (navegación, recortes, hardware,
   distribución de pantalla), lo que midió la maqueta y lo que queda por
   evaluar. Lo que diga ese documento manda sobre lo que recuerdes.
2. Lee `weird-clock-gba/mockup/README.md` y compila la maqueta (`make`,
   `make gba`, `make shots`) para comprobar que el entorno sirve. La maqueta
   es el punto de partida del renderizador: su núcleo es C99 sin nada de GBA,
   con antialias en punto fijo, y lleva corregidas cuatro trampas de
   rendimiento que el plan describe.
3. La versión de referencia de Android es la 40.40 (`a982a8b`). Su código
   Kotlin y sus tests son la especificación: no se reinterpreta, se copia.
   Lo posterior es propio de Android y no se porta.
4. Repasa conmigo los puntos «por decidir» de la navegación y la lista
   «pendiente de evaluar» antes de escribir código del port.

La infraestructura del port del Tetris (`crt0.s`, `gba.ld`, `gbafix`, el
guardado, el CI con mGBA) está en la historia de este repositorio, en el commit
`d1f252b` bajo `tengen_gba_port/`. El Tetris vive ahora en su propio
repositorio.

El port empezó el 26-12-2026. Están hechas las fases 1, 2 y 3 y las alarmas
con guardado de la 4 (`README.md`): faltan los recordatorios y el calendario,
y luego lo siguiente que diga el plan.

Se puede empezar en paralelo con Android: las fases 1 y 2 (RTC, esfera,
cuerda) apenas dependen de lo que cambie allí. Lo que sí depende (alarmas,
calendario, efemérides) se porta desde la versión congelada.

El orden es el de las fases del plan. La primera es el pincho del RTC (en mGBA
y en el cartucho que tengamos) y la esfera básica, porque el RTC es el mayor
riesgo. Cada fase acaba en una ROM que arranca en mGBA, con fotos tomadas como
hace `mockup/tools/shots.sh`.

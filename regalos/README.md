# Regalos

Cosas hechas en ratos libres, fuera de la app.

## Si nadie mira (Navidad de 2026)

Una página con un reloj que lleva un solo electrón dentro. Se abre `si-nadie-mira/index.html` en cualquier navegador.

Un electrón suelto en un anillo de 47,02 mm se deshace en un segundo y vuelve a estar entero cada minuto. Con un campo de
20 femtoteslas por dentro, vuelve una rayita más allá: es un minutero. El anillo de dentro lleva un muón, pesa 207 veces más
y vuelve cada hora: 25,33 mm.

Entre medias está en varios sitios a la vez. Los segundos en que está en treinta son los primos del 7 al 59, más el 1 y el 49.
La página no lo sabe: resuelve la ecuación y pone una luz en cada máximo de la onda.

Con un mando de segundos se ven las manecillas de sus ondas, que giran 1, 4, 9, 16… veces por minuto: cada cuántas repiten el
dibujo es en cuántos sitios está. Al tocar el reloj se mide el electrón y se estropea; «Ponerlo en hora» es volver a empezar.

`node si-nadie-mira/comprobar.js` lo comprueba con el código de la propia página: los tamaños contra las constantes, la onda
contra una suma hecha vuelta a vuelta, los sitios de cada segundo contra la aritmética y el azar de cada mirada.

## La pregunta de Kepler (27 de diciembre de 2026)

Kepler escribió en 1619 que los seis planetas cantan, cada uno según lo que corre visto desde el Sol, y se preguntó si podían
dar un acorde todos juntos más de una vez en la historia del mundo. Se abre `pregunta-de-kepler/index.html`: un reloj de seis
agujas que señalan y cantan esa nota, y que da la hora cuando hay acorde.

Son veinte veces entre el 24 de julio del 3993 a. C., que es cuando él ponía la Creación, y el año 3000. La más pura, el 21 de
octubre del 120 a. C.; la próxima, la noche del 11 al 12 de septiembre de 2075. Cuenta como acorde el que afina mejor que un
piano: ninguna voz a más de 7,82 centésimas de semitono de la tríada pura.

- `partituras.pdf` es una hoja para imprimir: las siete partituras en claves de hoy y dos de los acordes, el más puro y el
  próximo, con la nota de cada planeta. Sale de `partituras.html`.
- `buscar.py` los busca en las órbitas del JPL (hay que bajar `de406.bsp`, 300 MB). `acordes.json` es lo que encontró, hasta 10
  centésimas; `referencia.json`, 400 momentos al azar para comparar.
- `node pregunta-de-kepler/comprobar.js` comprueba la página con su propio código: las notas contra el JPL, los acordes, las
  fechas, la tabla de Kepler, las partituras y las cifras del texto.

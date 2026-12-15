package com.em87.weirdclock

/**
 * The month beside the dial, on a phone lying on its side.
 *
 * "El reloj analógico en horizontal debería mostrar el calendario a
 * pantalla partida, igual que el modo hemisférico en horizontal,
 * calendario a la izquierda, esfera a la derecha, son modos de
 * exposición, buscan más dar buena presencia que ser útiles."
 *
 * The world's desk — see [Desk] — put two round things side by side,
 * which is a phone on its side almost exactly. A dial on its own in the
 * same screen is a circle with a margin either side as wide as itself,
 * and the dial's own family has the thing to fill one with: the month
 * it is in, from the card one swipe away. Half the screen each, the
 * month on the left as the cards lie, and the dial no smaller for it —
 * on its side a phone's half is still as wide as it is tall, or nearly,
 * and the dial was always as large as the shorter side.
 *
 * Like the desk and the clock that takes the screen — see [Bedside] —
 * it is not a setting, and the same three things have to agree: the
 * face, the card, and the screen being wider than it is tall.
 *
 * And since then a stage — see [Stage] — that the digits are on too: a
 * swipe moves the month off and the alarms on beside the dial, and brings
 * the month beside the alarms across the digits.
 */
object Exhibit {

    /**
     * Whether the clock's card is a stage — see [Stage] — given all three:
     * the dial's and the digits', the two faces with a month and alarms to
     * put beside them.
     */
    fun wanted(face: Face, card: Card?, landscape: Boolean): Boolean =
        (face == Face.ANALOG || face == Face.DIGITAL) && card == Card.CLOCK && landscape
}

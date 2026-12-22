package com.em87.weirdclock

/**
 * What a card is on a phone turned on its side.
 *
 * "El calendario en horizontal también debería llevar al modo exposición
 * pero a la card Calendario|Hora. La alarma en horizontal debería llevar a
 * la card Hora|Alarmas, actualmente lleva a una card inesperada de
 * Calendario|Alarma. Por tanto reloj en horizontal, el primer uso debería
 * llevar a la card Hora, y a partir de ahí memoriza la última posición
 * seleccionada, pero el resto de modos llevan a la card que les implica" —
 * of the dial. Of the digits, the month "debería llevar al modo exposición
 * pero a la card Calendario|Alarma", and the alarms already did, "solo que
 * con botón de añadir alarma que no debería estar ahí". Of the world,
 * "desde el orrery, si se pone en horizontal, también se debería entrar al
 * modo exposición".
 *
 * On those three faces the clock's card on its side is put up to be looked
 * at — the dial's and the digits' stage, see [Stage], and the world's
 * desk, see [Desk] — and the month and the alarms are on it already, beside
 * the clock. Their own cards on their side were a month or a list
 * stretched across a screen. So turned over, either of them is the clock's
 * card at the stand that has it on: the month beside the dial, the dial
 * beside the alarms, the month beside the digits' alarms, the sky beside
 * the world, the month beside the sundial on its wall — see [Wall]. Stood
 * up again, the card it was turned from.
 */
object OnItsSide {

    /**
     * The card [card] is on [face] on its side: the clock's, from the month
     * — which every clock's card has beside it on its side — or from the
     * alarms where the clock's card has them on it; itself otherwise.
     */
    fun card(face: Face, card: Card?): Card? = when {
        card == Card.CALENDAR -> Card.CLOCK
        card == Card.ALARM && (face == Face.ANALOG || face == Face.DIGITAL) -> Card.CLOCK
        else -> card
    }

    /**
     * Whether [card] on [face] stands upright whichever way the phone is
     * held, as the watches do: the world's alarms — "las alarmas no
     * deberían ponerse en horizontal" — which have no stage to turn into,
     * the world's clock putting the sky beside it rather than its alarms;
     * and the sundial's hourglass, on the card the alarms have on the
     * others — "cancela el modo horizontal en la card de alarmas" — the
     * sundial's clock putting the month beside it.
     */
    fun upright(face: Face, card: Card?): Boolean =
        (face == Face.HEMISPHERE && card == Card.ALARM) || (face == Face.SUNDIAL && card == Card.HOURGLASS)

    /**
     * Where the stage on [face] stands turned from [from] — null for the
     * clock's own card: the month beside the dial, the dial beside the
     * alarms, the month beside the digits' alarms, and for the clock's own
     * card the digits, or the stand the dial was [left] at — which is the
     * dial alone until a swipe has left it anywhere.
     */
    fun stand(face: Face, from: Card?, left: Int): Int = when {
        face == Face.DIGITAL -> if (from == Card.CALENDAR || from == Card.ALARM) Stage.MONTH_AND_ALARMS else Stage.DIGITS
        from == Card.CALENDAR -> Stage.MONTH_AND_DIAL
        from == Card.ALARM -> Stage.DIAL_AND_ALARMS
        else -> left
    }
}

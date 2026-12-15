package com.em87.weirdclock

/**
 * The exhibit's stands, and where a swipe takes the things on them.
 *
 * "En el modo exposición del digital, haz que se pueda hacer swipe a
 * izquierda o derecha, y siempre aparezca otra card con el calendario a la
 * izquierda y las alarmas a la derecha a pantalla partida como hemos hecho
 * con el analógico, de modo que desde el reloj a pantalla completa swipe a
 * cualquier lado te deje ver fecha y alarma, y swipe a cualquier lado te
 * vuelve a mandar de vuelta al reloj a pantalla completa. En el modo
 * exposición analógico haz que swipe a la izquierda expulse el calendario a
 * la izquierda y la esfera de reloj se centre en pantalla, otro swipe a la
 * izquierda descentraría el reloj hacia la izquierda y entrarían por la
 * derecha las alarmas, teniendo otra pantalla partida, esta vez con reloj y
 * alarmas; pudiendo establecer 3 modos de exposición calendario/reloj, reloj
 * centrado, reloj/alarmas; y lo viceversa swipeando a la derecha."
 *
 * So on a phone on its side — see [Exhibit] — the clock's card is a stage
 * the swipe moves things across, not a page the swipe leaves. The dial has
 * three stands, the month and the dial, the dial alone in the middle, the
 * dial and the alarms: a swipe to the left goes one along, a swipe to the
 * right one back, and past either end there is nothing. The digits have two,
 * the digits and the month beside the alarms, round a loop: either way is
 * the other one.
 *
 * Positions are counted in stands, and may lie between them while a finger
 * is on the glass. What moves, and how far, is worked out here from the
 * position alone, so that a frame of a swipe and a frame of the settling
 * after it are drawn by one rule.
 */
object Stage {

    /** The dial's stands: the month beside it, the dial alone, the alarms beside it. */
    const val MONTH_AND_DIAL = 0
    const val DIAL = 1
    const val DIAL_AND_ALARMS = 2

    /** The digits' stands: the digits, and the month beside the alarms. */
    const val DIGITS = 0
    const val MONTH_AND_ALARMS = 1

    /** Whether [face]'s stands go round, as the digits' do. */
    fun loops(face: Face): Boolean = face == Face.DIGITAL

    /** The last of [face]'s stands. */
    fun last(face: Face): Int = if (face == Face.ANALOG) DIAL_AND_ALARMS else MONTH_AND_ALARMS

    /**
     * Where the dial's three things are moved from where they are laid out
     * — the month over the left half, the dial and the alarms over the
     * right — at [position] on a screen [width] wide, into [out]: the
     * month's, the dial's and the alarms'. The month leaves to the left as
     * the dial comes to the middle, and the alarms come in from the right
     * as the dial goes on to the left half: the dial a quarter of the screen
     * a stand, the other two half of it, so the dial is never under either.
     */
    fun dial(position: Float, width: Float, out: FloatArray) {
        val first = position.coerceIn(0f, 1f)
        val second = (position - 1f).coerceIn(0f, 1f)
        out[0] = -first * width / 2f
        out[1] = -(first + second) * width / 4f
        out[2] = (1f - second) * width / 2f
    }

    /**
     * Where the digits and the card beside them — each laid out across
     * the whole screen — are moved from it at [position], into [out]: the
     * digits' and the card's. The stands go round, so whichever is on the
     * screen at a whole stand leaves the way the finger goes, and the other
     * comes in from the side it left from.
     */
    fun digits(position: Float, width: Float, out: FloatArray) {
        val whole = Math.floor(position.toDouble())
        val along = (position - whole).toFloat()
        val digitsFirst = Math.floorMod(whole.toLong(), 2L) == 0L
        val leaving = -along * width
        val coming = (1f - along) * width
        out[0] = if (digitsFirst) leaving else coming
        out[1] = if (digitsFirst) coming else leaving
    }

    /**
     * Where a swipe that began at the stand [from], let go at [at] going
     * [speed] stands a second, comes to rest. One stand at most, either
     * way: on along the way it was going if it was flung — faster than
     * [fling] — or if it was taken more than half way; otherwise back. Past
     * an end of the dial's stands, nowhere. Round the digits' it may be −1
     * or 2, so that the stage can be moved there the way it was going;
     * [rest] is which stand that is.
     */
    fun settle(face: Face, from: Int, at: Float, speed: Float, fling: Float): Int {
        val moved = at - from
        val way = if (Math.abs(speed) >= fling) {
            // Flung: on the way it was flung, unless that is back to where
            // it began.
            when {
                speed > 0f && moved >= 0f -> 1
                speed < 0f && moved <= 0f -> -1
                else -> 0
            }
        } else if (Math.abs(moved) > 0.5f) {
            if (moved > 0f) 1 else -1
        } else {
            0
        }
        val to = from + way
        return if (loops(face)) to else to.coerceIn(0, last(face))
    }

    /** The stand [at] is, for [face]: round the digits' two, the one it comes to. */
    fun rest(face: Face, at: Int): Int = if (loops(face)) Math.floorMod(at, last(face) + 1) else at

    /**
     * Where a finger may take the stage from the stand [from] on [face]:
     * a stand either way at most, and for the dial not past its ends.
     */
    fun held(face: Face, from: Int, position: Float): Float =
        if (loops(face)) position.coerceIn(from - 1f, from + 1f)
        else position.coerceIn(maxOf(from - 1, 0).toFloat(), minOf(from + 1, last(face)).toFloat())
}

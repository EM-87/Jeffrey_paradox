package com.em87.weirdclock

/**
 * The month beside the alarms, on a phone lying on its side.
 *
 * "En digital en horizontal, permite hacer swipe a una pantalla mixta
 * calendario/alarmas. Me gustaría poder swipear a las alarmas en el modo
 * exposición del reloj analógico también pero ocuparían toda la pantalla
 * y no sé qué más poner a pantalla partida para justificarlo, si se te
 * ocurre algo estoy abierto a ideas."
 *
 * On its side the alarms' card was a list half as tall as before and
 * twice as wide, its rows stretched across a screen with nothing to put in
 * them. The other half has an obvious tenant: the month, which the
 * reminders on that same card are about. So on the digits' stage — see
 * [Stage] — the alarms' card stands as the month on the left half and the
 * alarms on the right, one swipe from the digits.
 *
 * Only there. Beside the dial the stage stands the dial by the alarms,
 * with the month on its other side; the world keeps its solar system where
 * the month would be, and a sundial has no alarms. And the alarms' own
 * card is never on its side now: turned over, it is the stage — see
 * [OnItsSide] — so the month beside the alarms is only ever put up to be
 * looked at, and a day touched on it opens nothing. Not a setting, like
 * the clock that takes the screen — see [Bedside]: it is what the card is
 * on the stage.
 */
object AlarmSplit {

    /** Whether [face] stands a month beside its alarms at all: the digits alone. */
    fun possible(face: Face): Boolean = face == Face.DIGITAL

    /** Whether the month stands beside the alarms, on [face], the screen on its side or not. */
    fun wanted(face: Face, landscape: Boolean): Boolean = landscape && possible(face)
}

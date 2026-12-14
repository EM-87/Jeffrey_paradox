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
 * reminders on that same card are about, and whose days open them. So on
 * its side the alarms' card is the month on the left half and the alarms
 * on the right, one swipe from the digits, as the alarms always were.
 *
 * And it answers the exhibit — see [Exhibit] — where the month already
 * stands on the left half beside the dial. The swipe from it leaves the
 * month where it is and takes the dial away for the alarms: half the
 * screen changes, not all of it, and the half that stays is what both
 * have in common.
 *
 * Only on a face with both a month and alarms: the digits and the dial.
 * The world keeps its solar system on the calendar's card, and a sundial
 * has no alarms. And not a setting, like the clock that takes the screen
 * — see [Bedside]: it is what the card is on its side.
 */
object AlarmSplit {

    /** Whether [face] has a month to stand beside its alarms at all. */
    fun possible(face: Face): Boolean = face.hasCalendar && Card.ALARM in face.cards

    /** Whether the month stands beside the alarms, on [face], the screen on its side or not. */
    fun wanted(face: Face, landscape: Boolean): Boolean = landscape && possible(face)
}

package com.em87.weirdclock

/**
 * The seven cards, and how you get from one to another.
 *
 * They used to be called C-1, C0, C1, S-1, S0 and S1, which are
 * coordinates: the name said where the card was, so moving a card meant
 * renaming it and everything that mentioned it. These names say what each
 * card *is*, and survive being moved.
 *
 * Navigation used to be a page index and a boolean row — clock or
 * chronograph — which worked while the layout really was two rows of
 * three, and cost a special case every time it was not: a flag for
 * diagonal moves, four near-identical "go there" functions, and a leaving
 * card that nothing could name, let alone animate. Here a move is just a
 * card and a direction.
 *
 * Up and down are organisational rather than literal. What matters about
 * this shape is that the stopwatch and the countdown are side by side:
 * with the hourglass sitting between them, going from one to the other
 * meant passing through a third card that had nothing to do with either.
 */
enum class Row { TOP, MIDDLE, BOTTOM }

enum class Direction { UP, DOWN, LEFT, RIGHT }

/**
 * A card's address: which page of the pager it lives on, and which row of
 * that page. Two cards of one face never share an address — the sand and
 * the alarms do, because no face has both.
 *
 * And whether it is [behindADoor]: on the grid, because everything on
 * screen has to be somewhere, but not a place any swipe leads to or
 * from. Such a card is opened by the thing that is its door and left by
 * going back.
 */
enum class Card(val page: Int, val row: Row, val behindADoor: Boolean = false) {
    /**
     * The sand hourglass, a swipe right of the sundial — the only face
     * that has one.
     *
     * Where every other face keeps its alarms, which on a sundial is what
     * it is for. It sat above the clock until the owner of the app asked
     * for it to be reached the way the calendar is: a row away, only its
     * button could get there, and the card jumped up to arrive and down
     * to leave.
     */
    HOURGLASS(Cards.PAGE_RIGHT, Row.MIDDLE),

    /** The month, a swipe left of the clock. */
    CALENDAR(Cards.PAGE_LEFT, Row.MIDDLE),

    /**
     * The weather, behind the sky token on the dial.
     *
     * Above the month, where nothing was, and behind a door: the token
     * is the way in, and the way out is the same token grown large at
     * the top of the card, the clock button under it or the back
     * gesture. Its address puts it over the month, and it is not the
     * month's neighbour — a swipe on the calendar that turned up a
     * weather forecast would be the grid having opinions nobody asked it
     * for.
     */
    WEATHER(Cards.PAGE_LEFT, Row.TOP, behindADoor = true),

    /** The clock, and the card the app opens on. */
    CLOCK(Cards.PAGE_HOME, Row.MIDDLE),

    /** The alarms and reminders, a swipe right of the clock. */
    ALARM(Cards.PAGE_RIGHT, Row.MIDDLE),

    /** The stopwatch, below the clock. */
    STOPWATCH(Cards.PAGE_HOME, Row.BOTTOM),

    /** The countdown — a stopwatch run backwards — beside the stopwatch. */
    REVERSE(Cards.PAGE_RIGHT, Row.BOTTOM);
}

object Cards {

    const val PAGE_LEFT = 0
    const val PAGE_HOME = 1
    const val PAGE_RIGHT = 2

    /** The card the app opens on, and the one every other is a step from. */
    val HOME = Card.CLOCK

    /**
     * The pages this face actually uses, left to right.
     *
     * The pager has always had three, because the app has always had
     * cards on all three. A face can empty one — a sundial has no alarm
     * and no chronograph, so the right-hand page holds nothing at all —
     * and a swipe onto a blank page is worse than a swipe that does
     * nothing. So the pager is built from this rather than from a
     * constant, and a page with nothing on it does not exist.
     *
     * The positions the pager works in are therefore not page numbers any
     * more. [pageAt] and [positionOf] are the two directions of that, and
     * everything that names a card from a swipe or swipes to a named card
     * goes through one of them.
     */
    fun pagesOf(face: Face): List<Int> =
        (PAGE_LEFT..PAGE_RIGHT).filter { page ->
            Card.entries.any { it.page == page && it in face.cards }
        }

    /** Which page the pager's [position] is showing on [face]. */
    fun pageAt(position: Int, face: Face): Int {
        val pages = pagesOf(face)
        if (pages.isEmpty()) return PAGE_HOME
        return pages[position.coerceIn(0, pages.size - 1)]
    }

    /** And which position of the pager a [page] is at, or the nearest. */
    fun positionOf(page: Int, face: Face): Int {
        val pages = pagesOf(face)
        val at = pages.indexOf(page)
        if (at >= 0) return at
        // A page this face has not got: the nearest one it has, so a
        // request to go somewhere impossible lands somewhere sensible
        // rather than out of bounds.
        return pages.indices.minByOrNull { kotlin.math.abs(pages[it] - page) } ?: 0
    }

    /**
     * What lies [direction] of [from] on [face], or null if nothing does.
     *
     * Worked out from the addresses rather than written down as a table:
     * a table can disagree with the layout, and this cannot. The holes are
     * real — there is no card left of the stopwatch, and a swipe that way
     * has to be swallowed rather than carried out.
     *
     * The face is asked because it decides which cards exist at all: a
     * digital clock has no hourglass, so above the clock is one more of
     * those holes rather than a card that has to be hidden after the fact.
     */
    fun neighbour(from: Card, direction: Direction, face: Face): Card? {
        // A card behind a door has no neighbours, in either direction.
        if (from.behindADoor) return null
        val page = from.page + when (direction) {
            Direction.LEFT -> -1
            Direction.RIGHT -> 1
            else -> 0
        }
        val row = from.row.ordinal + when (direction) {
            Direction.UP -> -1
            Direction.DOWN -> 1
            else -> 0
        }
        if (row !in Row.entries.indices) return null
        return face.cards.firstOrNull {
            it.page == page && it.row.ordinal == row && !it.behindADoor
        }
    }

    /** Which card of [row] is on [page] for [face], if that page has one. */
    fun on(page: Int, row: Row, face: Face): Card? =
        face.cards.firstOrNull { it.page == page && it.row == row }

    /**
     * Where a card arriving in place of one in [from] comes from: -1 for
     * above, 1 for below, 0 when the row has not changed and the move is
     * across rather than between.
     */
    fun slideFrom(from: Row, to: Row): Int = to.ordinal.compareTo(from.ordinal)

    /**
     * Where the back gesture goes from [from], or null when there is
     * nowhere further back and the app should close.
     *
     * The app has never answered back at all. Every card is one move from
     * the clock, so the whole of the app's history is one step deep and
     * there is no stack to pop: back is "the clock", and only from the
     * clock itself is it "leave". Falling through to the system meant that
     * anywhere in the app — half way through timing something, with an
     * alarm open — the button between the other two closed it.
     */
    fun back(from: Card): Card? = if (from == HOME) null else HOME
}

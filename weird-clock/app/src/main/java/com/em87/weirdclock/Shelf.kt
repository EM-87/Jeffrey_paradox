package com.em87.weirdclock

/**
 * What has been made of the pictures on the disc, kept in memory to a
 * budget, the one used longest ago let go of first.
 *
 * The stores of the world's pictures each held one thing made of them —
 * the last asked for — because a day decoded is megabytes and a week of
 * them for a gesture that is over in a second seemed a poor trade. It was
 * the wrong one. Turning the world through the hours asked for each hour
 * in turn, and each was decoded and made again from the disc while the
 * world went on wearing the hour before, and then changed all at once when
 * it was ready: "sigue habiendo saltos al girar la esfera mientras las
 * capas cargan… igual habría que precargar las imágenes en ram". What is
 * made of a picture is a byte or four a place at 720 by 360, a quarter of
 * a megabyte to a megabyte; the hours and days the phone keeps come to a
 * few megabytes all told, and are worth keeping made.
 *
 * The same thing is handed back for the same key for as long as it is
 * kept — the globe keeps what it projects against the identity of what it
 * projected — and when two threads make the same thing at once, the first
 * to put it here is the one both are handed.
 */
class Shelf<V : Any>(private val budget: Long, private val weigh: (V) -> Long) {

    private val items = LinkedHashMap<String, V>(16, 0.75f, true)
    private var used = 0L

    @Synchronized
    operator fun get(key: String): V? = items[key]

    /** Keeps [value] under [key], unless something is kept there already: whichever is kept is handed back. */
    @Synchronized
    fun keep(key: String, value: V): V {
        items[key]?.let { return it }
        items[key] = value
        used += weigh(value)
        // Oldest first; the one just kept is the newest, and is the one
        // left when nothing else is.
        val oldest = items.entries.iterator()
        while (used > budget && items.size > 1 && oldest.hasNext()) {
            val gone = oldest.next()
            used -= weigh(gone.value)
            oldest.remove()
        }
        return value
    }

    @Synchronized
    fun clear() {
        items.clear()
        used = 0L
    }

    /** How many things are kept. */
    @get:Synchronized
    val size: Int
        get() = items.size
}

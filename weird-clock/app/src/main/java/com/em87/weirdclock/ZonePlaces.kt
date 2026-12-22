package com.em87.weirdclock

import android.content.Context

/**
 * Where each time zone's city is.
 *
 * A city on this clock's world clock is a time zone and nothing else, and
 * the globe wants to put a dot on it. The IANA time zone database says
 * where each zone's principal place is, in zone.tab, and which older names
 * are links to which zone; res/raw/zone_places.txt is those two things
 * together, every zone and every link with the place of the zone it leads
 * to, taken from the database's 2026f release, which is in the public
 * domain. A zone the table does not have — one newer than that release,
 * on a phone whose own database is — gets no dot, and nothing else is lost.
 */
object ZonePlaces {

    /** A place, in degrees: north and east positive. */
    data class Place(val lat: Double, val lon: Double)

    @Volatile
    private var table: Map<String, Place>? = null

    /** Where the city of [tzId] is, or null for a zone with no city in the database. */
    fun of(context: Context, tzId: String): Place? {
        val all = table ?: read(context).also { table = it }
        return all[tzId] ?: GREENWICH.takeIf { tzId in UNIVERSAL }
    }

    /** Where universal time is kept, for a world clock with it on: the zone has no city and the database no place for it. */
    private val GREENWICH = Place(51.4769, 0.0)

    private val UNIVERSAL = setOf("UTC", "GMT", "UCT", "Zulu", "Universal", "Greenwich", "Etc/UTC", "Etc/GMT", "Etc/UCT", "Etc/Universal", "Etc/Greenwich")

    private fun read(context: Context): Map<String, Place> {
        val map = HashMap<String, Place>(1024)
        context.resources.openRawResource(R.raw.zone_places).bufferedReader().useLines { lines ->
            for (line in lines) {
                if (line.isEmpty() || line[0] == '#') continue
                val parts = line.split(' ')
                if (parts.size != 3) continue
                map[parts[0]] = Place(parts[1].toDouble(), parts[2].toDouble())
            }
        }
        return map
    }
}

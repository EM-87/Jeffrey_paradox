package com.em87.weirdclock

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.Location
import android.os.BatteryManager
import androidx.preference.PreferenceManager
import java.io.File

/**
 * Where the phone lives: the place it comes back to, night after night.
 *
 * "Determinación de un lugar de residencia por repetitividad y radio
 * máximo de desplazamiento, usa todos los patrones oscuros que conozcas
 * para determinar esto puesto que no saldrá de la app jamás y es solo para
 * aportar precisión al resto de funciones como atardecer/anochecer y modo
 * hemisférico… quizás se pueda determinar un nighttime cluster, o detectar
 * el wifi doméstico por BSSID, o inmovilidad prolongada, conexión al
 * cargador…"
 *
 * What it goes on, none of it sent anywhere: every fix the phone
 * already had when the clock was looked at — see [Whereabouts.lastKnown]
 * — and every fix any other app paid for while the clock was in front,
 * through the passive provider, which costs no radio of ours; the hour of
 * the night each fell in; whether the phone was on its charger then, and
 * whether it had been lying still; and which network it was on — the
 * access point's own address when the phone lets that be read, which it
 * does only with precise location allowed, and otherwise what the network
 * says about itself, its router's addresses and its name servers — kept
 * only as a hash salted with a number made on this phone.
 *
 * What is kept of all that is another matter, and is as little as will
 * do: no fix, ever, but the few places it has slept at, to within a block,
 * and a place nobody goes back to in thirty days is struck out — see
 * [Places]. It lies where no backup takes it — see [Castle].
 *
 * What it does not go on: what other apps keep of where the phone has
 * been, which Android lets no app read of another's; and anybody who sells
 * where people are.
 *
 * How it decides: each fix is a guess at being at home, starting from how
 * likely anybody is to be at home at that hour — [byHour] — and moved by
 * the charger and the stillness, as odds. A fix falls in a place when it
 * lies within [RADIUS_M], the radius a household moves about in, of the
 * place's middle, widened by how sure both are of where they are, so that
 * a coarse fix two kilometres wide and one from a satellite are each held
 * to what they can say. A place scores for every night it was slept at — a
 * day, noon to noon, whose best guess is there and is [NIGHT_P] or more —
 * that guess, halved for every [HALF_LIFE_DAYS] it is in the past, so that
 * a move is followed in a few weeks; where the phone spends its days
 * scores nothing, however often, and is not kept at all.
 * Home is the place that scores most, if it has been slept at on
 * [MIN_NIGHTS] nights at least, and scores half as much again as the
 * next: two places much alike are no answer. Its middle is the mean
 * of its fixes on the ellipsoid, each weighed by how surely it was at home
 * and how sharp it is, to the nearest hundred metres. And its network,
 * once one has been seen there on two nights and hardly anywhere else,
 * says the phone is at home without a fix at all.
 *
 * What it is for: where the app works from — see [where]. A fresh fix
 * away from home is where the phone is; one at home, or none but the
 * home network, is home, its best estimate, rather than the last coarse
 * fix or a stale one from a trip. And on the home network the glass sees
 * the room, not the sky — see [Surroundings.indoors].
 */
internal object Residence {

    /**
     * One fix of where the phone was, and what else was true then: when,
     * in milliseconds; where and how sure, in metres; the local clock's
     * offset from UTC then, in minutes; whether it was on its charger and
     * whether it had been lying still — null where that is not known, for a
     * fix the phone already had from before we looked — and which network
     * it was on, as a hash, nought for none or not known.
     */
    class Sighting(
        val atMs: Long,
        val latitude: Double,
        val longitude: Double,
        val accuracyM: Double,
        val offsetMin: Int,
        val charging: Boolean?,
        val still: Boolean?,
        val network: Long
    ) {
        /** The hour of the day, local, with its fraction. */
        val hour: Double
            get() = Math.floorMod(atMs + offsetMin * 60_000L, DAY_MS) / HOUR_MS.toDouble()

        /** Which day it falls in, noon to noon, local: a night is one day. */
        val day: Long
            get() = Math.floorDiv(atMs + offsetMin * 60_000L - DAY_MS / 2, DAY_MS)
    }

    /**
     * A place the phone comes back to: its middle and how sure of it, in
     * metres; on how many days it was slept at; and its score.
     */
    class Place(
        val latitude: Double,
        val longitude: Double,
        val accuracyM: Double,
        val nights: Int,
        val score: Double
    )

    /** What has been learnt: home, if anywhere is, its networks, the place nearest to being it, and of how many. */
    class Learned(val home: Place?, val networks: Set<Long>, val best: Place?, val count: Int)

    /** Why the app is working from where it is — see [where]. */
    enum class Why { FIX, HOME, HOME_NETWORK }

    class Choice(val latitude: Double, val longitude: Double, val why: Why)

    // ------------------------------------------------------------ the odds

    /**
     * How likely anybody is to be at home at [hour], local time: most of
     * all at half past three in the morning, least at half past three in
     * the afternoon — 0.97 and 0.43, a curve shaped after how time-use
     * surveys find people's days to go, not fitted to any one of them.
     */
    fun byHour(hour: Double): Double = 0.70 + 0.27 * Math.cos(2.0 * Math.PI * (hour - 3.5) / 24.0)

    /** Whether [hour] is the evening, night or early morning, when a phone on its charger is most likely on a bedside table. */
    private fun nightHour(hour: Double): Boolean = hour >= 20.0 || hour < 8.0

    /**
     * How likely [s] was taken at home: [byHour]'s odds, times how much
     * more often a phone is on its charger, or lies still, at home than
     * elsewhere — estimates, not measurements: [CHARGING_NIGHT],
     * [CHARGING_DAY], [NOT_CHARGING], [STILL], [MOVING].
     */
    fun atHome(s: Sighting): Double {
        val prior = byHour(s.hour)
        var logit = Math.log(prior / (1.0 - prior))
        s.charging?.let { on ->
            logit += Math.log(if (!on) NOT_CHARGING else if (nightHour(s.hour)) CHARGING_NIGHT else CHARGING_DAY)
        }
        s.still?.let { still -> logit += Math.log(if (still) STILL else MOVING) }
        return 1.0 / (1.0 + Math.exp(-logit))
    }

    // ------------------------------------------------------- the ellipsoid

    /**
     * How far apart two points are along the ground, in metres, on the
     * WGS-84 ellipsoid: Vincenty's inverse formula, iterated on the
     * longitude difference on the auxiliary sphere to a part in 10¹²; for
     * the two nearly opposite points where it does not settle, the great
     * circle of the mean radius instead.
     */
    fun distanceM(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val l = Math.toRadians(lon2 - lon1)
        val u1 = Math.atan((1.0 - F) * Math.tan(Math.toRadians(lat1)))
        val u2 = Math.atan((1.0 - F) * Math.tan(Math.toRadians(lat2)))
        val sinU1 = Math.sin(u1)
        val cosU1 = Math.cos(u1)
        val sinU2 = Math.sin(u2)
        val cosU2 = Math.cos(u2)
        var lambda = l
        repeat(200) {
            val sinLambda = Math.sin(lambda)
            val cosLambda = Math.cos(lambda)
            val sinSigma = Math.hypot(cosU2 * sinLambda, cosU1 * sinU2 - sinU1 * cosU2 * cosLambda)
            if (sinSigma == 0.0) return 0.0
            val cosSigma = sinU1 * sinU2 + cosU1 * cosU2 * cosLambda
            val sigma = Math.atan2(sinSigma, cosSigma)
            val sinAlpha = cosU1 * cosU2 * sinLambda / sinSigma
            val cos2Alpha = 1.0 - sinAlpha * sinAlpha
            // On the equator the middle of the line is everywhere.
            val cos2SigmaM = if (cos2Alpha == 0.0) 0.0 else cosSigma - 2.0 * sinU1 * sinU2 / cos2Alpha
            val c = F / 16.0 * cos2Alpha * (4.0 + F * (4.0 - 3.0 * cos2Alpha))
            val previous = lambda
            lambda = l + (1.0 - c) * F * sinAlpha *
                (sigma + c * sinSigma * (cos2SigmaM + c * cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM)))
            if (Math.abs(lambda - previous) < 1e-12) {
                val uu = cos2Alpha * (A * A - B * B) / (B * B)
                val bigA = 1.0 + uu / 16384.0 * (4096.0 + uu * (-768.0 + uu * (320.0 - 175.0 * uu)))
                val bigB = uu / 1024.0 * (256.0 + uu * (-128.0 + uu * (74.0 - 47.0 * uu)))
                val deltaSigma = bigB * sinSigma * (
                    cos2SigmaM + bigB / 4.0 * (
                        cosSigma * (-1.0 + 2.0 * cos2SigmaM * cos2SigmaM) -
                            bigB / 6.0 * cos2SigmaM * (-3.0 + 4.0 * sinSigma * sinSigma) *
                            (-3.0 + 4.0 * cos2SigmaM * cos2SigmaM)
                        )
                    )
                return B * bigA * (sigma - deltaSigma)
            }
        }
        // Nearly antipodal: the great circle on the mean radius.
        val p1 = Math.toRadians(lat1)
        val p2 = Math.toRadians(lat2)
        val h = Math.pow(Math.sin((p2 - p1) / 2.0), 2.0) + Math.cos(p1) * Math.cos(p2) * Math.pow(Math.sin(l / 2.0), 2.0)
        return 2.0 * MEAN_RADIUS * Math.asin(Math.min(1.0, Math.sqrt(h)))
    }

    /**
     * The middle of [points] weighed by [weights], on the ellipsoid: each
     * point taken to the earth's centred axes, their weighted mean — a
     * little inside the ground, by the square of their spread over twice
     * the earth's radius — and the latitude and longitude of the ground
     * straight above it, the latitude by iterating the height away.
     */
    fun centre(points: List<Sighting>, weights: DoubleArray): DoubleArray {
        var x = 0.0
        var y = 0.0
        var z = 0.0
        var sum = 0.0
        for ((i, p) in points.withIndex()) {
            val phi = Math.toRadians(p.latitude)
            val lam = Math.toRadians(p.longitude)
            val n = A / Math.sqrt(1.0 - E2 * Math.sin(phi) * Math.sin(phi))
            val w = weights[i]
            x += w * n * Math.cos(phi) * Math.cos(lam)
            y += w * n * Math.cos(phi) * Math.sin(lam)
            z += w * n * (1.0 - E2) * Math.sin(phi)
            sum += w
        }
        x /= sum
        y /= sum
        z /= sum
        val lon = Math.atan2(y, x)
        val p = Math.hypot(x, y)
        var phi = Math.atan2(z, p * (1.0 - E2))
        repeat(8) {
            val n = A / Math.sqrt(1.0 - E2 * Math.sin(phi) * Math.sin(phi))
            val h = p / Math.cos(phi) - n
            phi = Math.atan2(z, p * (1.0 - E2 * n / (n + h)))
        }
        return doubleArrayOf(Math.toDegrees(phi), Math.toDegrees(lon))
    }

    // ------------------------------------------------------------ the places

    /** How far [s] may be from a place's middle and still be there: the radius a household moves in, widened by how sure both are. */
    fun reach(placeAccuracy: Double, s: Sighting): Double = RADIUS_M + Math.hypot(placeAccuracy, s.accuracyM)

    /** What [places] say, on [today] — see the top of this file. */
    fun learn(places: Places, today: Long): Learned {
        val spots = places.spots.sortedByDescending { it.scoreOn(today) }
        fun place(spot: Places.Spot) = Place(spot.latitude, spot.longitude, spot.accuracyM, spot.nights, spot.scoreOn(today))
        val first = spots.firstOrNull() ?: return Learned(null, emptySet(), null, 0)
        val next = spots.getOrNull(1)
        val home = first.nights >= MIN_NIGHTS && (next == null || first.scoreOn(today) >= RUNNER_UP * next.scoreOn(today))
        val best = place(first)
        return Learned(best.takeIf { home }, if (home) homeNetworks(first) else emptySet(), best, spots.size)
    }

    /**
     * The home's own networks: each one seen there on [NETWORK_NIGHTS]
     * nights or more, with [NETWORK_SHARE] of all the days it was seen on
     * there.
     */
    private fun homeNetworks(home: Places.Spot): Set<Long> = home.nets
        .filter { it.nights >= NETWORK_NIGHTS && it.days >= NETWORK_SHARE * (it.days + it.elsewhere) }
        .map { it.hash }
        .toSet()

    /**
     * Where the app works from, given what has been learnt, the newest
     * [fix] the phone has, if any, and the network it is on [networkNow]:
     * a fresh fix away from home is where the phone is; one within reach of
     * home is home, whose middle is surer than any one fix; with no fresh
     * fix, the home network says home; then whatever fix there is, home
     * again if it is within reach of it; and with none, home if there is
     * one, or nothing.
     */
    fun where(learned: Learned, fix: Sighting?, nowMs: Long, networkNow: Long): Choice? {
        val home = learned.home
        fun at(place: Place, why: Why) = Choice(place.latitude, place.longitude, why)
        fun atHome(s: Sighting) = home != null &&
            distanceM(home.latitude, home.longitude, s.latitude, s.longitude) <= reach(home.accuracyM, s)
        if (fix != null && nowMs - fix.atMs <= FRESH_MS) {
            return if (atHome(fix)) at(home!!, Why.HOME) else Choice(fix.latitude, fix.longitude, Why.FIX)
        }
        if (home != null && networkNow != 0L && networkNow in learned.networks) return at(home, Why.HOME_NETWORK)
        if (fix != null) return if (atHome(fix)) at(home!!, Why.HOME) else Choice(fix.latitude, fix.longitude, Why.FIX)
        return home?.let { at(it, Why.HOME) }
    }

    /**
     * Whether the phone is at home now, on the evidence of now rather than
     * of habit — unlike [where], which works from home when nothing else
     * is known. On one of the home's own networks: yes — by the
     * [network] it was learnt by, or by its [link], what the network says
     * of itself, which is all the phone says of it from behind: one the
     * home's networks were learnt as, or one seen [links] with one of
     * them. Otherwise a [fix] of the last [NOW_MS] says, within reach of
     * home or not. Otherwise nothing does, and nor does anything without
     * a home learnt: null.
     */
    fun atHomeNow(learned: Learned, fix: Sighting?, nowMs: Long, network: Long, link: Long, links: Set<Long>): Boolean? {
        val home = learned.home ?: return null
        if (network != 0L && network in learned.networks) return true
        if (link != 0L && (link in learned.networks || link in links)) return true
        if (fix != null && Math.abs(nowMs - fix.atMs) <= NOW_MS) {
            return distanceM(home.latitude, home.longitude, fix.latitude, fix.longitude) <= reach(home.accuracyM, fix)
        }
        return null
    }

    // ------------------------------------------------------------- the phone

    /** Whether it is to learn at all: a switch in the settings, on unless turned off, and turning it off forgets. */
    fun learning(context: Context): Boolean =
        PreferenceManager.getDefaultSharedPreferences(context).getBoolean(Prefs.RESIDENCE, true)

    /** Everything it had learnt, gone, and the salt with it, so that nothing learnt from now on can be told to be of the same networks. */
    fun forget(context: Context) {
        synchronized(this) {
            Castle.raze(context)
            for (name in listOf(SALT_FILE) + BEFORE) File(context.noBackupFilesDir, name).delete()
            kept = null
            learnt = null
            newest = null
            book(context, System.currentTimeMillis())
        }
    }

    /**
     * When the phone last moved, by the clock that counts sleep, or nought
     * when nothing has been watching: see [moved] and [unwatched].
     */
    @Volatile
    private var stillSince = 0L

    /** The phone has just been moved — told by whatever is watching it, at [elapsedMs]. */
    fun moved(elapsedMs: Long) {
        stillSince = elapsedMs
    }

    /** And nothing is watching it any more. */
    fun unwatched() {
        stillSince = 0L
    }

    /** Whether it has lain still for [STILL_MS] by [elapsedMs], or null when nothing has been watching. */
    fun stillAt(elapsedMs: Long): Boolean? = stillSince.takeIf { it > 0L }?.let { elapsedMs - it >= STILL_MS }

    /** Whether the phone is on its charger, from the battery's last word, which needs no permission. */
    fun charging(context: Context): Boolean? = try {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, -1)?.takeIf { it >= 0 }?.let { it != 0 }
    } catch (e: RuntimeException) {
        null
    }

    /**
     * Which network the phone is on now, as a salted hash, or nought for
     * none, or one that is not a building's — a phone's mobile data is the
     * same wherever it goes. The access point's address when the phone
     * will say it; otherwise what the network says of itself: the routers
     * it goes out through, its name servers, the server that gave it its
     * address and its domain.
     */
    fun networkNow(context: Context): Long = networkForTest ?: try {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val net = cm?.activeNetwork
        if (cm == null || net == null || !building(cm.getNetworkCapabilities(net))) {
            0L
        } else {
            val said = accessPoint(context) ?: cm.getLinkProperties(net)?.let { said(it) }
            if (said == null || said == NOTHING_SAID) 0L else hash(context, said)
        }
    } catch (e: RuntimeException) {
        0L
    }

    /**
     * Which network the phone is on now, by what the network says of itself
     * alone, never by its access point — see [networkNow] — salted and
     * hashed, nought for none: what can be told from behind, where the
     * phone does not say which access point it is on. Nor, to an app
     * behind whose network it is holding back, which network is the one in
     * use: then whichever building's network the phone is on.
     */
    @Suppress("DEPRECATION")
    fun linkNow(context: Context): Long = linkForTest ?: try {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val all = cm?.let { listOfNotNull(it.activeNetwork) + it.allNetworks }.orEmpty()
            .filter { building(cm?.getNetworkCapabilities(it)) }
        // The building's own rather than a tunnel through it, which says
        // what the far end of the tunnel is.
        val net = all.firstOrNull {
            cm?.getNetworkCapabilities(it)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN) == false
        } ?: all.firstOrNull()
        val said = net?.let { cm?.getLinkProperties(it) }?.let { said(it) }
        if (said == null || said == NOTHING_SAID) 0L else hash(context, said)
    } catch (e: RuntimeException) {
        0L
    }

    /** Whether [caps] are a building's network — its wireless or its cable — rather than the phone's own. */
    private fun building(caps: android.net.NetworkCapabilities?): Boolean = caps != null && (
        caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_ETHERNET)
        )

    /** What a network says of itself: the routers it goes out through, its name servers, the server that gave the address and its domain. */
    private fun said(lp: android.net.LinkProperties): String {
        val gates = lp.routes.filter { it.isDefaultRoute }.mapNotNull { it.gateway?.hostAddress }.sorted()
        val names = lp.dnsServers.mapNotNull { it.hostAddress }.sorted()
        val dhcp = if (android.os.Build.VERSION.SDK_INT >= 30) lp.dhcpServerAddress?.hostAddress else null
        return "net|" + gates.joinToString(",") + "|" + names.joinToString(",") + "|" + (dhcp ?: "") + "|" + (lp.domains ?: "")
    }

    /** What a network that says nothing of itself says. */
    private const val NOTHING_SAID = "net||||"

    /** The access point's address, where the phone lets it be read: with precise location allowed and on. */
    @Suppress("DEPRECATION")
    private fun accessPoint(context: Context): String? = try {
        val wifi = context.applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
        wifi?.connectionInfo?.bssid?.takeIf { it.isNotEmpty() && it != "02:00:00:00:00:00" }?.let { "ap|$it" }
    } catch (e: RuntimeException) {
        null
    }

    /** [text] hashed with this phone's own salt: SHA-256, its first eight bytes, never nought. */
    private fun hash(context: Context, text: String): Long {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(salt(context))
        val bytes = digest.digest(text.toByteArray(Charsets.UTF_8))
        var v = 0L
        for (i in 0 until 8) v = (v shl 8) or (bytes[i].toLong() and 0xFF)
        return if (v == 0L) 1L else v
    }

    /** The salt, made once on this phone and kept beside what it salts. */
    private fun salt(context: Context): ByteArray {
        val f = File(context.noBackupFilesDir, SALT_FILE)
        if (f.isFile && f.length() == 16L) return f.readBytes()
        val made = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        f.writeBytes(made)
        return made
    }

    /**
     * Looks at [location], taken as at [nowMs]: with the charger, the
     * stillness and the network of now when it is a fix of now — within
     * [CUE_MS] — and without them when it is one the phone had from
     * before. What it says goes into the places and the fix is let go — see
     * [Places.add]: only the newest is remembered, and only for as long as
     * the app is running, to say whether the phone is at home this minute
     * and so that no fix is looked at twice; nor is one within [CUE_MS] of
     * the last when it is no further from it than it can tell. One older
     * than anything is kept for, or from later than now, is a clock set
     * wrong, and says nothing; and nor does any while the phone's own has
     * been put somewhere by hand, when three in the morning may be tea.
     */
    fun note(context: Context, location: Location, nowMs: Long = System.currentTimeMillis()) {
        if (!learning(context) || trueNow(context, nowMs) != nowMs) return
        if (location.time - nowMs > CUE_MS || nowMs - location.time > Places.KEEP_DAYS * DAY_MS) return
        val fresh = nowMs - location.time in 0..CUE_MS
        val s = Sighting(
            location.time,
            location.latitude,
            location.longitude,
            accuracyOf(location),
            java.util.TimeZone.getDefault().getOffset(location.time) / 60_000,
            if (fresh) charging(context) else null,
            if (fresh) stillAt(android.os.SystemClock.elapsedRealtime()) else null,
            if (fresh) networkNow(context) else 0L
        )
        synchronized(this) {
            val last = newest
            if (last != null) {
                if (s.atMs <= last.atMs) return
                if (s.atMs - last.atMs < CUE_MS &&
                    distanceM(last.latitude, last.longitude, s.latitude, s.longitude) <= maxOf(s.accuracyM, last.accuracyM)
                ) return
            }
            newest = s
            val places = load(context)
            val gone = places.expire(dayOf(nowMs))
            if (places.add(s) || gone) save(context, places, nowMs)
        }
    }

    /**
     * What time it is, for counting thirty days: [nowMs], the phone's
     * clock, unless that has been put somewhere else by hand. People do,
     * to see what a clock does at Christmas, and to go a month ahead and
     * back would have cost them everything it had learnt. Then it is what
     * the clock would have said, by the count the phone keeps from when it
     * was started, which nobody can set — for a week, after which a clock
     * still where it was put is believed; and until the phone is started
     * again, when there is no telling.
     */
    private fun trueNow(context: Context, nowMs: Long): Long {
        val own = context.getSharedPreferences(IftttStore.FILE, Context.MODE_PRIVATE)
        val up = android.os.SystemClock.elapsedRealtime()
        val boots = global(context, android.provider.Settings.Global.BOOT_COUNT, 0)
        // When the phone was started, by its clock as it is and as it was.
        val now = nowMs - up
        val was = own.getLong(STARTED, now)
        val moved = own.getInt(STARTS, boots) == boots && Math.abs(now - was) > DAY_MS
        if (moved && global(context, android.provider.Settings.Global.AUTO_TIME, 1) == 0) {
            val since = own.getLong(MOVED, -1L)
            if (since < 0L) own.edit().putLong(MOVED, up).apply()
            if (since < 0L || up - since <= BELIEVED_MS) return was + up
        }
        if (Math.abs(now - was) > SET_MS || !own.contains(STARTED) || own.contains(MOVED) || own.getInt(STARTS, -1) != boots) {
            own.edit().putLong(STARTED, now).putInt(STARTS, boots).remove(MOVED).apply()
        }
        return nowMs
    }

    private fun global(context: Context, name: String, or: Int): Int =
        android.provider.Settings.Global.getInt(context.contentResolver, name, or)

    /** Which day [nowMs] is in, noon to noon, by the phone's own zone — see [Sighting.day]. */
    private fun dayOf(nowMs: Long): Long =
        Math.floorDiv(nowMs + java.util.TimeZone.getDefault().getOffset(nowMs) - DAY_MS / 2, DAY_MS)

    /** [places] written down, or with none left, nothing; and the day the next is to be struck out booked. */
    private fun save(context: Context, places: Places, nowMs: Long) {
        if (places.spots.isEmpty()) Castle.raze(context) else Castle.keep(context, places.written())
        learnt = null
        book(context, nowMs)
    }

    /**
     * Strikes out whatever nobody has gone back to in thirty days, and
     * books the next look. Asked for when the phone starts, when a new
     * build of the app is put on it, when its clock is set, and on the day
     * itself — see [RearmReceiver] — so that it is done whether or not the
     * clock is ever opened again.
     */
    fun expire(context: Context, nowMs: Long = System.currentTimeMillis()) {
        synchronized(this) {
            val places = load(context)
            if (places.expire(dayOf(trueNow(context, nowMs)))) save(context, places, nowMs) else book(context, nowMs)
        }
    }

    /**
     * One look, on the first day anything falls due, or none: the kind of
     * alarm that neither wakes the phone nor is kept to the minute, since
     * nothing hangs on the hour; and by the count from when the phone was
     * started rather than by its clock, so that putting that ahead does not
     * bring it on. Starting the phone again loses it, and books it again.
     */
    private fun book(context: Context, nowMs: Long) {
        val manager = context.getSystemService(android.app.AlarmManager::class.java) ?: return
        val look = android.app.PendingIntent.getBroadcast(
            context, LOOK_REQUEST, Intent(context, RearmReceiver::class.java).setAction(ACTION_THIRTY_DAYS),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        val due = kept?.due() ?: return manager.cancel(look)
        val wait = (startOf(due) - trueNow(context, nowMs)).coerceAtLeast(HOUR_MS)
        manager.set(android.app.AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + wait, look)
    }

    /** When [day] starts, which is at noon — see [dayOf]. */
    private fun startOf(day: Long): Long {
        val noon = day * DAY_MS + DAY_MS / 2
        return noon - java.util.TimeZone.getDefault().getOffset(noon)
    }

    /** How sure a fix is, in metres: what it says, or a coarse fix's two kilometres when it says nothing. */
    private fun accuracyOf(location: Location): Double =
        if (location.hasAccuracy() && location.accuracy > 0f) location.accuracy.toDouble() else UNKNOWN_ACCURACY_M

    /** What has been learnt, worked out again only when something new was noted, or an hour has gone by. */
    fun learned(context: Context, nowMs: Long = System.currentTimeMillis()): Learned = synchronized(this) {
        learnt?.takeIf { nowMs - learntAt in 0 until LEARNT_MS } ?: run {
            val places = load(context)
            val today = dayOf(trueNow(context, nowMs))
            if (places.expire(today)) save(context, places, nowMs)
            learn(places, today).also {
                learnt = it
                learntAt = nowMs
            }
        }
    }

    /**
     * Where the app should work from, given the newest [fix] the phone has
     * — see [where] — or the fix itself when it is not to learn.
     */
    fun choose(context: Context, fix: Location?, nowMs: Long = System.currentTimeMillis()): Choice? {
        val s = fix?.let { Sighting(it.time, it.latitude, it.longitude, accuracyOf(it), 0, null, null, 0L) }
        if (!learning(context)) return s?.let { Choice(it.latitude, it.longitude, Why.FIX) }
        val learned = learned(context, nowMs)
        val network = networkNow(context)
        if (network in learned.networks) visit(context, learned, nowMs)
        return where(learned, s, nowMs, network)
    }

    /**
     * The phone is at home, by its network, fix or no fix: a visit like
     * any other, or a phone with its location turned off would forget in
     * thirty days a home it goes back to every night.
     */
    private fun visit(context: Context, learned: Learned, nowMs: Long) = synchronized(this) {
        val places = load(context)
        val today = dayOf(trueNow(context, nowMs))
        var any = false
        for (spot in places.spots) for (net in spot.nets) {
            if (net.hash !in learned.networks || spot.lastDay >= today && net.lastDay >= today) continue
            spot.lastDay = maxOf(spot.lastDay, today)
            net.lastDay = maxOf(net.lastDay, today)
            any = true
        }
        if (any) save(context, places, nowMs)
    }

    /** Whether the phone is on its home's own network now. */
    fun onHomeNetwork(context: Context): Boolean {
        if (!learning(context)) return false
        val networks = learned(context).networks
        if (networks.isEmpty()) return false
        val now = networkNow(context)
        return now != 0L && now in networks
    }

    /**
     * Whether the phone is at home now, on the evidence of now — see the
     * pure [atHomeNow]: from the network it is on, by either of its two
     * names, and from the newest fix looked at since the app was started,
     * which is the clock's own last look round. Null when it is not
     * learning, or has no home, or nothing of now says.
     */
    fun atHomeNow(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean? {
        if (!learning(context)) return null
        val learned = learned(context, nowMs)
        if (learned.home == null) return null
        val network = networkNow(context)
        val link = linkNow(context)
        val links = links(context, learned)
        if (atHomeNow(learned, null, nowMs, network, link, links) == true) visit(context, learned, nowMs)
        return atHomeNow(learned, newest, nowMs, network, link, links)
    }

    /**
     * Notes, with the clock in front, what the home's network says of
     * itself: when the phone says which access point it is on and that is
     * one of the home's networks, the link it is on is kept beside it —
     * see [linkNow] — so that from behind, where the phone will not say
     * which access point it is on, the home is still known by it. Kept as
     * long as the network it was seen with is one of the home's.
     */
    fun noteLink(context: Context) {
        if (!learning(context)) return
        val network = networkNow(context)
        if (network == 0L || network !in learned(context).networks) return
        val link = linkNow(context)
        if (link == 0L) return
        synchronized(this) {
            val places = load(context)
            var any = false
            for (net in places.spots.flatMap { it.nets }) {
                if (net.hash != network || link in net.links) continue
                net.links.add(link)
                while (net.links.size > Places.MOST_LINKS) net.links.removeAt(0)
                any = true
            }
            if (any) save(context, places, System.currentTimeMillis())
        }
    }

    /** What [learned]'s home networks have said of themselves — see [noteLink]. */
    private fun links(context: Context, learned: Learned): Set<Long> = synchronized(this) {
        load(context).spots.flatMap { it.nets }.filter { it.hash in learned.networks }.flatMap { it.links }.toSet()
    }

    private var kept: Places? = null
    private var learnt: Learned? = null
    private var learntAt = 0L

    /** The last fix looked at, while the app runs: nothing writes it down. */
    private var newest: Sighting? = null

    /** The places, read once and kept. */
    private fun load(context: Context): Places = kept ?: run {
        val places = fromBefore(context) ?: Castle.open(context)?.let { Places.read(it) } ?: Places()
        kept = places
        places
    }

    /**
     * What a build before the thirty days left behind, if it is still
     * there: every fix of four months, to the centimetre. What they come to
     * is kept, as little of it as there would have been, and they go.
     */
    private fun fromBefore(context: Context): Places? {
        val raw = File(context.noBackupFilesDir, BEFORE[0])
        val seenWith = File(context.noBackupFilesDir, BEFORE[1])
        if (BEFORE.none { File(context.noBackupFilesDir, it).exists() }) return null
        val places = try {
            Places.of(raw.takeIf { it.isFile }?.readLines().orEmpty().mapNotNull { parse(it) }).also { all ->
                all.expire(dayOf(trueNow(context, System.currentTimeMillis())))
                for (line in seenWith.takeIf { it.isFile }?.readLines().orEmpty()) {
                    val two = line.split(',').mapNotNull { it.toLongOrNull() }
                    if (two.size == 2) for (net in all.spots.flatMap { it.nets }) if (net.hash == two[0]) net.links.add(two[1])
                }
            }
        } catch (e: java.io.IOException) {
            Places()
        }
        if (places.spots.isEmpty() || Castle.keep(context, places.written())) {
            for (name in BEFORE) File(context.noBackupFilesDir, name).delete()
        }
        return places
    }

    /** For the tests: the places as they are kept, and the last fix looked at. */
    internal fun placesForTest(context: Context): Places = synchronized(this) { load(context) }
    internal fun newestForTest(): Sighting? = newest

    /** For the tests: the network the phone is on, said rather than asked; null to ask. */
    @Volatile
    internal var networkForTest: Long? = null

    /** For the tests: and what it says of itself — see [linkNow]. */
    @Volatile
    internal var linkForTest: Long? = null

    /** For the tests: what [sightings] would have left behind, in place of anything that was. */
    internal fun keepForTest(context: Context, sightings: List<Sighting>) {
        synchronized(this) {
            newest = null
            kept = Places.of(sightings)
            save(context, kept!!, System.currentTimeMillis())
            kept = null
        }
    }

    /** For the tests: the app killed and started again, with what it had written down and nothing else. */
    internal fun rereadForTest() {
        synchronized(this) {
            kept = null
            learnt = null
            newest = null
        }
    }

    /** One line of what was written before: when, where, how sure, the offset, what was known of the charger and the stillness, the network. */
    private fun parse(text: String): Sighting? {
        val f = text.split(',')
        if (f.size != 7) return null
        return try {
            val flags = f[5].toInt()
            Sighting(
                f[0].toLong(), f[1].toDouble(), f[2].toDouble(), f[3].toDouble(), f[4].toInt(),
                if (flags and 1 != 0) flags and 2 != 0 else null,
                if (flags and 4 != 0) flags and 8 != 0 else null,
                f[6].toLong()
            )
        } catch (e: NumberFormatException) {
            null
        }
    }

    private fun sq(v: Double) = v * v

    /** WGS-84: the semi-major axis, the flattening, the semi-minor axis and the eccentricity squared; and the mean radius. */
    private const val A = 6_378_137.0
    private const val F = 1.0 / 298.257223563
    private const val B = A * (1.0 - F)
    private const val E2 = F * (2.0 - F)
    private const val MEAN_RADIUS = 6_371_008.8

    private const val HOUR_MS = 3_600_000L
    private const val DAY_MS = 24 * HOUR_MS

    /** "Radio máximo de desplazamiento": how far about its middle a household moves and is still at home, in metres. */
    const val RADIUS_M = 150.0

    /** How many days a place has to have been slept at, and how sure a guess has to be to count as sleeping there. */
    const val MIN_NIGHTS = 3
    const val NIGHT_P = 0.8

    /** How much more home has to score than the next place. */
    const val RUNNER_UP = 1.5

    /** How fast an old day counts for less: by half every this many days. */
    const val HALF_LIFE_DAYS = 30.0

    /** How many nights a network has to be seen at home on, and what share of it has to be there. */
    const val NETWORK_NIGHTS = 2
    const val NETWORK_SHARE = 0.8

    /** How much likelier the charger and the stillness are at home than elsewhere: estimates. */
    const val CHARGING_NIGHT = 3.0
    const val CHARGING_DAY = 1.3
    const val NOT_CHARGING = 0.8
    const val STILL = 1.5
    const val MOVING = 0.8

    /** How long lying still has to last to count. */
    const val STILL_MS = 20 * 60_000L

    /** How new a fix has to be to be where the phone is now, and to carry the cues of now. */
    const val FRESH_MS = 6 * HOUR_MS
    const val CUE_MS = 10 * 60_000L

    /**
     * How new a fix has to be to say whether the phone is at home this
     * minute — see [atHomeNow] — rather than where to work from: less
     * than the walk from the bar to bed.
     */
    const val NOW_MS = 20 * 60_000L

    /** What a fix that says nothing of its accuracy is taken to be worth: a coarse fix's grid. */
    const val UNKNOWN_ACCURACY_M = 2000.0

    /** How long what has been learnt is kept before it is worked out again, with nothing new noted. */
    private const val LEARNT_MS = HOUR_MS

    /** What the networks' names are salted with, in the folder no backup takes. */
    const val SALT_FILE = "residence.salt"

    /** What a build before the thirty days kept there: its fixes, and what the home's networks had said of themselves — see [fromBefore] — and the first half written over. */
    val BEFORE = listOf("residence.csv", "residence.links", "residence.csv.new", "residence.links.new")

    /**
     * When the phone was started, by its clock, the how manieth time it was
     * and when that clock was first seen to have been moved by hand — see
     * [trueNow]: in the file that stays on the phone.
     */
    private const val STARTED = "residence_started"
    private const val STARTS = "residence_starts"
    private const val MOVED = "residence_moved"

    /** How far a clock is put right without anything being made of it, and how long one put by hand somewhere else is not believed. */
    private const val SET_MS = 60_000L
    private const val BELIEVED_MS = 7 * DAY_MS

    /** The look on the day something falls due — see [book]. */
    const val ACTION_THIRTY_DAYS = "com.em87.weirdclock.action.THIRTY_DAYS"
    private const val LOOK_REQUEST = 30
}

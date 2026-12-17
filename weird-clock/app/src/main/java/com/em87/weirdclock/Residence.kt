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
 * What it goes on, all of it kept on the phone, in a file Android's own
 * backup never takes, and none of it sent anywhere: every fix the phone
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
 * What it does not go on: what other apps keep of where the phone has
 * been, which Android lets no app read of another's; and anybody who sells
 * where people are.
 *
 * How it decides: each fix is a guess at being at home, starting from how
 * likely anybody is to be at home at that hour — [byHour] — and moved by
 * the charger and the stillness, as odds. The fixes are gathered into
 * places, a fix joining a place when it lies within [RADIUS_M], the radius
 * a household moves about in, of the place's middle, widened by how sure
 * both are of where they are, so that a coarse fix two kilometres wide and
 * one from a satellite are each held to what they can say. A place scores
 * for every night it was slept at — a day, noon to noon, whose best guess
 * there is [NIGHT_P] or more — that guess, halved for every
 * [HALF_LIFE_DAYS] it is in the past, so that a move is followed in a few
 * weeks; where the phone spends its days scores nothing, however often.
 * Home is the place that scores most, if it has been slept at on
 * [MIN_NIGHTS] nights at least, and scores half as much again as the
 * next: two places much alike are no answer. Its middle is the mean
 * of its fixes on the ellipsoid, each weighed by how surely it was at home
 * and how sharp it is. And its network, once one has been seen there on
 * two nights and hardly anywhere else, says the phone is at home without a
 * fix at all.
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
     * metres; on how many days it was slept at; its score; and the fixes
     * it was made from.
     */
    class Place(
        val latitude: Double,
        val longitude: Double,
        val accuracyM: Double,
        val nights: Int,
        val score: Double,
        val members: List<Sighting>
    )

    /** What has been learnt: home, if anywhere is, its networks, and the place nearest to being it. */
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

    /** How far [s] may be from [place]'s middle and still be there: the radius a household moves in, widened by how sure both are. */
    private fun reach(placeAccuracy: Double, s: Sighting): Double = RADIUS_M + Math.hypot(placeAccuracy, s.accuracyM)

    /**
     * The places in [sightings], as at [nowMs], best first: gathered round
     * the sharpest fixes first, each fix joining the nearest place it is
     * within reach of or starting its own, and then, the middles having
     * settled, every fix gathered again round them.
     */
    fun places(sightings: List<Sighting>, nowMs: Long): List<Place> {
        if (sightings.isEmpty()) return emptyList()
        val odds = sightings.associateWith { atHome(it) }
        class Heap(var latitude: Double, var longitude: Double, var accuracy: Double) {
            val members = mutableListOf<Sighting>()

            fun settle() {
                val c = centre(members, DoubleArray(members.size) { odds.getValue(members[it]) / sq(members[it].accuracyM) })
                latitude = c[0]
                longitude = c[1]
                accuracy = members.minOf { it.accuracyM }
            }
        }
        fun gather(order: List<Sighting>, seeds: List<Heap>): List<Heap> {
            val heaps = seeds.toMutableList()
            for (s in order) {
                var nearest: Heap? = null
                var nearestM = Double.MAX_VALUE
                for (heap in heaps) {
                    val d = distanceM(heap.latitude, heap.longitude, s.latitude, s.longitude)
                    if (d <= reach(heap.accuracy, s) && d < nearestM) {
                        nearest = heap
                        nearestM = d
                    }
                }
                (nearest ?: Heap(s.latitude, s.longitude, s.accuracyM).also { heaps.add(it) }).members.add(s)
            }
            return heaps
        }
        val order = sightings.sortedBy { it.accuracyM }
        var heaps = gather(order, emptyList())
        for (h in heaps) h.settle()
        // Once more round the settled middles, each starting empty.
        heaps = gather(order, heaps.map { Heap(it.latitude, it.longitude, it.accuracy) }).filter { it.members.isNotEmpty() }
        for (h in heaps) h.settle()
        return heaps.map { h ->
            // The best guess of each day there, and the fix it was.
            val best = HashMap<Long, Sighting>()
            for (s in h.members) {
                val was = best[s.day]
                if (was == null || odds.getValue(s) > odds.getValue(was)) best[s.day] = s
            }
            val slept = best.values.filter { odds.getValue(it) >= NIGHT_P }
            val score = slept.sumOf { s ->
                odds.getValue(s) * Math.pow(0.5, (nowMs - s.atMs).coerceAtLeast(0L).toDouble() / DAY_MS / HALF_LIFE_DAYS)
            }
            val nights = slept.size
            // As sure as its spread, and never surer than its sharpest fix.
            val weights = DoubleArray(h.members.size) { odds.getValue(h.members[it]) / sq(h.members[it].accuracyM) }
            var spread = 0.0
            for ((i, s) in h.members.withIndex()) spread += weights[i] * sq(distanceM(h.latitude, h.longitude, s.latitude, s.longitude))
            val accuracy = maxOf(Math.sqrt(spread / weights.sum()), h.accuracy)
            Place(h.latitude, h.longitude, accuracy, nights, score, h.members.toList())
        }.sortedByDescending { it.score }
    }

    /** What [sightings] say, as at [nowMs] — see the top of this file. */
    fun learn(sightings: List<Sighting>, nowMs: Long): Learned {
        val all = places(sightings, nowMs)
        val first = all.firstOrNull()
        val second = all.getOrNull(1)
        val home = first?.takeIf { it.nights >= MIN_NIGHTS && (second == null || it.score >= RUNNER_UP * second.score) }
        val networks = if (home == null) emptySet() else homeNetworks(home, sightings)
        return Learned(home, networks, first, sightings.size)
    }

    /**
     * The home's own networks: each one seen there on [NETWORK_NIGHTS]
     * nights or more, with [NETWORK_SHARE] of all the fixes taken on it
     * there.
     */
    private fun homeNetworks(home: Place, sightings: List<Sighting>): Set<Long> {
        val there = home.members.toHashSet()
        val nights = HashMap<Long, MutableSet<Long>>()
        val atHomeCount = HashMap<Long, Int>()
        val allCount = HashMap<Long, Int>()
        for (s in sightings) {
            if (s.network == 0L) continue
            allCount[s.network] = (allCount[s.network] ?: 0) + 1
            if (s in there) {
                atHomeCount[s.network] = (atHomeCount[s.network] ?: 0) + 1
                if (atHome(s) >= NIGHT_P) nights.getOrPut(s.network) { HashSet() }.add(s.day)
            }
        }
        return nights.filter { (net, days) ->
            days.size >= NETWORK_NIGHTS && (atHomeCount[net] ?: 0) >= NETWORK_SHARE * (allCount[net] ?: 1)
        }.keys
    }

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

    /** Everything it had learnt, gone. */
    fun forget(context: Context) {
        synchronized(this) {
            file(context).delete()
            File(context.noBackupFilesDir, LINKS_FILE).delete()
            kept = null
            learnt = null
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
     * Notes [location] down, taken as at [nowMs]: with the charger, the
     * stillness and the network of now when it is a fix of now — within
     * [CUE_MS] — and without them when it is one the phone had from
     * before. A fix already noted is not noted twice, and none is noted
     * within [CUE_MS] of the last when it is no further from it than it
     * can tell.
     */
    fun note(context: Context, location: Location, nowMs: Long = System.currentTimeMillis()) {
        if (!learning(context)) return
        val fresh = nowMs - location.time in 0..CUE_MS
        // To the tenth of a microdegree, a centimetre, as the file keeps
        // it: a fix read back is then the same fix, and not noted twice.
        val s = Sighting(
            location.time,
            Math.round(location.latitude * 1e7) / 1e7,
            Math.round(location.longitude * 1e7) / 1e7,
            Math.round(accuracyOf(location) * 10.0) / 10.0,
            java.util.TimeZone.getDefault().getOffset(location.time) / 60_000,
            if (fresh) charging(context) else null,
            if (fresh) stillAt(android.os.SystemClock.elapsedRealtime()) else null,
            if (fresh) networkNow(context) else 0L
        )
        synchronized(this) {
            val list = load(context)
            if (list.any { it.atMs == s.atMs && it.latitude == s.latitude && it.longitude == s.longitude }) return
            val last = list.maxByOrNull { it.atMs }
            if (last != null && s.atMs - last.atMs in 0 until CUE_MS &&
                distanceM(last.latitude, last.longitude, s.latitude, s.longitude) <= maxOf(s.accuracyM, last.accuracyM)
            ) return
            list.add(s)
            val f = file(context)
            if (list.size > MOST || list.any { nowMs - it.atMs > KEEP_MS }) {
                val kept2 = list.filter { nowMs - it.atMs <= KEEP_MS }.sortedBy { it.atMs }.takeLast(MOST)
                list.clear()
                list.addAll(kept2)
                val spare = File(f.path + ".new")
                spare.writeText(list.joinToString("") { line(it) + "\n" })
                spare.renameTo(f)
            } else {
                f.appendText(line(s) + "\n")
            }
            learnt = null
        }
    }

    /** How sure a fix is, in metres: what it says, or a coarse fix's two kilometres when it says nothing. */
    private fun accuracyOf(location: Location): Double =
        if (location.hasAccuracy() && location.accuracy > 0f) location.accuracy.toDouble() else UNKNOWN_ACCURACY_M

    /** What has been learnt, worked out again only when something new was noted. */
    fun learned(context: Context, nowMs: Long = System.currentTimeMillis()): Learned = synchronized(this) {
        learnt?.takeIf { nowMs - learntAt < LEARNT_MS } ?: learn(load(context), nowMs).also {
            learnt = it
            learntAt = nowMs
        }
    }

    /**
     * Where the app should work from, given the newest [fix] the phone has
     * — see [where] — or the fix itself when it is not to learn.
     */
    fun choose(context: Context, fix: Location?, nowMs: Long = System.currentTimeMillis()): Choice? {
        val s = fix?.let { Sighting(it.time, it.latitude, it.longitude, accuracyOf(it), 0, null, null, 0L) }
        if (!learning(context)) return s?.let { Choice(it.latitude, it.longitude, Why.FIX) }
        return where(learned(context, nowMs), s, nowMs, networkNow(context))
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
     * names, and from the newest fix noted, which is the clock's own last
     * look round. Null when it is not learning, or has no home, or nothing
     * of now says.
     */
    fun atHomeNow(context: Context, nowMs: Long = System.currentTimeMillis()): Boolean? {
        if (!learning(context)) return null
        val learned = learned(context, nowMs)
        if (learned.home == null) return null
        val newest = synchronized(this) { load(context).maxByOrNull { it.atMs } }
        return atHomeNow(learned, newest, nowMs, networkNow(context), linkNow(context), links(context, learned))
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
            val f = File(context.noBackupFilesDir, LINKS_FILE)
            val pairs = readLinks(f)
            if (network to link in pairs) return
            val kept2 = (pairs + (network to link)).takeLast(MOST_LINKS)
            val spare = File(f.path + ".new")
            spare.writeText(kept2.joinToString("") { "${it.first},${it.second}\n" })
            spare.renameTo(f)
        }
    }

    /** The links seen with one of [learned]'s home networks — see [noteLink]. */
    private fun links(context: Context, learned: Learned): Set<Long> = synchronized(this) {
        readLinks(File(context.noBackupFilesDir, LINKS_FILE))
            .filter { it.first in learned.networks }
            .map { it.second }
            .toSet()
    }

    private fun readLinks(f: File): List<Pair<Long, Long>> =
        if (!f.isFile) emptyList() else f.readLines().mapNotNull { line ->
            val two = line.split(',')
            if (two.size != 2) null else try {
                two[0].toLong() to two[1].toLong()
            } catch (e: NumberFormatException) {
                null
            }
        }

    private var kept: MutableList<Sighting>? = null
    private var learnt: Learned? = null
    private var learntAt = 0L

    private fun file(context: Context) = File(context.noBackupFilesDir, FILE)

    /** Everything noted, read once and kept. */
    private fun load(context: Context): MutableList<Sighting> {
        kept?.let { return it }
        val f = file(context)
        val list = mutableListOf<Sighting>()
        if (f.isFile) {
            for (text in f.readLines()) parse(text)?.let { list.add(it) }
        }
        kept = list
        return list
    }

    /** For the tests: everything noted. */
    internal fun sightingsForTest(context: Context): List<Sighting> = synchronized(this) { load(context).toList() }

    /** For the tests: the network the phone is on, said rather than asked; null to ask. */
    @Volatile
    internal var networkForTest: Long? = null

    /** For the tests: and what it says of itself — see [linkNow]. */
    @Volatile
    internal var linkForTest: Long? = null

    /** For the tests: [sightings] noted, as they are, in place of anything that was. */
    internal fun keepForTest(context: Context, sightings: List<Sighting>) {
        synchronized(this) {
            file(context).writeText(sightings.joinToString("") { line(it) + "\n" })
            kept = null
            learnt = null
        }
    }

    /** For the tests: start again from what is in the file. */
    internal fun rereadForTest() {
        synchronized(this) {
            kept = null
            learnt = null
        }
    }

    /** One line of the file: when, where, how sure, the offset, what was known of the charger and the stillness, the network. */
    private fun line(s: Sighting): String {
        var flags = 0
        s.charging?.let { flags = flags or 1 or (if (it) 2 else 0) }
        s.still?.let { flags = flags or 4 or (if (it) 8 else 0) }
        return "%d,%.7f,%.7f,%.1f,%d,%d,%d".format(
            java.util.Locale.ROOT, s.atMs, s.latitude, s.longitude, s.accuracyM, s.offsetMin, flags, s.network
        )
    }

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

    /** What is kept: this many fixes at most, and none older than this. */
    const val MOST = 1500
    const val KEEP_MS = 120 * DAY_MS

    /** What a fix that says nothing of its accuracy is taken to be worth: a coarse fix's grid. */
    const val UNKNOWN_ACCURACY_M = 2000.0

    /** How long what has been learnt is kept before it is worked out again, with nothing new noted. */
    private const val LEARNT_MS = HOUR_MS

    /** The file, in the folder Android's backup never takes, and its salt's. */
    const val FILE = "residence.csv"
    private const val SALT_FILE = "residence.salt"

    /** And the links seen with the home's networks — see [noteLink] — of which this many at most. */
    const val LINKS_FILE = "residence.links"
    const val MOST_LINKS = 16
}

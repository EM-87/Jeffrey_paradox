package com.em87.weirdclock

import android.Manifest
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Looper
import android.os.SystemClock
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.io.File
import java.time.Duration

/**
 * Where the phone lives, learnt on the phone: "determinación de un lugar
 * de residencia por repetitividad y radio máximo de desplazamiento … no
 * saldrá de la app jamás y es solo para aportar precisión al resto de
 * funciones como atardecer/anochecer y modo hemisférico … quizás se pueda
 * determinar un nighttime cluster, o detectar el wifi doméstico por BSSID,
 * o inmovilidad prolongada, conexión al cargador…"
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class ResidenceTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Before
    fun clean() {
        KeysForTest.fresh()
        Residence.forget(context)
        Residence.unwatched()
    }

    @After
    fun stop() {
        Whereabouts.stopListening(context)
        Residence.forget(context)
        Residence.networkForTest = null
        Residence.linkForTest = null
        KeysForTest.gone()
    }

    /** A day of the tests' calendar, at [hour] local time in a zone an hour ahead of UTC, as milliseconds. */
    private fun ms(day: Int, hour: Double): Long = (DAY0 + day) * DAY_MS + (hour * HOUR_MS).toLong() - 60 * 60_000L

    private fun seen(
        day: Int,
        hour: Double,
        lat: Double,
        lon: Double,
        accuracy: Double = 20.0,
        charging: Boolean? = null,
        still: Boolean? = null,
        network: Long = 0L
    ) = Residence.Sighting(ms(day, hour), lat, lon, accuracy, 60, charging, still, network)

    /** A point [north] and [east] metres from ([lat], [lon]): near enough flat for a few kilometres. */
    private fun off(lat: Double, lon: Double, north: Double, east: Double): DoubleArray = doubleArrayOf(
        lat + north / 111_132.954,
        lon + east / (111_412.84 * Math.cos(Math.toRadians(lat)))
    )

    /** A few metres' wobble, the same every run: the [k]th of a little spiral. */
    private fun wobble(k: Int, metres: Double): DoubleArray =
        doubleArrayOf(metres * Math.cos(k * 2.399963), metres * Math.sin(k * 2.399963))

    /** [n] nights at a place, at one in the morning, ending on [lastDay]. */
    private fun nights(n: Int, lastDay: Int, lat: Double, lon: Double, network: Long = 0L, charging: Boolean? = null) =
        (0 until n).map { k ->
            val w = wobble(k, 25.0)
            val p = off(lat, lon, w[0], w[1])
            seen(lastDay - k, 1.0, p[0], p[1], network = network, charging = charging)
        }

    /** And [n] working days at one, at eleven and at three. */
    private fun days(n: Int, lastDay: Int, lat: Double, lon: Double, network: Long = 0L) =
        (0 until n).flatMap { k ->
            val w = wobble(k, 25.0)
            val p = off(lat, lon, w[0], w[1])
            listOf(seen(lastDay - k, 11.0, p[0], p[1], network = network), seen(lastDay - k, 15.0, p[0], p[1], network = network))
        }

    private val now: Long get() = ms(0, 12.0)

    /** What [all] would have taught by [nowMs]. */
    private fun learn(all: List<Residence.Sighting>, nowMs: Long): Residence.Learned {
        val today = Residence.Sighting(nowMs, 0.0, 0.0, 1.0, 60, null, null, 0L).day
        return Residence.learn(Places.of(all).also { it.expire(today) }, today)
    }

    /** [list] moved on by whole days to end before now by the phone's clock, every fix at the same hour. */
    private fun recent(list: List<Residence.Sighting>): List<Residence.Sighting> {
        val days = Math.floorDiv(System.currentTimeMillis() - now, DAY_MS) * DAY_MS
        return list.map {
            Residence.Sighting(it.atMs + days, it.latitude, it.longitude, it.accuracyM, it.offsetMin, it.charging, it.still, it.network)
        }
    }

    // ------------------------------------------------------- the ellipsoid

    /**
     * Distances on the WGS-84 ellipsoid, by Vincenty's inverse formula:
     * his own worked line, Flinders Peak to Buninyong, 54 972.271 m — as
     * Geoscience Australia gives it — and from the equator to the pole
     * along a meridian, the quarter meridian, 10 001 965.729 m.
     */
    @Test
    fun `distances are Vincenty's on the ellipsoid`() {
        fun dms(d: Int, m: Int, s: Double) = Math.signum(d.toDouble()) * (Math.abs(d) + m / 60.0 + s / 3600.0)
        val flinders = doubleArrayOf(dms(-37, 57, 3.72030), dms(144, 25, 29.52440))
        val buninyong = doubleArrayOf(dms(-37, 39, 10.15610), dms(143, 55, 35.38390))
        val line = Residence.distanceM(flinders[0], flinders[1], buninyong[0], buninyong[1])
        val back = Residence.distanceM(buninyong[0], buninyong[1], flinders[0], flinders[1])
        val quarter = Residence.distanceM(0.0, 0.0, 90.0, 0.0)
        println("MEASURE Flinders Peak to Buninyong %.4f m (54 972.271), back %.4f; the quarter meridian %.4f m (10 001 965.729)".format(line, back, quarter))
        assertEquals("Flinders Peak to Buninyong", 54_972.271, line, 0.001)
        assertEquals("and back", line, back, 1e-6)
        assertEquals("the quarter meridian", 10_001_965.729, quarter, 0.001)
        assertEquals("nowhere", 0.0, Residence.distanceM(40.0, -3.0, 40.0, -3.0), 0.0)
        // Nearly opposite, where the iteration does not settle: the great
        // circle, half way round, give or take the flattening.
        val round = Residence.distanceM(0.0, 0.0, 0.5, 179.7)
        assertTrue("nearly opposite: $round", round in 19_900_000.0..20_040_000.0)
    }

    /**
     * The middle of a place on the ellipsoid: one fix is its own middle;
     * two either side of a meridian, its longitude; and four round a point
     * a hundred metres off, that point, to a centimetre.
     */
    @Test
    fun `the middle of a place is worked out on the ellipsoid`() {
        val one = Residence.centre(listOf(seen(0, 1.0, 40.4168, -3.7038)), doubleArrayOf(1.0))
        assertEquals(40.4168, one[0], 1e-11)
        assertEquals(-3.7038, one[1], 1e-11)
        val four = listOf(
            off(40.4168, -3.7038, 100.0, 0.0), off(40.4168, -3.7038, -100.0, 0.0),
            off(40.4168, -3.7038, 0.0, 100.0), off(40.4168, -3.7038, 0.0, -100.0)
        ).map { seen(0, 1.0, it[0], it[1]) }
        val middle = Residence.centre(four, DoubleArray(4) { 1.0 })
        val miss = Residence.distanceM(middle[0], middle[1], 40.4168, -3.7038)
        println("MEASURE four fixes a hundred metres round a point: their middle %.4f m from it".format(miss))
        assertTrue("the middle of four is $miss m off", miss < 0.01)
        // Far apart, where averaging latitudes would say 30°: the ground
        // straight below their mean, found here as the point of the
        // meridian between them whose normal passes through it — where
        // the mean's offset from the ground has no part along the
        // meridian — by halving.
        val apart = listOf(seen(0, 1.0, 30.0, -60.0), seen(0, 1.0, 30.0, 60.0))
        val between = Residence.centre(apart, doubleArrayOf(1.0, 1.0))
        val a = 6_378_137.0
        val e2 = (1.0 / 298.257223563) * (2.0 - 1.0 / 298.257223563)
        fun xyz(latDeg: Double, lonDeg: Double): DoubleArray {
            val phi = Math.toRadians(latDeg)
            val lam = Math.toRadians(lonDeg)
            val n = a / Math.sqrt(1.0 - e2 * Math.sin(phi) * Math.sin(phi))
            return doubleArrayOf(n * Math.cos(phi) * Math.cos(lam), n * Math.cos(phi) * Math.sin(lam), n * (1.0 - e2) * Math.sin(phi))
        }
        val ends = apart.map { xyz(it.latitude, it.longitude) }
        val mean = DoubleArray(3) { k -> (ends[0][k] + ends[1][k]) / 2.0 }
        fun along(latDeg: Double): Double {
            val p = xyz(latDeg, 0.0)
            val phi = Math.toRadians(latDeg)
            return (mean[0] - p[0]) * -Math.sin(phi) + (mean[2] - p[2]) * Math.cos(phi)
        }
        var lo = 0.0
        var hi = 90.0
        repeat(100) {
            val m = (lo + hi) / 2.0
            if (along(m) > 0.0) lo = m else hi = m
        }
        println("MEASURE two fixes at 30°N, 60° either side of a meridian: their middle at %.10f°N, %.10f°; by the normal %.10f°N".format(
            between[0], between[1], (lo + hi) / 2.0
        ))
        assertEquals("the middle of two far apart, its latitude", (lo + hi) / 2.0, between[0], 1e-9)
        assertEquals("and its longitude", 0.0, between[1], 1e-9)
        // Weights count: the sharper fix pulls the middle to itself.
        val two = listOf(seen(0, 1.0, 40.0, -3.0), seen(0, 1.0, 40.001, -3.0))
        val pulled = Residence.centre(two, doubleArrayOf(3.0, 1.0))
        assertEquals("weighed three to one", 40.00025, pulled[0], 1e-7)
    }

    // ------------------------------------------------------------ the odds

    /**
     * How likely anybody is to be at home by the hour — most at half past
     * three in the morning, least at half past three in the afternoon —
     * and how the charger moves it: at ten at night a fix is not yet a
     * night slept there, and on the charger it is.
     */
    @Test
    fun `the hour, the charger and the stillness weigh a fix`() {
        assertEquals(0.97, Residence.byHour(3.5), 1e-12)
        assertEquals(0.43, Residence.byHour(15.5), 1e-12)
        val ten = seen(0, 22.0, 40.0, -3.0)
        val tenCharging = seen(0, 22.0, 40.0, -3.0, charging = true)
        val tenStill = seen(0, 22.0, 40.0, -3.0, still = true)
        val noonCharging = seen(0, 12.0, 40.0, -3.0, charging = true)
        println("MEASURE at ten at night %.3f, on the charger %.3f, lying still %.3f; at noon on the charger %.3f".format(
            Residence.atHome(ten), Residence.atHome(tenCharging), Residence.atHome(tenStill), Residence.atHome(noonCharging)
        ))
        assertTrue("ten at night is a night slept there", Residence.atHome(ten) < Residence.NIGHT_P)
        assertTrue("ten at night on the charger is not", Residence.atHome(tenCharging) >= Residence.NIGHT_P)
        assertTrue("lying still counts for nothing", Residence.atHome(tenStill) > Residence.atHome(ten))
        // Odds multiply: the charger's three at night, on the prior's odds.
        val prior = Residence.byHour(22.0)
        val odds = prior / (1 - prior) * Residence.CHARGING_NIGHT
        assertEquals("the charger's odds", odds / (1 + odds), Residence.atHome(tenCharging), 1e-12)
        assertTrue("the charger at noon counts as much as at night", Residence.atHome(noonCharging) < Residence.NIGHT_P)
        val noon = Residence.byHour(12.0)
        val noonOdds = noon / (1 - noon) * Residence.CHARGING_DAY
        assertEquals("the charger's odds by day", noonOdds / (1 + noonOdds), Residence.atHome(noonCharging), 1e-12)
    }

    // ------------------------------------------------------------ the places

    /**
     * Home is where it sleeps: ten nights at one place, and ten working
     * days, two fixes each, three kilometres off — more fixes, and none of
     * them at night, so that where it works is not a place at all. And its
     * middle is to within a block, and says so.
     */
    @Test
    fun `home is where it sleeps, not where it spends the day`() {
        val work = off(HOME_LAT, HOME_LON, 2_000.0, 2_200.0)
        val all = nights(10, -1, HOME_LAT, HOME_LON) + days(10, -1, work[0], work[1])
        val learned = learn(all, now)
        val home = learned.home
        assertNotNull("no home", home)
        val miss = Residence.distanceM(home!!.latitude, home.longitude, HOME_LAT, HOME_LON)
        println("MEASURE home from ten nights: %d nights, %.1f m from the true middle, to within %.1f m; score %.2f".format(
            home.nights, miss, home.accuracyM, home.score
        ))
        assertEquals("the nights slept there", 10, home.nights)
        assertTrue("home is $miss m off", miss < Places.ROUNDED_M + 10.0)
        assertTrue("home is said to be surer than it is: ${home.accuracyM} m", home.accuracyM >= miss)
        assertEquals("the places", 1, learned.count)
    }

    /** "Por repetitividad": two nights are a visit; three are somewhere it lives. */
    @Test
    fun `three nights at least`() {
        assertNull("two nights are a home", learn(nights(2, -1, HOME_LAT, HOME_LON), now).home)
        assertNotNull("three nights are not", learn(nights(3, -1, HOME_LAT, HOME_LON), now).home)
    }

    /**
     * A move is followed: sixty nights at the old flat, and then the new
     * one, whose nights count for more as the old ones count for less, by
     * half every thirty days; and on the thirty-first the old flat is not
     * there to count. A holiday of three weeks is not a move: home is home
     * all through it.
     */
    @Test
    fun `a move is followed in a few weeks, and a holiday is not one`() {
        val new = off(HOME_LAT, HOME_LON, -5_000.0, 1_000.0)
        fun after(nightsThere: Int) = learn(
            nights(60, -1 - nightsThere, HOME_LAT, HOME_LON) + nights(nightsThere, -1, new[0], new[1]), now
        ).home
        fun at(home: Residence.Place?, p: DoubleArray) = home != null && Residence.distanceM(home.latitude, home.longitude, p[0], p[1]) < 120.0
        val old = doubleArrayOf(HOME_LAT, HOME_LON)
        val left = (1..60).first { !at(after(it), old) }
        val moved = (1..60).first { at(after(it), new) }
        println("MEASURE a move: the old flat is home for %d nights more, the new one from the %dth".format(left - 1, moved))
        assertTrue("a holiday of three weeks is a move", left > 21 - 8 && moved > 21)
        assertTrue("moved after $moved nights", moved <= Places.KEEP_DAYS + 1)
        for (n in moved..60) assertTrue("the new flat lost at $n", at(after(n), new))
    }

    /** Two places slept at alike are no answer: home has to score half as much again as the next. */
    @Test
    fun `two places alike are no answer`() {
        val other = off(HOME_LAT, HOME_LON, 8_000.0, 0.0)
        val all = (0 until 14).map { k ->
            val p = if (k % 2 == 0) doubleArrayOf(HOME_LAT, HOME_LON) else other
            seen(-1 - k, 1.0, p[0], p[1])
        }
        assertNull("one of two alike is home", learn(all, now).home)
    }

    /**
     * "Radio máximo de desplazamiento": a household moves about in
     * [Residence.RADIUS_M], and a fix belongs to a place within that,
     * widened by how sure both are — so coarse fixes two kilometres apart,
     * each two kilometres wide, are one place; and sharp fixes four
     * hundred metres apart are two.
     */
    @Test
    fun `coarse fixes and sharp ones are held to what they can say`() {
        val next = off(HOME_LAT, HOME_LON, 0.0, 2_000.0)
        val coarse = (0 until 6).map { k ->
            val p = if (k % 2 == 0) doubleArrayOf(HOME_LAT, HOME_LON) else next
            seen(-1 - k, 1.0, p[0], p[1], accuracy = 2_000.0)
        }
        assertEquals("coarse fixes two kilometres apart", 1, Places.of(coarse).spots.size)
        val apart = off(HOME_LAT, HOME_LON, 0.0, 400.0)
        val sharp = (0 until 6).map { k ->
            val p = if (k % 2 == 0) doubleArrayOf(HOME_LAT, HOME_LON) else apart
            seen(-1 - k, 1.0, p[0], p[1], accuracy = 10.0)
        }
        assertEquals("sharp fixes four hundred metres apart", 2, Places.of(sharp).spots.size)
        val near = off(HOME_LAT, HOME_LON, 0.0, 120.0)
        val within = (0 until 6).map { k ->
            val p = if (k % 2 == 0) doubleArrayOf(HOME_LAT, HOME_LON) else near
            seen(-1 - k, 1.0, p[0], p[1], accuracy = 10.0)
        }
        assertEquals("sharp fixes within a household's radius", 1, Places.of(within).spots.size)
    }

    /**
     * "Detectar el wifi doméstico": the network seen there at night, two
     * nights or more and hardly anywhere else, is home's; the office's is
     * not, nor is one seen at home once, nor one that is as much of the
     * whole town as of home.
     */
    @Test
    fun `the home network is the one slept on`() {
        val work = off(HOME_LAT, HOME_LON, 2_000.0, 2_200.0)
        val all = nights(6, -1, HOME_LAT, HOME_LON, network = 77L, charging = true) +
            days(6, -1, work[0], work[1], network = 88L) +
            seen(-3, 1.5, HOME_LAT, HOME_LON, network = 99L)
        val learned = learn(all, now)
        println("MEASURE the home's networks: %s".format(learned.networks))
        assertEquals("the home's networks", setOf(77L), learned.networks)
        val town = nights(6, -1, HOME_LAT, HOME_LON, network = 77L, charging = true) + days(6, -1, work[0], work[1], network = 77L)
        assertEquals("the whole town's", emptySet<Long>(), learn(town, now).networks)
    }

    /**
     * Where the app works from: a fresh fix away from home is where the
     * phone is; one at home is home, whose middle is surer; with only a
     * stale fix from a trip, the home network says home, and another
     * network says nothing; with no fix, home.
     */
    @Test
    fun `where the app works from`() {
        val learned = learn(nights(6, -1, HOME_LAT, HOME_LON, network = 77L, charging = true), now)
        val home = learned.home!!
        val away = off(HOME_LAT, HOME_LON, 30_000.0, 0.0)
        val freshAway = Residence.Sighting(now - 60_000L, away[0], away[1], 30.0, 60, null, null, 0L)
        assertEquals(Residence.Why.FIX, Residence.where(learned, freshAway, now, 0L)!!.why)
        val nearby = off(HOME_LAT, HOME_LON, 60.0, -40.0)
        val freshHome = Residence.Sighting(now - 60_000L, nearby[0], nearby[1], 30.0, 60, null, null, 0L)
        val there = Residence.where(learned, freshHome, now, 0L)!!
        assertEquals(Residence.Why.HOME, there.why)
        assertEquals("home's middle", home.latitude, there.latitude, 0.0)
        val staleAway = Residence.Sighting(now - 2 * DAY_MS, away[0], away[1], 30.0, 60, null, null, 0L)
        assertEquals("a stale fix from a trip, on the home network", Residence.Why.HOME_NETWORK, Residence.where(learned, staleAway, now, 77L)!!.why)
        assertEquals("a stale fix from a trip, on another network", Residence.Why.FIX, Residence.where(learned, staleAway, now, 55L)!!.why)
        assertEquals("no fix", Residence.Why.HOME, Residence.where(learned, null, now, 0L)!!.why)
        assertNull("no fix and no home", Residence.where(learn(emptyList(), now), null, now, 0L))
        // On the home network the glass sees the room.
        assertEquals(Surroundings.ON_HOME_NETWORK, Surroundings.indoors(Double.NaN, 0.0, onWifi = true, home = true), 0.0)
        assertTrue(Surroundings.ON_HOME_NETWORK > Surroundings.ON_WIFI)
    }

    // ------------------------------------------------------------- the phone

    private fun fix(provider: String, lat: Double, lon: Double, atMs: Long, accuracy: Float = 25f) =
        Location(provider).apply {
            latitude = lat
            longitude = lon
            time = atMs
            this.accuracy = accuracy
        }

    /** [hour] local of [ago] days ago, by the phone's own clock and zone. */
    private fun wallAt(ago: Int, hour: Int): Long = java.util.Calendar.getInstance().apply {
        timeInMillis = System.currentTimeMillis() - ago * DAY_MS
        set(java.util.Calendar.HOUR_OF_DAY, hour)
        set(java.util.Calendar.MINUTE, 0)
    }.timeInMillis

    /**
     * "No saldrá de la app jamás": what a fix leaves behind is kept in the
     * folder Android's backup never takes, not in the settings that are
     * backed up and exported. A fix is looked at once, however often it is
     * the last one the phone has; one of now carries the charger, and one
     * from before does not.
     */
    @Test
    fun `what a fix leaves behind stays on the phone, once`() {
        val battery = Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PLUGGED, BatteryManager.BATTERY_PLUGGED_AC)
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(battery)
        val wall = System.currentTimeMillis()
        val old = fix("network", 40.416812345678, -3.703812345678, wallAt(2, 3))
        Residence.note(context, old, wall)
        val once = Residence.placesForTest(context).written()
        Residence.note(context, old, wall)
        assertEquals("looked at twice", once, Residence.placesForTest(context).written())
        assertNull("a fix from before carries the charger", Residence.newestForTest()!!.charging)
        assertTrue("not kept where backup cannot take it", File(context.noBackupFilesDir, Castle.FILE).isFile)
        val prefs = PreferenceManager.getDefaultSharedPreferences(context).all.values.joinToString()
        assertFalse("kept in the settings", prefs.contains("40.41"))
        val fresh = fix("network", 40.5, -3.6, wall - 60_000L)
        Residence.note(context, fresh, wall)
        assertEquals("a fix of now does not", true, Residence.newestForTest()!!.charging)
        // The older one again, after a newer: once is enough.
        val after = Residence.placesForTest(context).written()
        Residence.note(context, old, wall)
        assertEquals("the older one, looked at again", after, Residence.placesForTest(context).written())
        // One from a clock set wrong says nothing, either way.
        Residence.note(context, fix("network", 41.0, 2.0, wall + 400 * DAY_MS), wall)
        Residence.rereadForTest()
        Residence.note(context, fix("network", 41.0, 2.0, wall - 400 * DAY_MS), wall)
        assertNull("a fix from another year", Residence.newestForTest())
        // Read back, the same.
        assertEquals(after, Residence.placesForTest(context).written())
    }

    /** Turned off, it forgets, and learns nothing more. */
    @Test
    fun `turned off, it forgets`() {
        val wall = System.currentTimeMillis()
        Residence.note(context, fix("network", HOME_LAT, HOME_LON, wallAt(3, 3)), wall)
        assertEquals(1, Residence.placesForTest(context).spots.size)
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(Prefs.RESIDENCE, false).commit()
        Residence.forget(context)
        Residence.note(context, fix("network", HOME_LAT, HOME_LON, wallAt(2, 3)), wall)
        assertFalse("the file is still there", File(context.noBackupFilesDir, Castle.FILE).exists())
        assertEquals(0, Residence.placesForTest(context).spots.size)
        assertNull("off, it still picks home", Residence.choose(context, null))
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(Prefs.RESIDENCE, true).commit()
    }

    /**
     * The fixes the phone already has, and home once it is learnt: with
     * four nights at home, a coarse fix a kilometre and a half off, that
     * could be there, writes home's square down for the sun to be worked
     * out from, and not its own; and one far away writes its own.
     */
    @Test
    fun `a fix at home writes home down`() {
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val wall = System.currentTimeMillis()
        for (k in 5 downTo 2) {
            val w = wobble(k, 20.0)
            val p = off(HOME_LAT, HOME_LON, w[0], w[1])
            Residence.note(context, fix("network", p[0], p[1], wallAt(k, 3)), wall)
        }
        assertNotNull("no home from four nights", Residence.learned(context, wall).home)
        val lm = context.getSystemService(LocationManager::class.java)
        val near = off(HOME_LAT, HOME_LON, 1_500.0, 30.0)
        shadowOf(lm).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix("network", near[0], near[1], wall - 30_000L, 2_000f))
        assertTrue(Whereabouts.lastKnown(context))
        assertEquals("home's latitude", 40.42, Whereabouts.written(context)!!.latitude, 0.0)
        assertEquals("home's longitude", -3.70, Whereabouts.written(context)!!.longitude, 0.0)
        assertFalse("the fix would have been the same", Whereabouts.coarse(near[0]) == 40.42)
        // And far away, the fix itself.
        val away = off(HOME_LAT, HOME_LON, 40_000.0, 0.0)
        shadowOf(lm).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix("network", away[0], away[1], wall - 20_000L))
        assertTrue(Whereabouts.lastKnown(context))
        assertEquals("away, the fix", 40.78, Whereabouts.written(context)!!.latitude, 0.0)
    }

    /**
     * "Lectura del GPS cada vez que se active para ser usado por otra app":
     * while the clock is in front, every fix another app asks for is noted,
     * through the passive provider; and none once it is not.
     */
    @Test
    fun `fixes other apps ask for are noted while the clock is in front`() {
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        Whereabouts.listen(context, Looper.getMainLooper())
        assertTrue("not listening", Whereabouts.listeningForTest())
        val lm = context.getSystemService(LocationManager::class.java)
        val wall = System.currentTimeMillis()
        shadowOf(lm).simulateLocation(fix(LocationManager.PASSIVE_PROVIDER, HOME_LAT, HOME_LON, wall))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("the fix another app asked for", wall, Residence.newestForTest()?.atMs)
        Whereabouts.stopListening(context)
        assertFalse("still listening", Whereabouts.listeningForTest())
        shadowOf(lm).simulateLocation(fix(LocationManager.PASSIVE_PROVIDER, 41.0, 2.0, wall + 30 * 60_000L))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("noted after it stopped listening", wall, Residence.newestForTest()?.atMs)
    }

    /**
     * In the app: while the clock is in front it listens for other apps'
     * fixes and watches whether the phone lies still; once it is not, it
     * does neither.
     */
    @Test
    fun `the clock listens and watches only while it is in front`() {
        shadowOf(context as android.app.Application).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putBoolean(Prefs.LOCATION_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .commit()
        // A phone with something to feel it move by; with nothing, it is not known to lie still.
        val sensors = context.getSystemService(android.hardware.SensorManager::class.java)
        shadowOf(sensors).addSensor(org.robolectric.shadows.ShadowSensor.newInstance(android.hardware.Sensor.TYPE_ACCELEROMETER))
        org.robolectric.Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue("in front and not listening", Whereabouts.listeningForTest())
            assertEquals("in front and not watching", false, Residence.stillAt(SystemClock.elapsedRealtime()))
            // Left alone for twenty minutes it lies still; tilted, it no longer does.
            ShadowSystemClock.advanceBy(Duration.ofMinutes(21))
            assertEquals("twenty minutes untouched", true, Residence.stillAt(SystemClock.elapsedRealtime()))
            val level = org.robolectric.shadows.ShadowSensorManager.createSensorEvent(3, android.hardware.Sensor.TYPE_ACCELEROMETER)
            level.values[0] = 0.05f
            level.values[1] = 9.8f
            level.values[2] = 0.3f
            shadowOf(sensors).sendSensorEventToListeners(level)
            assertEquals("a table's shake moved it", true, Residence.stillAt(SystemClock.elapsedRealtime()))
            val tilted = org.robolectric.shadows.ShadowSensorManager.createSensorEvent(3, android.hardware.Sensor.TYPE_ACCELEROMETER)
            tilted.values[0] = 4f
            tilted.values[1] = 8.9f
            tilted.values[2] = 0.5f
            shadowOf(sensors).sendSensorEventToListeners(tilted)
            assertEquals("picked up and still lying still", false, Residence.stillAt(SystemClock.elapsedRealtime()))
            c.pause()
            assertFalse("gone and still listening", Whereabouts.listeningForTest())
            assertNull("gone and still watching", Residence.stillAt(SystemClock.elapsedRealtime()))
        }
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        AlarmStore.forget()
    }

    /**
     * "Úsalos también para determinar si se está empleando la app en
     * interior o exterior (como por ejemplo si está conectado al wifi
     * doméstico…)": on the home's own network the glass starts from the
     * room, 0.98, before any light is read; on another, from the wireless
     * network's or none's.
     */
    @Test
    fun `on the home network the glass starts from the room`() {
        Residence.keepForTest(context, recent(nights(5, -1, HOME_LAT, HOME_LON, network = 77L, charging = true)))
        Residence.networkForTest = 77L
        assertTrue("on the home network and not told so", Residence.onHomeNetwork(context))
        val home = Ambience(context)
        home.start(light = false)
        assertEquals("on the home network", Surroundings.ON_HOME_NETWORK, home.indoors, 0.0)
        home.stop()
        Residence.networkForTest = 55L
        assertFalse(Residence.onHomeNetwork(context))
        val elsewhere = Ambience(context)
        elsewhere.start(light = false)
        assertTrue("elsewhere as sure as at home: ${elsewhere.indoors}", elsewhere.indoors < Surroundings.ON_HOME_NETWORK)
        elsewhere.stop()
    }

    /**
     * And the settings say what it has learnt, never where: nothing yet;
     * how many of the nights it needs; home, from how many and how sure,
     * and whether its network is known; of how many places; and, turned
     * off, that it is not learning — having forgotten. Pressed, once there
     * is something to forget, it offers to, and does.
     */
    @Test
    fun `the settings say what it has learnt and never where`() {
        fun open(): androidx.preference.Preference {
            val controller = org.robolectric.Robolectric.buildActivity(SettingsActivity::class.java).setup()
            val fragment = SettingsActivity.VeryAdvancedSettingsFragment()
            controller.get().supportFragmentManager.beginTransaction()
                .replace(R.id.settings_container, fragment).commitNow()
            return fragment.findPreference("pref_residence_seen")!!
        }
        fun row(): String = open().summary.toString()
        fun of(places: Int, said: String) = context.getString(R.string.pref_residence_places, said, places, context.getString(R.string.castle_chip))
        assertFalse("nothing to forget, and pressed", open().isSelectable)
        assertEquals(context.getString(R.string.pref_residence_nothing), row())
        Residence.keepForTest(context, recent(nights(2, -1, HOME_LAT, HOME_LON)))
        assertEquals(of(1, context.getString(R.string.pref_residence_learning, 2, 3)), row())
        Residence.keepForTest(context, recent(nights(4, -1, HOME_LAT, HOME_LON)))
        val alone = Residence.learned(context).home!!
        assertEquals(of(1, context.getString(R.string.pref_residence_found, 4, Math.round(alone.accuracyM).toInt())), row())
        Residence.keepForTest(context, recent(nights(4, -1, HOME_LAT, HOME_LON, network = 77L, charging = true)))
        val home = Residence.learned(context).home!!
        val said = row()
        assertEquals(of(1, context.getString(R.string.pref_residence_found_network, 4, Math.round(home.accuracyM).toInt())), said)
        assertFalse("the row says where", said.contains("40.4") || said.contains("3.70"))
        // Pressed, it asks, and forgets the places and the last position.
        Whereabouts.remember(context, HOME_LAT, HOME_LON)
        val seen = open()
        assertTrue("something to forget, and not pressed", seen.isSelectable)
        seen.performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val asked = org.robolectric.shadows.ShadowDialog.getLatestDialog() as androidx.appcompat.app.AlertDialog
        assertEquals("forgotten before it was asked", 1, Residence.placesForTest(context).spots.size)
        asked.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(context.getString(R.string.pref_residence_nothing), seen.summary.toString())
        assertFalse("nothing left, and pressed", seen.isSelectable)
        assertFalse("the file is still there", File(context.noBackupFilesDir, Castle.FILE).exists())
        assertNull("the last position is still there", Whereabouts.written(context))
        Residence.keepForTest(context, recent(nights(4, -1, HOME_LAT, HOME_LON)))
        // Off: forgotten, and said so.
        val controller = org.robolectric.Robolectric.buildActivity(SettingsActivity::class.java).setup()
        val fragment = SettingsActivity.VeryAdvancedSettingsFragment()
        controller.get().supportFragmentManager.beginTransaction()
            .replace(R.id.settings_container, fragment).commitNow()
        val switch = fragment.findPreference<androidx.preference.SwitchPreferenceCompat>(Prefs.RESIDENCE)!!
        if (switch.callChangeListener(false)) switch.isChecked = false
        assertEquals(context.getString(R.string.pref_residence_off), fragment.findPreference<androidx.preference.Preference>("pref_residence_seen")!!.summary.toString())
        assertFalse("off and not forgotten", File(context.noBackupFilesDir, Castle.FILE).exists())
        PreferenceManager.getDefaultSharedPreferences(context).edit().putBoolean(Prefs.RESIDENCE, true).commit()
    }

    // ------------------------------------------------------------ home now

    /**
     * For the bedside clock — see [Nightstand] — whether the phone is at
     * home this minute: what now says, never habit. The home's network by
     * either of its names, or a fix of the last minutes within reach of
     * home; nothing else is home, and nothing at all, nor any home learnt,
     * is not knowing — where [Residence.where] would still have worked
     * from home.
     */
    @Test
    fun `at home now is what now says, not habit`() {
        val learned = learn(nights(6, -1, HOME_LAT, HOME_LON, network = 77L, charging = true), now)
        assertNotNull(learned.home)
        assertEquals("on the home's network", true, Residence.atHomeNow(learned, null, now, 77L, 0L, emptySet()))
        assertEquals("by its link, learnt as the network itself", true, Residence.atHomeNow(learned, null, now, 0L, 77L, emptySet()))
        assertEquals("by its link, seen with it", true, Residence.atHomeNow(learned, null, now, 55L, 66L, setOf(66L)))
        assertNull("on another network", Residence.atHomeNow(learned, null, now, 55L, 56L, setOf(66L)))
        val nearby = off(HOME_LAT, HOME_LON, 60.0, -40.0)
        val away = off(HOME_LAT, HOME_LON, 2_000.0, 0.0)
        fun fixAt(p: DoubleArray, ago: Long) = Residence.Sighting(now - ago, p[0], p[1], 30.0, 60, null, null, 0L)
        assertEquals("a fix of minutes ago at home", true, Residence.atHomeNow(learned, fixAt(nearby, 5 * 60_000L), now, 0L, 0L, emptySet()))
        assertEquals("a fix of minutes ago two kilometres off", false, Residence.atHomeNow(learned, fixAt(away, 5 * 60_000L), now, 0L, 0L, emptySet()))
        assertEquals("on the edge of now", true, Residence.atHomeNow(learned, fixAt(nearby, Residence.NOW_MS), now, 0L, 0L, emptySet()))
        assertNull("past it", Residence.atHomeNow(learned, fixAt(nearby, Residence.NOW_MS + 1), now, 0L, 0L, emptySet()))
        assertEquals("the network is now, the fix minutes ago", true, Residence.atHomeNow(learned, fixAt(away, 5 * 60_000L), now, 77L, 0L, emptySet()))
        assertEquals("where the app works from, with nothing to go on", Residence.Why.HOME, Residence.where(learned, null, now, 0L)!!.why)
        assertNull("nothing to go on", Residence.atHomeNow(learned, null, now, 0L, 0L, emptySet()))
        val none = learn(emptyList(), now)
        assertNull("no home learnt", Residence.atHomeNow(none, fixAt(nearby, 60_000L), now, 77L, 77L, setOf(77L)))
    }

    /**
     * From behind — where the bedside clock asks — a phone does not say
     * which access point it is on, which is what the home's network was
     * learnt by when precise location is allowed: so, with the clock in
     * front, what that network says of itself is noted beside it, and is
     * enough from behind. Only for the home's own networks, kept where
     * backup never takes it, and forgotten with the rest.
     */
    @Test
    fun `from behind, the home is known by what its network says of itself`() {
        val sleptAt = recent(nights(5, -1, HOME_LAT, HOME_LON, network = 77L, charging = true))
        Residence.keepForTest(context, sleptAt)
        Residence.networkForTest = 77L
        Residence.linkForTest = 66L
        Residence.noteLink(context)
        Residence.networkForTest = 66L
        assertEquals("from behind, by the link", true, Residence.atHomeNow(context))
        Residence.networkForTest = 44L
        Residence.linkForTest = 44L
        assertNull("another building's", Residence.atHomeNow(context))
        // Seen beside a network that is not the home's: not kept.
        Residence.networkForTest = 55L
        Residence.linkForTest = 45L
        Residence.noteLink(context)
        Residence.networkForTest = 45L
        assertNull("a link seen with another network", Residence.atHomeNow(context))
        // Nor do a night's worth of other places' crowd the home's out.
        for (k in 0 until 40) {
            Residence.networkForTest = 1_000L + k
            Residence.linkForTest = 2_000L + k
            Residence.noteLink(context)
        }
        Residence.networkForTest = 66L
        Residence.linkForTest = 66L
        assertEquals("the home's link, after forty other places", true, Residence.atHomeNow(context))
        val file = File(context.noBackupFilesDir, Castle.FILE)
        assertTrue("not kept where backup cannot take it", file.isFile)
        // And all of it from what is written down, the app killed since.
        Residence.rereadForTest()
        assertEquals("the home's link, read back", true, Residence.atHomeNow(context))
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit().putBoolean(Prefs.RESIDENCE, false).commit()
        Residence.networkForTest = 77L
        assertNull("not learning", Residence.atHomeNow(context))
        prefs.edit().putBoolean(Prefs.RESIDENCE, true).commit()
        Residence.forget(context)
        assertFalse("forgotten with the rest", file.exists())
        Residence.keepForTest(context, sleptAt)
        Residence.networkForTest = 66L
        Residence.linkForTest = 66L
        assertNull("the link, once forgotten", Residence.atHomeNow(context))
        // A move: the link of the old home's network says nothing of the new.
        Residence.networkForTest = 77L
        Residence.noteLink(context)
        Residence.networkForTest = 66L
        assertEquals(true, Residence.atHomeNow(context))
        val moved = off(HOME_LAT, HOME_LON, 9_000.0, 4_000.0)
        Residence.keepForTest(
            context,
            recent(nights(5, -60, HOME_LAT, HOME_LON, network = 77L, charging = true) + nights(9, -1, moved[0], moved[1], network = 88L, charging = true))
        )
        assertEquals("the new home's network", setOf(88L), Residence.learned(context).networks)
        assertNull("the old home's link", Residence.atHomeNow(context))
    }

    /** What is kept of the links is little: each once, the newest [Places.MOST_LINKS] of them. */
    @Test
    fun `the links kept are few, and the newest`() {
        Residence.keepForTest(context, recent(nights(5, -1, HOME_LAT, HOME_LON, network = 77L, charging = true)))
        Residence.networkForTest = 77L
        Residence.linkForTest = 66L
        Residence.noteLink(context)
        Residence.noteLink(context)
        fun kept(): Int {
            Residence.rereadForTest()
            return Residence.placesForTest(context).spots.single().nets.single().links.size
        }
        assertEquals("noted twice", 1, kept())
        for (k in 0 until 40) {
            Residence.linkForTest = 3_000L + k
            Residence.noteLink(context)
        }
        assertEquals("kept", Places.MOST_LINKS, kept())
        Residence.networkForTest = 3_039L
        Residence.linkForTest = 3_039L
        assertEquals("the newest", true, Residence.atHomeNow(context))
        Residence.networkForTest = 66L
        Residence.linkForTest = 66L
        assertNull("the oldest", Residence.atHomeNow(context))
    }

    /** The link is noted with the clock in front, which is where the phone says which access point it is on. */
    @Test
    fun `the clock in front notes the home's link`() {
        Residence.keepForTest(context, recent(nights(5, -1, HOME_LAT, HOME_LON, network = 77L, charging = true)))
        Residence.networkForTest = 77L
        Residence.linkForTest = 66L
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .commit()
        org.robolectric.Robolectric.buildActivity(MainActivity::class.java).use { it.setup() }
        Residence.networkForTest = 66L
        assertEquals(true, Residence.atHomeNow(context))
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    /**
     * And what the network says of itself is the same thing whichever way
     * it is asked: in front, with the access point unknown; and from
     * behind when Android holds the network back from an app behind and
     * says none is in use — the building's is still there to be read. A
     * phone on its own data has none.
     */
    @Test
    fun `what the network says of itself, held back or not`() {
        Residence.networkForTest = null
        Residence.linkForTest = null
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java)
        val shadow = shadowOf(cm)
        shadow.clearAllNetworks()
        // Robolectric finds the network in use by its type, so each is
        // numbered by its type.
        val wifi = org.robolectric.shadows.ShadowNetwork.newInstance(android.net.ConnectivityManager.TYPE_WIFI)
        val info = org.robolectric.shadows.ShadowNetworkInfo.newInstance(
            android.net.NetworkInfo.DetailedState.CONNECTED, android.net.ConnectivityManager.TYPE_WIFI, 0, true,
            android.net.NetworkInfo.State.CONNECTED
        )
        shadow.addNetwork(wifi, info)
        val caps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(caps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        shadow.setNetworkCapabilities(wifi, caps)
        val lp = android.net.LinkProperties()
        lp.setDnsServers(listOf(java.net.InetAddress.getByName("192.168.1.1")))
        lp.domains = "lan"
        shadow.setLinkProperties(wifi, lp)
        shadow.setActiveNetworkInfo(info)
        val inFront = Residence.networkNow(context)
        val link = Residence.linkNow(context)
        println("MEASURE the network in front %x, its link %x".format(inFront, link))
        assertTrue("nothing said", link != 0L)
        assertEquals("the access point unknown", inFront, link)
        shadow.setDefaultNetworkActive(false)
        println("MEASURE held back: the network in use %x, the link %x".format(Residence.networkNow(context), Residence.linkNow(context)))
        assertEquals("held back, the network in use", 0L, Residence.networkNow(context))
        assertEquals("held back, the link", link, Residence.linkNow(context))
        shadow.setDefaultNetworkActive(true)
        shadow.clearAllNetworks()
        val data = org.robolectric.shadows.ShadowNetwork.newInstance(android.net.ConnectivityManager.TYPE_MOBILE)
        val dataInfo = org.robolectric.shadows.ShadowNetworkInfo.newInstance(
            android.net.NetworkInfo.DetailedState.CONNECTED, android.net.ConnectivityManager.TYPE_MOBILE, 0, true,
            android.net.NetworkInfo.State.CONNECTED
        )
        shadow.addNetwork(data, dataInfo)
        val dataCaps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(dataCaps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_CELLULAR)
        shadow.setNetworkCapabilities(data, dataCaps)
        shadow.setLinkProperties(data, lp)
        shadow.setActiveNetworkInfo(dataInfo)
        assertEquals("the phone's own data", 0L, Residence.linkNow(context))
        // A tunnel in use over the building's wireless says what its far
        // end is: the building's own is the one read.
        shadow.clearAllNetworks()
        shadow.addNetwork(wifi, info)
        shadow.setNetworkCapabilities(wifi, caps)
        shadow.setLinkProperties(wifi, lp)
        val vpn = org.robolectric.shadows.ShadowNetwork.newInstance(android.net.ConnectivityManager.TYPE_VPN)
        val vpnInfo = org.robolectric.shadows.ShadowNetworkInfo.newInstance(
            android.net.NetworkInfo.DetailedState.CONNECTED, android.net.ConnectivityManager.TYPE_VPN, 0, true,
            android.net.NetworkInfo.State.CONNECTED
        )
        shadow.addNetwork(vpn, vpnInfo)
        val vpnCaps = org.robolectric.shadows.ShadowNetworkCapabilities.newInstance()
        shadowOf(vpnCaps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI)
        shadowOf(vpnCaps).addTransportType(android.net.NetworkCapabilities.TRANSPORT_VPN)
        shadow.setNetworkCapabilities(vpn, vpnCaps)
        val tunnel = android.net.LinkProperties()
        tunnel.setDnsServers(listOf(java.net.InetAddress.getByName("10.8.0.1")))
        tunnel.domains = "tunnel"
        shadow.setLinkProperties(vpn, tunnel)
        shadow.setActiveNetworkInfo(vpnInfo)
        assertEquals("a tunnel over the building's", link, Residence.linkNow(context))
    }

    /** "Inmovilidad prolongada": still from when it is last moved, for twenty minutes, while something watches. */
    @Test
    fun `lying still is twenty minutes unmoved`() {
        assertNull("nothing watching, and still", Residence.stillAt(SystemClock.elapsedRealtime()))
        Residence.moved(SystemClock.elapsedRealtime())
        assertEquals(false, Residence.stillAt(SystemClock.elapsedRealtime()))
        ShadowSystemClock.advanceBy(Duration.ofMinutes(21))
        assertEquals(true, Residence.stillAt(SystemClock.elapsedRealtime()))
        Residence.unwatched()
        assertNull(Residence.stillAt(SystemClock.elapsedRealtime()))
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS

        /** A day to count the tests' days from: the 1st of December 2026. */
        const val DAY0 = 20_423L

        /** Somewhere to live: the Puerta del Sol. */
        const val HOME_LAT = 40.4168
        const val HOME_LON = -3.7038
    }
}

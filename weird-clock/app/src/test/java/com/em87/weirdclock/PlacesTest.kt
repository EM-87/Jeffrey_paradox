package com.em87.weirdclock

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.os.SystemClock
import android.provider.Settings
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

/**
 * The moat: what is remembered of where the phone has been is as little
 * as will do, is gone in thirty days, and is in nothing that leaves the
 * phone.
 *
 * Eduardo's rules, signed: "un lugar sin visitas en 30 días se borra
 * solo", "también con el móvil apagado en esa fecha"; "los datos
 * personales no salen de la flash del móvil: ni copia de seguridad, ni
 * logs, ni portapapeles"; and coordinates as they come, "solo en memoria,
 * se descartan tras procesarlas".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PlacesTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val castle: File
        get() = File(context.noBackupFilesDir, Castle.FILE)

    @Before
    fun clean() {
        KeysForTest.fresh()
        Residence.forget(context)
        Whereabouts.forget(context)
    }

    @After
    fun leave() {
        Residence.forget(context)
        Whereabouts.forget(context)
        Residence.networkForTest = null
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
        KeysForTest.gone()
    }

    /** The day it is, noon to noon, in the tests' zone: Greenwich's. */
    private val today: Long
        get() = Math.floorDiv(System.currentTimeMillis() + java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) - DAY_MS / 2, DAY_MS)

    private fun seen(
        day: Long, hour: Double, lat: Double, lon: Double, accuracy: Double = 20.0,
        charging: Boolean? = null, network: Long = 0L
    ): Residence.Sighting {
        // The day runs from noon: one in the morning of it is the next date's.
        val at = day * DAY_MS + (if (hour < 12.0) DAY_MS else 0L) + (hour * HOUR_MS).toLong()
        return Residence.Sighting(at, lat, lon, accuracy, 0, charging, null, network)
    }

    /** Every file the app has on the phone that has any of [words] in it. */
    private fun filesWith(vararg words: String): List<String> =
        File(context.applicationInfo.dataDir).walkTopDown().filter { it.isFile }
            .filter { f -> f.readBytes().toString(Charsets.ISO_8859_1).let { text -> words.any { it in text } } }
            .map { it.name }.toList()

    // ---------------------------------------------------------- what is kept

    /**
     * A fix is looked at and let go. A week of nights, at a door with
     * seven decimals; and on the phone, afterwards, in all its files,
     * there is no fourth decimal of it — nor in the settings a third.
     */
    @Test
    fun `no fix is ever written down`() {
        val wall = System.currentTimeMillis()
        for (ago in 8 downTo 2) Residence.note(
            context,
            Location("network").apply {
                latitude = 43.1234567
                longitude = -5.7674321
                accuracy = 12f
                time = seen(today - ago, 3.0, 0.0, 0.0).atMs
            },
            wall
        )
        val home = Residence.learned(context).home
        assertNotNull("no home from seven nights", home)
        Whereabouts.remember(context, home!!.latitude, home.longitude)
        PreferenceManager.getDefaultSharedPreferences(context).edit().commit()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val kept = Castle.open(context)!!
        assertTrue("its block", "43.123" in kept && "5.767" in kept)
        assertEquals("its block, for anybody to read", emptyList<String>(), filesWith("43.123", "5.767"))
        assertEquals("its door", emptyList<String>(), filesWith("43.1234", "5.7674", "43.1235", "5.7675"))
        println("MEASURE all that is kept of seven nights: ${castle.length()} bytes, sealed: ${kept.replace('\n', '|')}")
        assertEquals("where it works from", 43.12, Whereabouts.written(context)!!.latitude, 0.0)
        assertEquals("where it works from", -5.77, Whereabouts.written(context)!!.longitude, 0.0)
    }

    /**
     * And not in memory either: what is worked with is what is written
     * down, its block and no finer, so that a clock that was closed and
     * one that never was know the same. And the same fix looked at again,
     * which happens at every opening, moves nothing and writes nothing.
     */
    @Test
    fun `what is in memory is no finer, and the same fix again says nothing`() {
        val all = Places()
        for (ago in 9 downTo 3) all.add(seen(today - ago, 3.0, 40.12345 + ago * 1e-5, -3.45678, network = 5L))
        val spot = all.spots.single()
        val again = Places.read(all.written())!!.spots.single()
        assertEquals("which door", again.latitude, spot.latitude, 1e-12)
        assertEquals("which door", again.longitude, spot.longitude, 1e-12)
        val before = all.written()
        assertFalse("the same fix is news", all.add(seen(today - 3, 3.0, 40.12345 + 3e-5, -3.45678, network = 5L)))
        assertEquals("the same fix moved it", before, all.written())
    }

    /** Where it is only by day is nobody's business, this clock's included: not a file, not a line. */
    @Test
    fun `where it spends the day is not kept`() {
        val all = Places()
        for (day in today - 20..today - 1) for (hour in listOf(12.5, 15.0, 18.0, 20.0)) {
            assertFalse("something changed", all.add(seen(day, hour, 40.0, -3.0, network = 5L)))
        }
        assertEquals(0, all.spots.size)
        Residence.keepForTest(context, (1..20L).map { seen(today - it, 15.0, 40.0, -3.0) })
        assertFalse("an empty file", castle.exists())
        // Once it has slept there, a day there is a visit.
        all.add(seen(today - 20, 3.0, 40.0, -3.0))
        assertTrue(all.add(seen(today - 2, 15.0, 40.0, -3.0)))
        assertEquals("the last visit", today - 2, all.spots.single().lastDay)
        assertEquals("a day is a night", 1, all.spots.single().nights)
    }

    /**
     * One night, one bed. The bar at half past eleven is where it slept
     * until the phone is at home at three; then it is not, and nothing is
     * left of the bar. Nor does a stop on the way home later take a night
     * from it that it is likelier to have been slept at home.
     */
    @Test
    fun `one night, one bed`() {
        val all = Places()
        all.add(seen(today - 3, 23.5, 40.02, -3.0))
        assertEquals(1, all.spots.size)
        all.add(seen(today - 3, 3.0, 40.0, -3.0, charging = true))
        assertEquals("the bar is still there", 1, all.spots.size)
        assertEquals("the wrong one", 40.0, all.spots.single().latitude, 0.0)
        all.add(seen(today - 3, 7.5, 40.05, -3.0))
        assertEquals("a café at half past seven", 1, all.spots.size)
        // Up at half past four, for a flight: an hour people are in bed at,
        // and yet not so likely as the charger at three.
        val flight = seen(today - 3, 4.5, 40.05, -3.0)
        assertTrue("not an hour anybody would sleep at", Residence.atHome(flight) >= Residence.NIGHT_P)
        all.add(flight)
        assertEquals("the last of the two, and not the likelier", listOf(40.0), all.spots.map { it.latitude })
        // A place it has slept at before keeps its other nights.
        val two = Places()
        two.add(seen(today - 4, 3.0, 40.02, -3.0))
        two.add(seen(today - 3, 23.5, 40.02, -3.0))
        two.add(seen(today - 3, 3.0, 40.0, -3.0, charging = true))
        val friend = two.spots.first { it.latitude == 40.02 }
        assertEquals("a night it was not there", 1, friend.nights)
        assertEquals("what its night is worth", Residence.byHour(3.0) * Places.faded(1), friend.scoreOn(today - 3), 1e-3)
        // And back there the same night, likelier still, has it back.
        two.add(seen(today - 3, 3.5, 40.02, -3.0, charging = true))
        assertEquals("the night, back", 2, friend.nights)
        assertEquals("both have it", 1, two.spots.size)
    }

    /**
     * A move two hundred metres down the same street is the same place,
     * for all a fix can tell, and its middle does not budge from its
     * block. But it does not go on saying it is as sure of it as it was:
     * what the old nights were worth fades, and it says how far off it is.
     */
    @Test
    fun `a move down the street is said to be as far off as it is`() {
        val before = (61..360L).map { seen(today - it, 3.0, 40.0, -3.0) }
        val after = (1..60L).map { seen(today - it, 3.0, 40.0018, -3.0) }
        val sure = Places.of(before).spots.single().accuracyM
        val all = Places.of(before + after)
        val now = all.spots.single()
        val off = Residence.distanceM(now.latitude, now.longitude, 40.0018, -3.0)
        println("MEASURE sixty nights down the street: %.0f m off, said to within %.0f; before it, %.0f".format(off, now.accuracyM, sure))
        assertTrue("so sure before: $sure", sure < 90.0)
        assertTrue("off by $off and says ${now.accuracyM}", now.accuracyM > 0.8 * off)
        assertEquals("nights", 360, now.nights)
    }

    /**
     * What is written down is all of it or none, and with no room for it
     * what there was is still there; and forgotten, nothing at all is left,
     * not the salt that would tell the same networks again.
     */
    @Test
    fun `all of it is kept or none, and forgotten none is left`() {
        val folder = context.noBackupFilesDir
        assertTrue(Castle.keep(context, "one"))
        val spare = File(folder, Castle.FILE + ".new")
        assertFalse("half of it, left about", spare.exists())
        spare.mkdir()
        assertFalse("kept, with nowhere to put it", Castle.keep(context, "two"))
        assertEquals("what there was", "one", Castle.open(context))
        spare.delete()
        File(folder, Residence.SALT_FILE).writeBytes(ByteArray(16))
        for (name in Residence.BEFORE) File(folder, name).writeText("5,40.0,-3.0")
        Residence.forget(context)
        assertEquals("left behind", emptyList<String>(), folder.list()!!.filter { it.startsWith("residence") || it.startsWith(Castle.FILE) })
    }

    // ----------------------------------------------------------- thirty days

    /** "Un lugar sin visitas en 30 días se borra solo": on the thirtieth it is there, on the thirty-first it is not; and its networks by themselves the same. */
    @Test
    fun `thirty days and no more`() {
        fun all() = Places.of(
            listOf(
                seen(today - 40, 3.0, 40.0, -3.0, network = 7L), seen(today - 30, 3.0, 40.0, -3.0, network = 8L),
                seen(today - 12, 3.0, 41.0, -3.0)
            )
        )
        val on = all()
        assertTrue("a network forty days unseen is still there", on.expire(today))
        assertEquals("struck out on the thirtieth day", 2, on.spots.size)
        assertEquals("what is left of its networks", listOf(8L), on.spots.first { it.latitude == 40.0 }.nets.map { it.hash })
        assertFalse("something else due on the thirtieth day", on.expire(today))
        assertEquals("the day it falls due", today + 1, on.due())
        val past = all()
        assertTrue("still there on the thirty-first", past.expire(today + 1))
        assertEquals(listOf(41.0), past.spots.map { it.latitude })
        assertEquals("the next", today - 12 + 31, past.due())
        assertNull(Places().due())
    }

    /**
     * "También con el móvil apagado en esa fecha": the phone is put away
     * and started again five weeks later, and nobody opens the clock.
     */
    @Test
    fun `a phone switched off on the day forgets when it is started`() {
        Residence.keepForTest(context, (32..40L).map { seen(today - it, 3.0, 40.0, -3.0) })
        assertTrue(castle.isFile)
        Residence.rereadForTest()
        RearmReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertFalse("still on the phone", castle.exists())
    }

    /**
     * And with it on and nobody opening the clock, a look is booked for
     * that day, which neither wakes the phone nor asks leave to be exact,
     * but is within the hour, where Android left to choose would take
     * three weeks more; and which putting the phone's clock ahead does not
     * bring on. What is not due yet stays, and has the next look booked
     * for it.
     */
    @Test
    fun `a clock nobody opens forgets as well`() {
        val manager = shadowOf(context.getSystemService(AlarmManager::class.java))
        fun booked() = manager.scheduledAlarms.filter {
            shadowOf(it.operation).savedIntent.action == ThirtyDays.ACTION
        }
        Residence.keepForTest(context, listOf(seen(today - 31, 3.0, 40.0, -3.0), seen(today - 5, 3.0, 41.0, -3.0)))
        val first = booked().single()
        assertEquals("the kind that wakes nobody", AlarmManager.ELAPSED_REALTIME, first.type)
        assertEquals("how late it may be", HOUR_MS, first.windowLengthMs)
        assertTrue("already due, and booked for later", first.triggerAtTime - SystemClock.elapsedRealtime() <= HOUR_MS)
        val intent = shadowOf(first.operation).savedIntent
        assertEquals(RearmReceiver::class.java.name, intent.component!!.className)
        Residence.rereadForTest()
        RearmReceiver().onReceive(context, intent)
        assertEquals("the one that was due", listOf(41.0), Residence.placesForTest(context).spots.map { it.latitude })
        assertFalse("the one that was due, on the phone", "40.000" in Castle.open(context)!!)
        val next = booked().single().triggerAtTime
        assertEquals("the next look, in days", 26.0, (next - SystemClock.elapsedRealtime()) / DAY_MS.toDouble(), 1.0)
        Residence.forget(context)
        assertEquals("nothing to look for, and a look booked", 0, booked().size)
    }

    /**
     * Two months ahead by hand, to see what the clock does in March, and
     * back: nothing is forgotten, because no month went by; nothing is
     * learnt there, where three in the morning may be tea; and the look
     * that is booked is by the count nobody can set, so that it does not
     * come on at once, and then again, for as long as it is March. Left
     * there for a week the clock is believed; and so is one the network
     * set, and one on a phone that has been started since.
     */
    @Test
    fun `a clock put ahead by hand and back costs nothing`() {
        val resolver = context.contentResolver
        fun byItself(yes: Boolean) = Settings.Global.putInt(resolver, Settings.Global.AUTO_TIME, if (yes) 1 else 0)
        fun started(times: Int) = Settings.Global.putInt(resolver, Settings.Global.BOOT_COUNT, times)
        fun left() = Residence.placesForTest(context).spots.size
        val booked = shadowOf(context.getSystemService(AlarmManager::class.java))
        val now = System.currentTimeMillis()
        val march = now + 60 * DAY_MS
        // A home learnt with the clock as the network has it, and then the
        // clock in its owner's hands.
        fun home() {
            byItself(true)
            Residence.keepForTest(context, (1..9L).map { seen(today - it, 3.0, 40.0, -3.0) })
            ThirtyDays.look(context, now)
            assertEquals("before it was touched", 1, left())
            byItself(false)
        }
        started(4)
        home()
        ThirtyDays.look(context, march)
        assertEquals("forgotten in March", 1, left())
        assertNotNull("no home in March", Residence.learned(context, march).home)
        val look = booked.scheduledAlarms.single { shadowOf(it.operation).savedIntent.action == ThirtyDays.ACTION }
        assertEquals("the look, in days", 30.0, (look.triggerAtTime - SystemClock.elapsedRealtime()) / DAY_MS.toDouble(), 1.0)
        Residence.rereadForTest()
        Residence.note(context, Location("network").apply { latitude = 41.0; longitude = -3.0; time = march; accuracy = 20f }, march)
        assertNull("something learnt in March", Residence.newestForTest())
        ThirtyDays.look(context, now)
        assertNotNull("no home when it is put back", Residence.learned(context, now).home)
        // Left there, three days and then five more.
        ThirtyDays.look(context, march)
        ShadowSystemClock.advanceBy(java.time.Duration.ofDays(3))
        ThirtyDays.look(context, march + 3 * DAY_MS)
        assertEquals("believed in three days", 1, left())
        ShadowSystemClock.advanceBy(java.time.Duration.ofDays(5))
        ThirtyDays.look(context, march + 8 * DAY_MS)
        assertEquals("not believed in a week", 0, left())
        // The phone started again since; and the network's own word for it.
        home()
        started(5)
        ThirtyDays.look(context, march)
        assertEquals("not believed when it is started again", 0, left())
        home()
        byItself(true)
        ThirtyDays.look(context, march)
        assertEquals("the network not believed", 0, left())
        // And a month that is a month is one whoever sets the clock.
        home()
        ShadowSystemClock.advanceBy(java.time.Duration.ofDays(32))
        ThirtyDays.look(context, now + 32 * DAY_MS)
        assertEquals("a month, and nothing forgotten", 0, left())
        byItself(true)
    }

    /**
     * A phone that keeps its location off is at home every night all the
     * same, and its home's network says so: a visit, asked from in front
     * or from behind, that keeps the place for thirty days more. One at
     * home on another network, or none, is not.
     */
    @Test
    fun `a home gone back to with the location off is not forgotten`() {
        fun kept(network: Long, link: Long, ask: () -> Unit): Long? {
            Residence.keepForTest(context, (20..28L).map { seen(today - it, 3.0, 40.0, -3.0, network = 7L) })
            Residence.networkForTest = network
            Residence.linkForTest = link
            ask()
            Residence.rereadForTest()
            return Residence.placesForTest(context).spots.single().lastDay - today
        }
        try {
            assertEquals("from in front", 0L, kept(7L, 0L) { Residence.choose(context, null) })
            assertEquals("from behind", 0L, kept(0L, 7L) { Residence.atHomeNow(context) })
            assertEquals("another network", -20L, kept(9L, 9L) { Residence.choose(context, null); Residence.atHomeNow(context) })
            assertEquals("none", -20L, kept(0L, 0L) { Residence.choose(context, null); Residence.atHomeNow(context) })
            // And its nights are what they were.
            kept(7L, 0L) { Residence.choose(context, null) }
            assertEquals(9, Residence.learned(context).home!!.nights)
        } finally {
            Residence.linkForTest = null
        }
    }

    /** Nothing older than that is acted on either, though no look was ever made: asked where home is, it strikes out first. */
    @Test
    fun `nothing older than thirty days is home`() {
        Residence.keepForTest(context, (31..45L).map { seen(today - it, 3.0, 40.0, -3.0, network = 7L) })
        Residence.rereadForTest()
        assertNull(Residence.learned(context).home)
        assertNull(Residence.choose(context, null))
        Residence.networkForTest = 7L
        assertFalse(Residence.onHomeNetwork(context))
        assertFalse(castle.exists())
    }

    // ------------------------------------------------------- kept and read back

    /**
     * Killed after every look — which is what becomes of a clock on a
     * phone — it learns what it would have without: the same home to
     * within a block, on as many nights, and its network.
     */
    @Test
    fun `it learns as well killed after every look`() {
        val wall = System.currentTimeMillis()
        val list = (20 downTo 1).map { k ->
            val a = k * 2.399963
            seen(today - k, 3.0, 40.4168 + 25.0 * Math.cos(a) / 111_133.0, -3.7038 + 25.0 * Math.sin(a) / 84_800.0, network = 7L)
        }
        val straight = Residence.learn(Places.of(list), today)
        Residence.keepForTest(context, list.take(1))
        for (s in list.drop(1)) {
            Residence.rereadForTest()
            val kept = Places.read(Castle.open(context)!!)!!
            kept.expire(s.day)
            kept.add(s)
            Castle.keep(context, kept.written())
        }
        Residence.rereadForTest()
        val killed = Residence.learned(context, wall)
        assertEquals("nights", 20, killed.home!!.nights)
        assertEquals("its worth", straight.home!!.score, killed.home!!.score, 0.01)
        assertEquals("its network", setOf(7L), killed.networks)
        val miss = Residence.distanceM(killed.home!!.latitude, killed.home!!.longitude, 40.4168, -3.7038)
        println("MEASURE killed after every look: %.0f m off, said to within %.0f; straight through %.0f m off".format(
            miss, killed.home!!.accuracyM,
            Residence.distanceM(straight.home!!.latitude, straight.home!!.longitude, 40.4168, -3.7038)
        ))
        assertTrue("home is $miss m off", miss < killed.home!!.accuracyM)
    }

    /** What is written is read back the same, to the letter; and what is not what it wrote is nothing at all, and the clock starts again. */
    @Test
    fun `what is written down is read back, or nothing is`() {
        val all = Places.of(
            (1..9L).map { seen(today - it, 3.0, 40.0, -3.0, network = 7L) } + seen(today - 4, 15.0, 41.0, -3.0, network = 7L) +
                seen(today, 3.0, -33.9, 179.9996, accuracy = 2_000.0, network = -8L)
        )
        all.spots.first().nets.single().links.addAll(listOf(5L, -6L))
        val text = all.written()
        assertEquals(text, Places.read(text)!!.written())
        assertEquals("two places", 2, Places.read(text)!!.spots.size)
        assertEquals("seen elsewhere", 1, Places.read(text)!!.spots.first().nets.single().elsewhere)
        val wrong = listOf(
            "", "places 2\n", text.drop(1), text.replace("spot 40.000", "spot x"), text.replace("spot 40.000", "spot 400.000"),
            text.replace("net 7", "net seven"), text.lines().filter { !it.startsWith("spot") }.joinToString("\n"), "residence\n$text",
            // Cut short, at a line's end or in the middle of one.
            text.lines().take(2).joinToString("\n") + "\n", text.dropLast(9), text.dropLast(1), text + "\n"
        )
        for (w in wrong) assertNull("read: ${w.take(40)}", Places.read(w))
        castle.writeText(text.drop(1))
        Residence.rereadForTest()
        assertEquals("half a memory", 0, Residence.learned(context).count)
        Residence.note(context, Location("network").apply { latitude = 40.0; longitude = -3.0; time = seen(today - 1, 3.0, 0.0, 0.0).atMs; accuracy = 20f })
        assertEquals("and starts again", 1, Residence.learned(context).count)
    }

    /**
     * A build before this one kept every fix of four months, in plain
     * figures to the centimetre. The moment this one is put on the phone,
     * and before anybody opens it, they come down to what they are worth —
     * the same home, the same network, and what that has said of itself —
     * and are gone.
     */
    @Test
    fun `what the builds before this one kept is gone, and home is not`() {
        val raw = File(context.noBackupFilesDir, "residence.csv")
        val links = File(context.noBackupFilesDir, "residence.links")
        raw.writeText(
            (1..90L).joinToString("") { ago ->
                val night = seen(today - ago, 3.0, 0.0, 0.0).atMs
                "$night,40.4168123,-3.7038456,14.0,0,3,77\n" + "${night + 9 * HOUR_MS},40.4300001,-3.6900001,14.0,0,0,88\n"
            } + "garbled\n"
        )
        links.writeText("77,66\n88,55\n")
        File(context.noBackupFilesDir, "residence.csv.new").writeText("$today,40.4168123")
        Residence.rereadForTest()
        RearmReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertEquals("fixes still on the phone", emptyList<String>(), filesWith("40.4168", "3.7038", "40.43"))
        assertEquals("the files", emptyList<String>(), context.noBackupFilesDir.list()!!.filter { it.startsWith("residence.") && it != Residence.SALT_FILE })
        Residence.rereadForTest()
        val learned = Residence.learned(context)
        assertEquals("home", 40.417, learned.home!!.latitude, 0.0)
        assertEquals("its nights", 90, learned.home!!.nights)
        assertEquals("its network", setOf(77L), learned.networks)
        assertEquals("and no other place", 1, learned.count)
        Residence.networkForTest = 0L
        Residence.linkForTest = 66L
        assertEquals("by what its network says of itself", true, Residence.atHomeNow(context))
        Residence.linkForTest = null
    }

    // ------------------------------------------------- nothing leaves the phone

    /**
     * Where the app works from is most days home, and was in the settings,
     * to the metre: which Android takes to the Google account whole, and
     * the clock's own backup writes out in plain figures into a folder
     * somebody chose. It is in the file neither takes; it is moved there,
     * and made coarser, the first time anything asks, when the build is
     * put on the phone and when the clock is opened; and a backup written
     * before does not bring it back.
     */
    @Test
    fun `where it works from is in no backup`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        fun before() = prefs.edit().putFloat(Prefs.LAST_LATITUDE, 43.123456f).putFloat(Prefs.LAST_LONGITUDE, -5.765432f)
            .putString(Prefs.FACE, Face.ANALOG.key).commit()
        before()
        val old = Backup.export(context)
        RearmReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertFalse("in the settings", prefs.contains(Prefs.LAST_LATITUDE) || prefs.contains(Prefs.LAST_LONGITUDE))
        assertEquals("moved, to a hundredth", 43.12, Whereabouts.written(context)!!.latitude, 0.0)
        assertEquals("moved, to a hundredth", -5.77, Whereabouts.written(context)!!.longitude, 0.0)
        assertFalse("in the clock's own backup, before it is moved", "43.12" in old || Prefs.LAST_LATITUDE in old)
        // The file the rules leave out — see BackupRulesTest.
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("where it is written", listOf(PhoneOnly.FILE + ".xml"), filesWith("43.12", Prefs.LAST_LATITUDE))
        assertEquals("moved as it was", emptyList<String>(), filesWith("43.1234", "5.7654"))
        // A backup from before has it in it, and it is not taken from there.
        val had = org.json.JSONObject(old).apply {
            getJSONObject("entries").put(Prefs.LAST_LATITUDE, org.json.JSONObject().put("t", "f").put("v", 1.5))
                .put(Prefs.LAST_LONGITUDE, org.json.JSONObject().put("t", "f").put("v", 2.5))
        }.toString()
        assertNotNull(Backup.import(context, had))
        assertFalse(prefs.contains(Prefs.LAST_LATITUDE))
        assertEquals("another phone's", 43.12, Whereabouts.written(context)!!.latitude, 0.0)
        // Asked for by anything at all, it is moved first.
        before()
        DayNight.configure(context)
        assertFalse("read and not moved", prefs.contains(Prefs.LAST_LATITUDE))
        assertTrue(DayNight.hasFix())
        assertEquals(43.12, DayNight.latitudeNow(), 0.0)
        // And forgotten, it is nowhere.
        before()
        Whereabouts.forget(context)
        assertNull(Whereabouts.written(context))
        assertFalse(DayNight.hasFix())
        assertTrue(DayNight.wantsLocation(context))
    }

    /**
     * "Con el castillo roto o vacío, el reloj funciona igual." Whatever is
     * found where the places should be — nothing, rubbish, something
     * sealed by somebody else, or something that is not a file and can be
     * neither read nor written over — and whether or not the phone will
     * give its key, every face opens, looks at where it is, and tells the
     * time.
     */
    @Test
    fun `with the castle broken the clock is a clock`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        shadowOf(context as android.app.Application).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION)
        val rubbish = ByteArray(3_000) { (it * 73 + 11).toByte() }
        for ((what, make) in listOf<Pair<String, () -> Unit>>(
            "empty" to { castle.writeText("") }, "rubbish" to { castle.writeBytes(rubbish) },
            "another's" to { castle.writeBytes(byteArrayOf('W'.code.toByte(), 'C'.code.toByte(), 2, 12) + rubbish) },
            "a folder" to { castle.mkdir(); File(castle, "with something in it").writeText("x") },
            "no key given" to {
                Castle.keep(context, "places 1\nend\n")
                (Rampart.keys as KeysForTest).says = java.security.ProviderException("not now")
            }
        )) for (face in Face.values()) {
            castle.deleteRecursively()
            KeysForTest.fresh()
            make()
            Residence.rereadForTest()
            prefs.edit().clear().putString(Prefs.FACE, face.key).putBoolean(Prefs.FACE_ASKED, true).putBoolean(Prefs.OVERLAY_ASKED, true).commit()
            shadowOf(context.getSystemService(android.location.LocationManager::class.java)).setLastKnownLocation(
                "network", Location("network").apply { latitude = 40.42; longitude = -3.70; accuracy = 20f; time = seen(today - 1, 3.0, 0.0, 0.0).atMs }
            )
            org.robolectric.Robolectric.buildActivity(MainActivity::class.java).use { c ->
                c.setup()
                shadowOf(android.os.Looper.getMainLooper()).idle()
                assertFalse("$what, $face: it did not open", c.get().isFinishing)
            }
            assertEquals("$what, $face: it does not know where it is", 40.42, DayNight.latitudeNow(), 0.0)
            RearmReceiver().onReceive(context, Intent(ThirtyDays.ACTION))
        }
        castle.deleteRecursively()
    }

    /**
     * "Ni logs, ni portapapeles." Nothing that ever has where the phone is
     * in its hands says a word in the phone's log, which other people's
     * cables read; and nothing in the app puts anything on the clipboard.
     */
    @Test
    fun `where it is goes in no log and on no clipboard`() {
        val sources = File("src/main/java/com/em87/weirdclock").listFiles { f -> f.name.endsWith(".kt") }!!
        assertTrue("the source is not where this looks", sources.size > 100)
        val hands = sources.filter { f ->
            f.readText().let { text -> listOf("LAST_LATITUDE", "Whereabouts.", "Residence.", "latitudeNow", "location.Location", "Castle.").any { it in text } } ||
                f.name in listOf("Places.kt", "Castle.kt", "WeatherStore.kt", "WeatherSources.kt", "PhoneOnly.kt", "ThirtyDays.kt")
        }
        println("MEASURE what has where it is in its hands: ${hands.map { it.name.removeSuffix(".kt") }.sorted()}")
        assertTrue("too few: ${hands.map { it.name }}", hands.size > 10)
        val spoken = Regex("""\bLog\.[a-z]+\(|\bprintln\(|printStackTrace""")
        for (f in hands) for (line in f.readLines()) if (spoken.containsMatchIn(line)) {
            // The two that paint the globe say that a picture could not be made, and why: a picture's reasons.
            assertTrue("${f.name} says in the log: $line", f.name in listOf("HemisphereView.kt", "ClockWidgetProvider.kt"))
        }
        for (f in sources) assertFalse("${f.name} uses the clipboard", f.readText().let { "ClipboardManager" in it || "ClipData" in it })
    }

    /** What that square costs: a sunset, a few seconds out at the most. */
    @Test
    fun `a hundredth of a degree is seconds of a sunset`() {
        var worst = 0
        for (lat in listOf(-54.8049, 0.0049, 40.4149, 64.1449)) for (day in 0 until 365 step 30) {
            val at = 1_767_225_600_000L + day * DAY_MS
            val here = SolarTime.sunriseSunset(lat, -3.7049, at) ?: continue
            val there = SolarTime.sunriseSunset(Whereabouts.coarse(lat), Whereabouts.coarse(-3.7049), at) ?: continue
            worst = maxOf(worst, Math.abs(here.second - there.second), Math.abs(here.first - there.first))
        }
        println("MEASURE a square a kilometre wide moves a sunset by $worst minutes at the most")
        assertTrue("$worst minutes", worst <= 1)
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
    }
}

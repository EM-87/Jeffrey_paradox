package com.em87.weirdclock

import android.content.Context
import android.content.Intent
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.ProviderException

/**
 * The wall round the castle: what is kept of where the phone lives is
 * sealed with a key of the phone's, opens whole or not at all, and is of no
 * use to anybody who only has the file. See [Rampart] and [Castle].
 *
 * The key here is the tests' own, in the place of the phone's security
 * chip — see [KeysForTest]. That the phone's does the same is not something
 * that can be tried without a phone.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RampartTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val castle: File
        get() = File(context.noBackupFilesDir, Castle.FILE)

    private lateinit var keys: KeysForTest

    @Before
    fun clean() {
        keys = KeysForTest.fresh()
        Residence.forget(context)
        Whereabouts.forget(context)
    }

    @After
    fun leave() {
        keys.says = null
        Residence.forget(context)
        Whereabouts.forget(context)
        KeysForTest.gone()
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    /** Five nights at one place, the last of them last night: a home. */
    private fun nights(): Places {
        val now = System.currentTimeMillis()
        val today = Math.floorDiv(now - DAY_MS / 2, DAY_MS)
        return Places.of((1..5L).map {
            Residence.Sighting((today - it) * DAY_MS + DAY_MS + 3 * HOUR_MS, 40.4168, -3.7038, 20.0, 0, null, null, 77L)
        })
    }

    private fun home() = Residence.learned(context).home

    /** The app killed and started again. */
    private fun again() = Residence.rereadForTest()

    // ------------------------------------------------------------- sealed

    /**
     * Nothing of it is there to be read, not the names of what is kept nor
     * how many; and the same thing kept twice is not the same twice, by a
     * number never used before.
     */
    @Test
    fun `what is kept says nothing by itself`() {
        val text = nights().written()
        val seen = HashSet<String>()
        repeat(500) {
            assertTrue(Castle.keep(context, text))
            val file = castle.readBytes()
            assertTrue("not sealed", Rampart.isSealed(file))
            assertEquals("a number used before", true, seen.add(file.copyOfRange(4, 16).joinToString()))
            val read = file.toString(Charsets.ISO_8859_1)
            for (word in listOf("places", "spot", "net", "40.41", "3.70", "77")) assertFalse("$word is there to be read", it == 0 && word.length > 2 && word in read)
        }
        assertEquals("a key for every keeping", 1, keys.made)
        assertEquals(text, Castle.open(context))
        println("MEASURE sealed, ${text.length} bytes are ${castle.length()}")
    }

    /** The day a place is struck out it is struck out there and then: nobody has opened the clock, and once it has answered the phone may put an end to it. */
    @Test
    fun `what is thirty days old does not wait to go`() {
        val now = System.currentTimeMillis()
        val today = Math.floorDiv(now, DAY_MS)
        fun night(ago: Long, latitude: Double) =
            Residence.Sighting((today - ago) * DAY_MS + 3 * HOUR_MS, latitude, -3.7038, 20.0, 0, null, null, 0L)
        // The older of them is not yet a month older than the other: with
        // forty days it was struck out as they were put together, and there
        // was nothing here to be struck out by anybody.
        Castle.keep(context, Places.of(listOf(night(31, 41.0), night(2, 40.0))).written())
        assertEquals("set up wrong", setOf(41.0, 40.0), Places.read(Castle.open(context)!!)!!.spots.map { it.latitude }.toSet())
        again()
        val waiting = ArrayList<() -> Unit>()
        Residence.aside = { waiting += it }
        RearmReceiver().onReceive(context, Intent(ThirtyDays.ACTION))
        assertEquals("still there", listOf(40.0), Places.read(Castle.open(context)!!)!!.spots.map { it.latitude })
        assertEquals("left for later", 0, waiting.size)
    }

    /** Nor does how long it is: a home, or a home and five beds away from it, and the file is of a length. */
    @Test
    fun `its length does not say how many places there are`() {
        val lengths = (1..6).map { beds ->
            val today = Math.floorDiv(System.currentTimeMillis(), DAY_MS)
            val places = Places.of((1..beds).map {
                Residence.Sighting((today - it) * DAY_MS + 3 * HOUR_MS, 40.0 + it, -3.7038, 20.0, 0, null, null, 70L + it)
            })
            assertEquals("set up wrong", beds, places.spots.size)
            assertTrue(Castle.keep(context, places.written()))
            assertEquals(places.written(), Castle.open(context))
            castle.length()
        }
        assertEquals("lengths: $lengths", 1, lengths.toSet().size)
    }

    /** What opens and cannot be made out is no use to anybody, and does not stay. */
    @Test
    fun `what cannot be made out is wiped`() {
        for (sealed in listOf(false, true)) {
            if (sealed) Castle.keep(context, "places 9\nwho knows\nend\n") else castle.writeText("places 9\nwho knows\nend\n")
            again()
            assertEquals(0, Residence.learned(context).count)
            assertFalse("sealed $sealed: still there", castle.exists())
            assertNull("sealed $sealed: its key is still there", keys.there)
        }
    }

    /** One byte of it changed, any byte, or any of it missing, and none of it comes out; and it is thrown away, key and all, and learning starts again. */
    @Test
    fun `a byte changed and none of it opens`() {
        val text = nights().written()
        assertTrue(Castle.keep(context, text))
        val size = castle.length().toInt()
        for (at in 4 until size) {
            assertTrue(Castle.keep(context, text))
            castle.writeBytes(castle.readBytes().also { it[at] = (it[at].toInt() xor 1).toByte() })
            assertNull("byte $at of $size changed, and it opened", Castle.open(context))
            assertFalse("byte $at: still there", castle.exists())
            assertNull("byte $at: its key is still there", keys.there)
        }
        for (length in (4 until 40) + (40 until size step 7) + (size - 1)) {
            assertTrue(Castle.keep(context, text))
            castle.writeBytes(castle.readBytes().copyOf(length))
            assertNull("$length bytes of $size, and it opened", Castle.open(context))
        }
        // The first bytes say what it is: without them it is not what it says.
        for (at in 0 until 4) {
            assertTrue(Castle.keep(context, text))
            castle.writeBytes(castle.readBytes().also { it[at] = (it[at].toInt() xor 1).toByte() })
            again()
            assertEquals("byte $at", 0, Residence.learned(context).count)
        }
        assertTrue("it does not start again", Castle.keep(context, text))
        assertEquals(text, Castle.open(context))
    }

    /** The file on another phone, whose chip has another key, or has none yet: noise. */
    @Test
    fun `a file taken to another phone does not open`() {
        Castle.keep(context, nights().written())
        val stolen = castle.readBytes()
        val other = KeysForTest.fresh()
        castle.writeBytes(stolen)
        assertNull("with no key", Castle.open(context))
        assertEquals("a key made to open with", 0, other.made)
        other.make()
        castle.writeBytes(stolen)
        assertNull("with another key", Castle.open(context))
        // And not on this one either, once it has forgotten.
        Rampart.keys = keys
        castle.writeBytes(stolen)
        assertNotNull("set up wrong", Castle.open(context))
        Residence.forget(context)
        assertNull("the key outlives what it kept", keys.there)
        castle.writeBytes(stolen)
        assertNull("a copy of what was forgotten opens", Castle.open(context))
    }

    /** What one thing was sealed as, another is not opened as. */
    @Test
    fun `one thing does not pass for another`() {
        val sealed = Rampart.seal("five".toByteArray(), "places")!!
        assertArrayEquals("five".toByteArray(), Rampart.open(sealed, "places"))
        try {
            Rampart.open(sealed, "habits")
            fail("it opened as something else")
        } catch (e: Rampart.Broken) {
            // As it should.
        }
        assertArrayEquals("nothing at all, sealed", ByteArray(0), Rampart.open(Rampart.seal(ByteArray(0), "places")!!, "places"))
    }

    // ---------------------------------------------------- from build to build

    /** What the build before this one left there in the clear is sealed the moment this one is put on the phone, and home is still home. */
    @Test
    fun `what was in the clear is sealed, and home is where it was`() {
        castle.writeText(nights().written())
        again()
        RearmReceiver().onReceive(context, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertTrue("still in the clear", Rampart.isSealed(castle.readBytes()))
        val home = home()!!
        again()
        assertEquals("another home", home.latitude, home()!!.latitude, 0.0)
        assertEquals("nights", 5, home()!!.nights)
        assertEquals("its network", setOf(77L), Residence.learned(context).networks)
        for (f in File(context.applicationInfo.dataDir).walkTopDown().filter { it.isFile }) {
            assertFalse("in the clear in ${f.name}", "spot 40.417" in f.readBytes().toString(Charsets.ISO_8859_1))
        }
    }

    // --------------------------------------------------- phones and their ways

    /**
     * With nowhere safe to keep a key, nothing is kept: what was there in
     * the clear is taken away, what is learnt is known while the clock is
     * running and no longer, and the settings say so.
     */
    @Test
    fun `a phone with no chip keeps nothing`() {
        val none = KeysForTest.none()
        castle.writeText(nights().written())
        again()
        assertNotNull("not known even while it runs", home())
        assertFalse("kept all the same", castle.exists())
        assertNull("a key left in no safe place", none.there)
        val asked = none.made
        Castle.keep(context, "again")
        assertEquals("another key made for nothing", asked, none.made)
        assertTrue("and not said", context.getString(R.string.castle_none) in row())
        again()
        assertNull("kept all the same", home())
        // The same with what the builds of before kept: four months of fixes.
        val raw = File(context.noBackupFilesDir, "residence.csv")
        raw.writeText("${System.currentTimeMillis() - DAY_MS},40.4168123,-3.7038456,14.0,0,3,77\n")
        again()
        Residence.learned(context)
        assertFalse("the fixes of before, in the clear", raw.exists())
        assertFalse(castle.exists())
    }

    /**
     * And one that had a chip and is found to have none any more — a phone
     * brought up to another Android, that answers otherwise — is the same
     * from then on: what was sealed is read once more, and then neither it
     * nor its key is left, which is what the settings say of it.
     */
    @Test
    fun `a chip not to be believed any more keeps nothing either`() {
        Castle.keep(context, nights().written())
        keys.safe = false
        again()
        assertNotNull("not known even while it runs", home())
        assertFalse("kept all the same", castle.exists())
        assertNull("a key left in no safe place", keys.there)
        assertTrue("and not said", context.getString(R.string.castle_none) in row())
        again()
        assertNull("kept all the same", home())
    }

    /** But one that does not say just now where its key is, is not one that has lost it. */
    @Test
    fun `a chip that will not say where the key is just now is given time`() {
        for (says in listOf(java.security.ProviderException("busy"), java.security.GeneralSecurityException("busy"))) {
            Castle.keep(context, nights().written())
            keys.saysOfWhere = says
            again()
            assertNotNull("not known", home())
            assertTrue("taken away", castle.exists())
            assertNotNull("its key with it", keys.there)
            keys.saysOfWhere = null
        }
    }

    /** The settings say that it is sealed, and where the key is. */
    @Test
    fun `the settings say where the key is`() {
        Castle.keep(context, nights().written())
        again()
        assertTrue(row(), context.getString(R.string.castle_chip) in row())
    }

    /**
     * In the clear is how the build before left it, when there was no key.
     * Once there is one, a file in the clear is somebody else's: a home of
     * their choosing, for the clock to believe in.
     */
    @Test
    fun `nobody's file in the clear is believed once there is a key`() {
        Castle.keep(context, nights().written())
        castle.writeText(nights().written().replace("spot 40.417 -3.704", "spot 51.501 -0.142"))
        again()
        assertNull("believed", home())
        assertFalse(castle.exists())
    }

    /** A key gone bad, which the phone will not so much as look at, is not in the way of the next for ever. */
    @Test
    fun `a key gone bad is taken away`() {
        Castle.keep(context, nights().written())
        val bad = keys.there
        keys.says = java.security.UnrecoverableKeyException("bad")
        keys.dropsAllTheSame = true
        castle.setLastModified(System.currentTimeMillis() - 4 * DAY_MS)
        again()
        assertNull(home())
        keys.says = null
        assertNull("still there", keys.there)
        assertTrue(Castle.keep(context, nights().written()))
        assertTrue("the same", keys.there !== bad)
    }

    private fun row(): String {
        org.robolectric.Robolectric.buildActivity(SettingsActivity::class.java).use { c ->
            c.setup()
            val fragment = SettingsActivity.VeryAdvancedSettingsFragment()
            c.get().supportFragmentManager.beginTransaction().replace(R.id.settings_container, fragment).commitNow()
            return fragment.findPreference<androidx.preference.Preference>("pref_residence_seen")!!.summary.toString()
        }
    }

    /**
     * A keystore that will not answer just now — it is started after the
     * phone is, and is busy at times — is not a castle broken into. What is
     * there is left, nothing is written over it, and the next time it
     * opens; but not for ever: three days, and it starts again.
     */
    @Test
    fun `a keystore that will not answer just now is given time`() {
        Castle.keep(context, nights().written())
        val before = castle.readBytes()
        for (why in listOf(ProviderException("busy"), java.security.KeyStoreException("not yet"))) {
            keys.says = why
            again()
            assertNull(home())
            keys.says = null
            // It answers now; but what it has learnt since is not what there was.
            Residence.note(context, android.location.Location("network").apply { latitude = 41.0; longitude = 2.0; time = System.currentTimeMillis() - DAY_MS; accuracy = 20f })
            assertFalse("written over", Castle.keep(context, "something else"))
            assertArrayEquals("touched", before, castle.readBytes())
            again()
            assertEquals("home, once it answers", 40.417, home()!!.latitude, 1e-9)
        }
        keys.says = ProviderException("for good")
        castle.setLastModified(System.currentTimeMillis() - 4 * DAY_MS)
        again()
        assertNull(home())
        assertFalse("kept for ever, and never to be opened", castle.exists())
        keys.says = null
        assertTrue("it does not start again", Castle.keep(context, nights().written()))
    }

    /** With no keystore at all, as here without the tests' own, the clock is a clock. */
    @Test
    fun `without a keystore nothing falls`() {
        KeysForTest.gone()
        assertFalse(Castle.keep(context, "one"))
        assertNull(Castle.open(context))
        assertFalse(Rampart.isSafe())
        Castle.raze(context)
        castle.writeBytes(byteArrayOf('W'.code.toByte(), 'C'.code.toByte(), 2, 12) + ByteArray(60))
        again()
        assertNull(home())
        Castle.raze(context)
    }

    // ----------------------------------------------------------- not a moment before

    /** With nothing learnt there is nothing to seal: no file and no key, though the clock is opened, and looks for what is over. */
    @Test
    fun `with nothing learnt there is no key`() {
        PreferenceManager.getDefaultSharedPreferences(context).edit()
            .putBoolean(Prefs.OVERLAY_ASKED, true).putBoolean(Prefs.FACE_ASKED, true).commit()
        org.robolectric.Robolectric.buildActivity(MainActivity::class.java).use { it.setup() }
        RearmReceiver().onReceive(context, Intent(ThirtyDays.ACTION))
        assertEquals(0, keys.made)
        assertFalse(castle.exists())
        assertFalse(Castle.kept(context))
    }

    /** Opened as the app starts, it is there when it is asked for; and is not opened twice. */
    @Test
    fun `it is opened before it is wanted`() {
        Castle.keep(context, nights().written())
        again()
        val was = Thread.getDefaultUncaughtExceptionHandler()
        try {
            (context.applicationContext as WeirdClockApp).onCreate()
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(was)
        }
        castle.delete()
        assertNotNull("not opened till now", home())
    }

    /** The chip takes its time, and there is a second hand going round: it is not asked to seal anything on the thread that draws. */
    @Test
    fun `the thread that draws does not wait for the chip`() {
        KeysForTest.onItsOwnThread()
        note(1)
        val until = System.nanoTime() + 20_000_000_000L
        while (!castle.exists() && System.nanoTime() < until) Thread.sleep(5)
        assertTrue("never written", castle.exists())
        assertFalse("asked while drawing", Thread.currentThread() in keys.askedOn)
        assertEquals(1, Places.read(Castle.open(context)!!)!!.spots.size)
    }

    /** A night at home, [ago] nights ago, noted as the phone would. */
    private fun note(ago: Long, latitude: Double = 40.4168) = Residence.note(context, android.location.Location("network").apply {
        this.latitude = latitude
        longitude = -3.7038
        accuracy = 20f
        time = (Math.floorDiv(System.currentTimeMillis(), DAY_MS) - ago) * DAY_MS + 3 * HOUR_MS
    })

    /** What is waiting to be written when it is all forgotten is not written after; and of two that wait, whichever goes first, the newer is what is kept. */
    @Test
    fun `what waits to be written is the newest, or nothing`() {
        val waiting = ArrayList<() -> Unit>()
        Residence.aside = { waiting += it }
        note(1)
        assertEquals("not left aside", 1, waiting.size)
        assertFalse(castle.exists())
        Residence.forget(context)
        waiting.removeAt(0)()
        assertFalse("written after it was forgotten", castle.exists())
        assertNull(keys.there)

        note(3)
        note(2, 40.9)
        note(1, 40.9)
        assertEquals(3, waiting.size)
        waiting[2]()
        waiting[0]()
        waiting[1]()
        assertEquals("an older one over the newer", 2, Places.read(Castle.open(context)!!)!!.spots.size)
    }

    /** "Prohibido para cualquier uso de seguridad": nothing here is made up from the hour, nor by a die that can be guessed. */
    @Test
    fun `no die that can be guessed`() {
        val sources = File("src/main/java/com/em87/weirdclock")
        for (name in listOf("Rampart.kt", "Castle.kt", "Residence.kt", "Places.kt")) {
            val text = File(sources, name).readText()
            for (die in listOf("Math.random", "java.util.Random", "kotlin.random", "import java.util.Random", "ANDROID_ID", "setSeed")) {
                assertFalse("$name uses $die", die in text)
            }
        }
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
        const val DAY_MS = 24 * HOUR_MS
    }
}

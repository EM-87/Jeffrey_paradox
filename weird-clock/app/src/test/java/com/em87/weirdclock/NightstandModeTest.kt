package com.em87.weirdclock

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.os.BatteryManager
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowKeyguardManager
import java.time.Duration

/**
 * The bedside clock on the screen: what the watch's request makes of the
 * app — see [MainActivity.EXTRA_NIGHTSTAND] — and how it ends.
 *
 * "La idea es poner el modo exposición … de esta manera salta solo cuando
 * te vas a la cama."
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w891dp-h411dp-land-xxhdpi")
class NightstandModeTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @Before
    fun setUp() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.ANALOG.key)
            .commit()
        AlarmStore.forget()
        plug(true)
        shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(true)
        locked(true, secure = true)
    }

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
        ShadowKeyguardManager.reset()
    }

    private fun plug(on: Boolean) {
        @Suppress("DEPRECATION")
        context.sendStickyBroadcast(
            Intent(Intent.ACTION_BATTERY_CHANGED)
                .putExtra(BatteryManager.EXTRA_PLUGGED, if (on) BatteryManager.BATTERY_PLUGGED_AC else 0)
        )
    }

    private fun locked(on: Boolean, secure: Boolean) {
        val keyguard = shadowOf(context.getSystemService(KeyguardManager::class.java))
        keyguard.setIsKeyguardSecure(secure)
        keyguard.setKeyguardLocked(on)
    }

    private fun idle(seconds: Long = 1) =
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))

    private fun up(intent: Intent = Nightstand.intent(context), look: (ActivityController<MainActivity>) -> Unit) {
        Robolectric.buildActivity(MainActivity::class.java, intent).use { c ->
            c.setup()
            idle()
            look(c)
        }
    }

    private fun overTheLock(app: MainActivity): Boolean = shadowOf(app).showWhenLocked

    private fun keptOn(app: MainActivity): Boolean =
        app.window.attributes.flags and WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON != 0

    @Test
    fun `the watch's request is the bedside clock`() {
        val before = System.currentTimeMillis()
        up { c ->
            val app = c.get()
            assertTrue("the bedside clock", app.nightstand)
            assertTrue("over the lock", overTheLock(app))
            assertTrue("turning the screen on", shadowOf(app).turnScreenOn)
            assertEquals("on its side", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, app.requestedOrientation)
            assertTrue("kept lit", keptOn(app))
            assertTrue("the clock's stage", app.exhibitForTest())
            assertTrue("when it came, noted", prefs.getLong(Prefs.NIGHTSTAND_CAME, 0L) >= before)
        }
    }

    @Test
    fun `opened by hand, it is the app as ever`() {
        up(Intent(context, MainActivity::class.java)) { c ->
            val app = c.get()
            assertFalse(app.nightstand)
            assertFalse(overTheLock(app))
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, app.requestedOrientation)
            assertEquals("came", 0L, prefs.getLong(Prefs.NIGHTSTAND_CAME, 0L))
        }
    }

    @Test
    fun `the charger coming out ends it`() {
        up { c ->
            val app = c.get()
            plug(false)
            context.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED))
            idle()
            assertFalse("still the bedside clock", app.nightstand)
            assertFalse("still over the lock", overTheLock(app))
            assertFalse("still turning the screen on", shadowOf(app).turnScreenOn)
            assertEquals("still on its side", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED, app.requestedOrientation)
            assertFalse("the request still there to be built again from", app.intent.getBooleanExtra(MainActivity.EXTRA_NIGHTSTAND, false))
            // And a second time on the charger in the same screen hears nothing more.
            context.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED))
            idle()
            assertFalse(app.nightstand)
        }
    }

    /** A charger taken out while nothing was listening is found out on the way back. */
    @Test
    fun `a charger that came out unheard ends it on the way back`() {
        up { c ->
            val app = c.get()
            c.pause()
            plug(false)
            c.resume()
            idle()
            assertFalse(app.nightstand)
            assertFalse(overTheLock(app))
        }
    }

    @Test
    fun `put to sleep with the power button it stays the clock, and left it is over`() {
        up { c ->
            val app = c.get()
            val power = shadowOf(context.getSystemService(PowerManager::class.java))
            power.setIsInteractive(false)
            c.pause().stop()
            assertTrue("put to sleep", app.nightstand)
            assertTrue(overTheLock(app))
            power.setIsInteractive(true)
            c.restart().resume()
            idle()
            assertTrue("woken", app.nightstand)
            c.pause().stop()
            assertFalse("left", app.nightstand)
            assertFalse(overTheLock(app))
        }
    }

    @Test
    fun `built again it is still the clock, and after it ended it is not`() {
        up { c ->
            val came = prefs.getLong(Prefs.NIGHTSTAND_CAME, 0L)
            c.recreate()
            idle()
            assertTrue("built again", c.get().nightstand)
            assertTrue(overTheLock(c.get()))
            assertEquals("built again is not arriving", came, prefs.getLong(Prefs.NIGHTSTAND_CAME, 0L))
            plug(false)
            context.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED))
            idle()
            c.recreate()
            idle()
            assertFalse("built again after it ended", c.get().nightstand)
            assertFalse(overTheLock(c.get()))
        }
    }

    /** What a touch reaches, counted by a pane laid over everything. */
    private fun probe(app: MainActivity): IntArray {
        val seen = intArrayOf(0)
        val pane = View(app)
        pane.setOnTouchListener { _, _ ->
            seen[0]++
            true
        }
        app.findViewById<ViewGroup>(android.R.id.content)
            .addView(pane, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        idle()
        return seen
    }

    /** A touch with one finger, and a second put down beside it before both are lifted. */
    private fun tap(app: MainActivity) {
        val t = SystemClock.uptimeMillis()
        fun one(action: Int) {
            val e = MotionEvent.obtain(t, t, action, 400f, 300f, 0)
            app.dispatchTouchEvent(e)
            e.recycle()
        }
        fun two(action: Int) {
            val props = Array(2) { i -> MotionEvent.PointerProperties().apply { id = i; toolType = MotionEvent.TOOL_TYPE_FINGER } }
            val coords = Array(2) { i -> MotionEvent.PointerCoords().apply { x = 400f + 200f * i; y = 300f; pressure = 1f; size = 1f } }
            val e = MotionEvent.obtain(t, t, action, 2, props, coords, 0, 0, 1f, 1f, 0, 0, 0, 0)
            app.dispatchTouchEvent(e)
            e.recycle()
        }
        one(MotionEvent.ACTION_DOWN)
        one(MotionEvent.ACTION_MOVE)
        two(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
        two(MotionEvent.ACTION_MOVE)
        two(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT))
        one(MotionEvent.ACTION_UP)
    }

    private fun unlockAsked(): Boolean =
        ShadowKeyguardManager::class.java.getDeclaredField("callback").apply { isAccessible = true }.get(null) != null

    /**
     * Over a phone locked against other people, the clock is to be looked
     * at: a touch asks for the phone to be unlocked and goes no further —
     * no alarm switched off, no month turned — and unlocked, it is the
     * clock's again. A lock anybody can swipe away keeps nobody out.
     */
    @Test
    fun `over a locked phone, a touch asks for it to be unlocked and goes no further`() {
        up { c ->
            val app = c.get()
            val seen = probe(app)
            tap(app)
            assertEquals("touches through the lock", 0, seen[0])
            assertTrue("never asked to be unlocked", unlockAsked())
            locked(false, secure = true)
            tap(app)
            assertTrue("touches once unlocked: ${seen[0]}", seen[0] >= 3)
        }
    }

    @Test
    fun `a lock anybody can swipe away keeps nobody out`() {
        locked(true, secure = false)
        up { c ->
            val seen = probe(c.get())
            tap(c.get())
            assertTrue("touches: ${seen[0]}", seen[0] >= 3)
            assertFalse(unlockAsked())
        }
    }

    @Test
    fun `opened by hand over nothing, touches are the app's`() {
        up(Intent(context, MainActivity::class.java)) { c ->
            val seen = probe(c.get())
            tap(c.get())
            assertTrue("touches: ${seen[0]}", seen[0] >= 3)
        }
    }

    /** The way out of an alarm that keeps coming back is not offered over the lock. */
    @Test
    fun `the way out of a nagging alarm waits for the app opened by hand`() {
        prefs.edit().putLong(Prefs.NAG_AT, System.currentTimeMillis() + 10 * 60_000L).commit()
        up { c -> assertNull("offered over the lock", c.get().nagDialog) }
        up(Intent(context, MainActivity::class.java)) { c -> assertNotNull("not offered by hand", c.get().nagDialog) }
    }

    /**
     * From the watch's look to the screen, and only once: the look that
     * asks for the screen has spent the time on the charger before the
     * screen's own look comes round.
     */
    @Test
    fun `from the watch's look to the screen, and only once`() {
        prefs.edit()
            .putBoolean(Prefs.NIGHTSTAND, true)
            .putBoolean(Prefs.NIGHTSTAND_NIGHT, false)
            .putBoolean(Prefs.NIGHTSTAND_HOME, false)
            .commit()
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        val power = shadowOf(context.getSystemService(PowerManager::class.java))
        power.setIsInteractive(false)
        plug(false)
        assertEquals(Nightstand.Verdict.LOOSE, Nightstand.look(context))
        plug(true)
        assertEquals(Nightstand.Verdict.SHOW, Nightstand.look(context))
        val app = context as android.app.Application
        val asked = shadowOf(app).nextStartedActivity
        assertNotNull(asked)
        power.setIsInteractive(true)
        up(asked!!) { c ->
            assertTrue(c.get().nightstand)
            assertNull("brought up again by its own look", shadowOf(app).nextStartedActivity)
        }
    }

    /**
     * A screen restored from what it saved goes by what it was then, not
     * by the request it was first opened with — which Android hands back
     * with it, the night after, from the list of recent apps.
     */
    @Test
    fun `restored after it ended, the old request is not obeyed`() {
        val saved = android.os.Bundle()
        up { c ->
            plug(false)
            context.sendBroadcast(Intent(Intent.ACTION_POWER_DISCONNECTED))
            idle()
            c.saveInstanceState(saved)
        }
        plug(true)
        Robolectric.buildActivity(MainActivity::class.java, Nightstand.intent(context)).use { c ->
            c.setup(saved)
            idle()
            assertFalse(c.get().nightstand)
            assertFalse(overTheLock(c.get()))
        }
    }

    /** Asked for while the app is already open, on another card: the same bedside clock. */
    @Test
    fun `asked for with the app open`() {
        up(Intent(context, MainActivity::class.java)) { c ->
            assertFalse(c.get().nightstand)
            c.newIntent(Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_TIMER, true))
            idle()
            assertFalse("on the clock's stage", c.get().exhibitForTest())
            c.newIntent(Nightstand.intent(context))
            idle()
            assertTrue(c.get().nightstand)
            assertTrue(overTheLock(c.get()))
            assertEquals(ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE, c.get().requestedOrientation)
            assertTrue("back on the clock's stage", c.get().exhibitForTest())
        }
    }

    /** Gone, it hears nothing more: the charger's receiver goes with it. */
    @Test
    fun `gone, it stops listening for the charger`() {
        val app = context as android.app.Application
        fun listening() = shadowOf(app).registeredReceivers.count { it.intentFilter.hasAction(Intent.ACTION_POWER_DISCONNECTED) }
        Robolectric.buildActivity(MainActivity::class.java, Nightstand.intent(context)).use { c ->
            c.setup()
            idle()
            assertEquals("listening", 1, listening())
            // Put to sleep, still the bedside clock, and then gone — the
            // morning's alarm clearing the screens away, say.
            shadowOf(context.getSystemService(PowerManager::class.java)).setIsInteractive(false)
            c.pause().stop()
            assertTrue(c.get().nightstand)
            c.destroy()
            assertEquals("still listening, gone", 0, listening())
        }
    }

    /**
     * Coming to the front is a look for the watch: a permission given
     * since, or a setting changed while away, starts it watching.
     */
    @Test
    fun `coming to the front starts the watch`() {
        prefs.edit().putBoolean(Prefs.NIGHTSTAND, true).putBoolean(Prefs.NIGHTSTAND_NIGHT, false).commit()
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(false)
        assertEquals(Nightstand.Verdict.BARRED, Nightstand.look(context))
        val alarms = shadowOf(context.getSystemService(android.app.AlarmManager::class.java))
        fun rounds() = alarms.scheduledAlarms.count { it.operation != null && shadowOf(it.operation).savedIntent.action == Nightstand.ACTION_ROUND }
        assertEquals(0, rounds())
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true)
        up(Intent(context, MainActivity::class.java)) { assertEquals("a round booked", 1, rounds()) }
    }

    /** Nothing is asked of whoever is looking at the bedside clock: not a permission, not a one-time word. */
    @Test
    fun `nothing is asked over the bedside clock`() {
        prefs.edit()
            .putBoolean(Prefs.AGENDA, true)
            .putBoolean(Prefs.SOLAR_TIME, true)
            .putBoolean(Prefs.EXACT_DENIED, true)
            .commit()
        val app = context as android.app.Application
        fun asks(): List<String> {
            val seen = mutableListOf<String>()
            while (true) {
                val i = shadowOf(app).nextStartedActivity ?: break
                if (i.action == "android.content.pm.action.REQUEST_PERMISSIONS") {
                    seen += i.getStringArrayExtra("android.content.pm.extra.REQUEST_PERMISSIONS_NAMES").orEmpty().toList()
                }
            }
            return seen
        }
        org.robolectric.shadows.ShadowDialog.reset()
        up { c ->
            assertEquals("asked over the bedside clock", emptyList<String>(), asks())
            assertNull("a word over the bedside clock", org.robolectric.shadows.ShadowDialog.getLatestDialog())
        }
        up(Intent(context, MainActivity::class.java)) { c ->
            val asked = asks()
            println("MEASURE asked by hand: $asked")
            assertTrue("where it is, by hand", android.Manifest.permission.ACCESS_COARSE_LOCATION in asked)
            assertNotNull("the word about exact alarms, by hand", org.robolectric.shadows.ShadowDialog.getLatestDialog())
        }
        // And with where it is allowed, the diary is asked for by hand.
        shadowOf(app).grantPermissions(android.Manifest.permission.ACCESS_COARSE_LOCATION, android.Manifest.permission.ACCESS_FINE_LOCATION)
        up { c -> assertEquals("asked over the bedside clock, where it is allowed", emptyList<String>(), asks()) }
        up(Intent(context, MainActivity::class.java)) { c ->
            val asked = asks()
            println("MEASURE asked by hand, where it is allowed: $asked")
            assertTrue("the calendar, by hand", android.Manifest.permission.READ_CALENDAR in asked)
        }
    }
}

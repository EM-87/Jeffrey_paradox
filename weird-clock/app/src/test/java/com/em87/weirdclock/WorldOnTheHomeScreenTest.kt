package com.em87.weirdclock

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.drawable.BitmapDrawable
import android.widget.ImageView
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowBroadcastPendingResult
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * The world on a home screen, and who paints it.
 *
 * Seen on an emulated phone, ten times slower than a real one: putting the
 * globe's widget on the home screen had the app given up for dead before
 * the widget was ever painted. The painting was done on the thread that
 * opens the app — a second or two of it on a real phone whose code is
 * cold, every five minutes, and whenever the phone is picked up after
 * longer than that, which is when somebody is about to open the clock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorldOnTheHomeScreenTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    private val manager get() = AppWidgetManager.getInstance(context)

    private val gate = CountDownLatch(1)

    @Before
    fun clean() {
        prefs.edit().clear().commit()
    }

    @After
    fun open() {
        gate.countDown()
        painted()
        prefs.edit().clear().commit()
    }

    /** Waits for the painter to have done everything it has been handed so far. */
    private fun painted() {
        val done = CountDownLatch(1)
        ClockWidgetProvider.worldPainterForTest().post { done.countDown() }
        assertTrue("the painter has not come back", done.await(60, TimeUnit.SECONDS))
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    /** Has the painter wait at the gate, so that nothing it is handed is done meanwhile. */
    private fun shut() {
        val there = CountDownLatch(1)
        ClockWidgetProvider.worldPainterForTest().post {
            there.countDown()
            gate.await(60, TimeUnit.SECONDS)
        }
        assertTrue(there.await(60, TimeUnit.SECONDS))
    }

    /** What the widget is showing, or null for nothing yet. */
    private fun shown(id: Int): android.graphics.Bitmap? =
        (shadowOf(manager).getViewFor(id)?.findViewById<ImageView>(R.id.widget_digital_clock)
            ?.drawable as? BitmapDrawable)?.bitmap

    /** The world is handed to a painter of its own, and the thread that asked goes on. */
    @Test
    fun `a world is painted by a thread of its own`() {
        shut()
        val id = shadowOf(manager).createWidget(WorldWidgetProvider::class.java, R.layout.widget_clock)
        assertNull("painted by the thread that opens the app", shown(id))
        gate.countDown()
        painted()
        assertNotNull("never painted", shown(id))
    }

    /** The same when it is the app's own clock that is the world, and the widget follows the app. */
    @Test
    fun `and so is one that follows the app`() {
        prefs.edit().putString(Prefs.FACE, Face.HEMISPHERE.key).commit()
        shut()
        val id = shadowOf(manager).createWidget(ClockWidgetProvider::class.java, R.layout.widget_clock)
        ClockWidgetProvider.refreshAll(context)
        assertNull("painted by the thread that opens the app", shown(id))
        gate.countDown()
        painted()
        assertNotNull("never painted", shown(id))
    }

    /** The others are quick, and are drawn with pens the app's own clocks use. */
    @Test
    fun `the digits are on it at once`() {
        shut()
        val id = shadowOf(manager).createWidget(DigitalWidgetProvider::class.java, R.layout.widget_clock)
        assertNotNull("the digits waited for a world", shown(id))
    }

    /**
     * The system is told it is not over until the world is painted: an app
     * with nothing on the screen and nobody waiting for it is one that may
     * be stopped where it stands.
     */
    @Test
    fun `the phone waits for it`() {
        shut()
        val id = shadowOf(manager).createWidget(WorldWidgetProvider::class.java, R.layout.widget_clock)
        val waiting = ReflectionHelpers.callStaticMethod<android.content.BroadcastReceiver.PendingResult>(
            ShadowBroadcastPendingResult::class.java, "create",
            ClassParameter.from(Int::class.javaPrimitiveType, 0),
            ClassParameter.from(String::class.java, null),
            ClassParameter.from(android.os.Bundle::class.java, null),
            ClassParameter.from(Boolean::class.javaPrimitiveType, false)
        )
        val over = ReflectionHelpers.callInstanceMethod<java.util.concurrent.Future<*>>(
            Shadow.extract<ShadowBroadcastPendingResult>(waiting), "getFuture"
        )
        val provider = WorldWidgetProvider()
        ReflectionHelpers.callInstanceMethod<Any?>(
            provider, "setPendingResult",
            ClassParameter.from(android.content.BroadcastReceiver.PendingResult::class.java, waiting)
        )
        provider.onReceive(
            context,
            Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(id))
        )
        assertFalse("the phone was told it was over", over.isDone)
        gate.countDown()
        painted()
        assertTrue("and was never told it was", over.isDone)
        assertNotNull(shown(id))
    }
}

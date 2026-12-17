package com.em87.weirdclock

import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.widget.FrameLayout
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowSystemClock
import org.robolectric.shadows.ShadowVibrator
import java.time.Duration

/**
 * "Por gamificación haz que cuando las burbujas del reloj mundial choquen
 * se produzca una breve vibración." Two bubbles knocking together are
 * felt in the hand — see [Knock] — as hard as they met, once for a
 * knock however many frames the two are touching for, and not as a hum
 * when a pile of them meets at once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class KnockTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val vibrator: Vibrator
        get() = context.getSystemService(Vibrator::class.java)

    @After
    fun clean() {
        ShadowVibrator.reset()
        PreferenceManager.getDefaultSharedPreferences(context).edit().clear().commit()
    }

    /** On a phone that can play the tick a phone's own controls make: that, as loud as the knock. */
    @Test
    fun `a knock is the phone's own tick, as hard as the bubbles met`() {
        shadowOf(vibrator).setSupportedPrimitives(listOf(VibrationEffect.Composition.PRIMITIVE_TICK))
        Knock.buzz(context, 0.5f)
        println("MEASURE ticks recorded: ${shadowOf(vibrator).primitiveEffects?.size} as effects, ${shadowOf(vibrator).primitiveSegmentsInPrimitiveEffects?.size} as segments")
        val played = shadowOf(vibrator).primitiveSegmentsInPrimitiveEffects!!
        assertEquals("not one tick", 1, played.size)
        assertEquals(VibrationEffect.Composition.PRIMITIVE_TICK, played[0].id)
        assertEquals("not as hard as it met", 0.5f, played[0].scale, 1e-6f)
    }

    /** And on one that cannot, a buzz too short to be anything but a knock, as strong as it met where the motor can say. */
    @Test
    fun `without the tick, a buzz too short to be anything else`() {
        shadowOf(vibrator).setHasAmplitudeControl(true)
        Knock.buzz(context, 0.25f)
        assertEquals(Knock.MS, shadowOf(vibrator).milliseconds)
        assertTrue("longer than a knock", Knock.MS <= 20L)
        assertEquals("not a quarter as strong", 65, Knock.amplitude(0.25f))
        assertEquals(255, Knock.amplitude(1f))
        assertEquals("nothing at all is still something", 1, Knock.amplitude(0f))
    }

    /** Not on a phone told to keep still, nor on one with nothing to shake. */
    @Test
    fun `not on a phone told not to, nor on one that cannot`() {
        Settings.System.putInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 0)
        Knock.buzz(context, 1f)
        assertEquals("buzzed against the phone's own setting", 0L, shadowOf(vibrator).milliseconds)
        Settings.System.putInt(context.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1)
        shadowOf(vibrator).setHasVibrator(false)
        Knock.buzz(context, 1f)
        assertEquals("buzzed with nothing to buzz", 0L, shadowOf(vibrator).milliseconds)
    }

    /**
     * Through the bubbles themselves: two thrown at each other knock once,
     * as hard as they met; three meeting in the same instant knock once,
     * not three times; and a knock a moment later is felt again.
     */
    @Test
    fun `bubbles knocking together are felt once a knock`() {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        prefs.edit()
            .putString(Prefs.FACE, Face.ANALOG.key)
            .putBoolean(Prefs.WORLD_CLOCK, true)
            .putStringSet(Prefs.WORLD_TZS, setOf("Asia/Tokyo", "Europe/Paris", "America/Lima", "Africa/Cairo"))
            .commit()
        val felt = ArrayList<Float>()
        val bubbles = WorldBubbles(
            host = context,
            prefs = prefs,
            chimePlayer = ChimePlayer(),
            mainDial = { null },
            dialIsObstacle = { false },
            gravityX = { 0f },
            gravityY = { 0f },
            buzz = { felt += it }
        )
        val layer = FrameLayout(context)
        layer.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(3000, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(3000, android.view.View.MeasureSpec.EXACTLY)
        )
        layer.layout(0, 0, 3000, 3000)
        bubbles.layer = layer
        bubbles.rebuild()
        ShadowLooper.idleMainLooper()
        // Two head on, at 700 a second each and a hair apart; the other
        // two far off and still.
        bubbles.throwForTest(0, 500f, 1500f, 700f, 0f)
        bubbles.throwForTest(1, 640f, 1500f, -700f, 0f)
        bubbles.throwForTest(2, 2600f, 200f, 0f, 0f)
        bubbles.throwForTest(3, 2600f, 2600f, 0f, 0f)
        repeat(40) { bubbles.step() }
        assertEquals("not one knock for one meeting: $felt", 1, felt.size)
        println("MEASURE two bubbles met head on at 1400 a second: a knock of %.2f".format(felt[0]))
        assertEquals("not as hard as they met", 1f, felt[0], 0.12f)
        // Two pairs meeting in the same frame, softly: one knock, not two.
        felt.clear()
        ShadowSystemClock.advanceBy(Duration.ofMillis(500))
        bubbles.throwForTest(0, 1000f, 1000f, 300f, 0f)
        bubbles.throwForTest(1, 1130f, 1000f, -300f, 0f)
        bubbles.throwForTest(2, 1000f, 2000f, 300f, 0f)
        bubbles.throwForTest(3, 1130f, 2000f, -300f, 0f)
        repeat(40) { bubbles.step() }
        assertEquals("a pile-up hummed: $felt", 1, felt.size)
        assertTrue("a soft knock felt as a hard one: ${felt[0]}", felt[0] < 0.6f)
        // And a moment later, another.
        ShadowSystemClock.advanceBy(Duration.ofMillis(500))
        bubbles.throwForTest(0, 500f, 2500f, 600f, 0f)
        bubbles.throwForTest(1, 1100f, 2500f, -600f, 0f)
        bubbles.throwForTest(2, 2600f, 200f, 0f, 0f)
        bubbles.throwForTest(3, 2600f, 1000f, 0f, 0f)
        repeat(40) { bubbles.step() }
        assertEquals("the next knock not felt", 2, felt.size)
    }
}

package com.em87.weirdclock

import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * The sundial's sand is a swipe away, the way its calendar is.
 *
 * "Igual que calendario te lleva y se llega mediante swipe a la izquierda,
 * lo mismo deberíamos hacer con el reloj de arena a modo de alarma, swipe
 * a la derecha, actualmente pega un salto para entrar y salir." The
 * hourglass sat above the clock, a row away, where only its button could
 * reach it and the card jumped up and down to get there. It stands where
 * every other face keeps its alarms now — beside the clock, on the right —
 * which on a sundial is what it is for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class SandBesideTheShadowTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle() = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    @Test
    fun `the sand is a swipe to the right of the shadow`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.SUNDIAL.key)
            .commit()
        AlarmStore.forget()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            idle()
            val pager = app.findViewById<ViewPager2>(R.id.pager)
            assertEquals("pages: the calendar, the shadow and the sand", 3, pager.adapter?.itemCount)
            // A swipe is the pager going one page on.
            pager.currentItem = pager.currentItem + 1
            idle()
            assertEquals("a swipe right of the shadow", Card.HOURGLASS, app.showingCardForTest())
            assertTrue("the sand is not on the glass", app.cardShowingForTest(Card.HOURGLASS))
            assertTrue("and the way back is not a swipe", pager.isUserInputEnabled)
            val root = app.window.decorView
            val map = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(map))
            java.io.File("build/screenshots").apply { mkdirs() }.let {
                java.io.File(it, "sand-beside-the-shadow.png").outputStream().use { o -> map.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, o) }
            }
            println("SHOT sand-beside-the-shadow")
            pager.currentItem = pager.currentItem - 1
            idle()
            assertEquals("and a swipe back", Card.CLOCK, app.showingCardForTest())
            // Its button goes there by the same road: across, not up.
            val before = pager.currentItem
            app.goToForTest(Card.HOURGLASS)
            idle()
            assertEquals("the button went somewhere else", Card.HOURGLASS, app.showingCardForTest())
            assertEquals("the button jumped instead of turning a page", before + 1, pager.currentItem)
        }
    }
}

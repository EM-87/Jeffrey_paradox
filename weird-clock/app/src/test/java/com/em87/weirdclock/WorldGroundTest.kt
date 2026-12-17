package com.em87.weirdclock

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * "Orrery, alarmas y globo deberían tener mismo color de fondo, por
 * armonización, no me queda claro si todos gris claro o todos negro
 * profundo como el globo." The deep black of the globe's space, on all
 * three: the globe stands in it already, and the solar system beside it
 * and the alarms' list beside that stood on the app's own night blue-grey,
 * a shade lighter, with a seam where a swipe went from one to the next.
 * Measured on the glass, at the edge of each card where only its ground is.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WorldGroundTest {

    private val context: android.content.Context
        get() = ApplicationProvider.getApplicationContext()

    private val prefs get() = PreferenceManager.getDefaultSharedPreferences(context)

    @After
    fun clean() {
        prefs.edit().clear().commit()
        AlarmStore.forget()
    }

    private fun idle(ms: Long) = shadowOf(android.os.Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test
    fun `the sky, the world and the alarms stand on the same black`() {
        prefs.edit().clear()
            .putBoolean(Prefs.OVERLAY_ASKED, true)
            .putBoolean(Prefs.FACE_ASKED, true)
            .putString(Prefs.FACE, Face.HEMISPHERE.key)
            .commit()
        AlarmStore.forget()
        Robolectric.buildActivity(MainActivity::class.java).use { c ->
            c.setup()
            val app = c.get()
            idle(3000)
            val screen = app.findViewById<View>(android.R.id.content)
            val map = Bitmap.createBitmap(screen.width, screen.height, Bitmap.Config.ARGB_8888)
            val grounds = LinkedHashMap<Card, Int>()
            for (card in listOf(Card.CALENDAR, Card.CLOCK, Card.ALARM)) {
                app.goToForTest(card)
                idle(4000)
                map.eraseColor(0)
                screen.draw(Canvas(map))
                // Down the left edge, two pixels in: the ground, whatever
                // stands in the middle of the card.
                val ground = map.getPixel(2, screen.height * 2 / 3)
                grounds[card] = ground
                val dir = java.io.File("build/screenshots").apply { mkdirs() }
                java.io.File(dir, "world-ground-${card.name.lowercase()}.png").outputStream().use { map.compress(Bitmap.CompressFormat.PNG, 100, it) }
                println("MEASURE the world's $card stands on #%06X".format(ground and 0xFFFFFF))
            }
            for ((card, ground) in grounds) {
                assertEquals("the $card not on the globe's black", HemisphereView.SPACE, ground)
            }
        }
    }
}

package com.em87.weirdclock

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The sockets themselves. Every store has a seam where its tests put an
 * answer, and what is on the other side of the seam — the few lines that
 * open a connection and read it — was what no test had ever run.
 *
 * Against a server of its own, on this machine: one that answers, one that
 * has not got it, one that is broken, one that sends too much, and none at
 * all. Not one that stops half way: the phone's own client says so, which
 * is no answer here, and this machine's hands over the half.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class DownloadTest {

    private lateinit var server: ServerSocket
    private lateinit var serving: Thread
    private val asked = CopyOnWriteArrayList<String>()
    private val told = CopyOnWriteArrayList<String>()
    private val picture = ByteArray(40_000) { (it * 31).toByte() }
    private val words = "{\"sky\":\"21,5 °C — claro\"}"

    private fun url(path: String) = "http://127.0.0.1:${server.localPort}/$path"

    @Before
    fun aServer() {
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        serving = Thread {
            while (true) {
                val caller = try { server.accept() } catch (e: java.io.IOException) { return@Thread }
                caller.use {
                    val from = caller.getInputStream().buffered()
                    // The head, a line at a time to an empty one; and then as much of a body as it says there is.
                    val head = StringBuilder()
                    while (!head.endsWith("\r\n\r\n")) {
                        val byte = from.read()
                        if (byte < 0) return@use
                        head.append(byte.toChar())
                    }
                    val request = head.trim().lines()
                    asked += request.joinToString("\n")
                    val sent = request.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt() ?: 0
                    if (sent > 0) told += ByteArray(sent) { from.read().toByte() }.decodeToString()
                    val out = caller.getOutputStream()
                    fun answer(status: String, body: ByteArray, vararg headers: String) {
                        val head = listOf("HTTP/1.1 $status", "Content-Length: ${body.size}", "Connection: close") + headers
                        out.write((head.joinToString("\r\n") + "\r\n\r\n").toByteArray())
                        out.write(body)
                        out.flush()
                    }
                    try {
                        when (request.first().split(' ')[1]) {
                            "/picture" -> answer("200 OK", picture, "Warning: 99 Nearest value used: time=2026-11-24T01:00:00.000Z ISO8601 (satellite:global)")
                            "/plain" -> answer("200 OK", picture)
                            "/moved" -> answer("302 Found", ByteArray(0), "Location: ${url("plain")}")
                            "/words" -> answer("200 OK", words.toByteArray(), "Content-Type: application/json")
                            "/broken" -> answer("500 Internal Server Error", picture)
                            "/toobig" -> answer("200 OK", ByteArray(DailyImageStore.TOO_BIG + 1))
                            "/fits" -> answer("200 OK", ByteArray(DailyImageStore.TOO_BIG))
                            else -> answer("404 Not Found", "nothing here".toByteArray())
                        }
                    } catch (e: java.io.IOException) {
                        // Whoever asked has had enough and hung up.
                    }
                }
            }
        }.apply { isDaemon = true; start() }
    }

    @After
    fun noServer() = server.close()

    /** A store of the daily pictures as the app makes them, with its own socket. */
    private val daily = DailyImageStore("x-", ".png", "pref_x", { listOf(it) }, { "2026-01-01" }).fetch

    @Test
    fun `a day's picture comes whole or not at all`() {
        assertArrayEquals(picture, daily.get(url("picture")))
        assertArrayEquals("sent on to somewhere else", picture, daily.get(url("moved")))
        assertEquals("the largest there may be", DailyImageStore.TOO_BIG, daily.get(url("fits"))!!.size)
        for (path in listOf("nowhere", "broken", "toobig")) assertNull(path, daily.get(url(path)))
        // It says who is asking, in the words the privacy page gives, and nothing else about them.
        assertTrue("asked as: ${asked[0]}", asked.all { "User-Agent: ${WeatherSources.AGENT}" in it })
        assertTrue(asked.none { "Cookie" in it || "Authorization" in it })
    }

    @Test
    fun `an hour's picture comes with what the service says of it`() {
        val said = LiveCloudStore.fetch.get(url("picture"))!!
        assertArrayEquals(picture, said.bytes)
        assertEquals(DailyImageStore.msOf("2026-11-24")!! + LiveClouds.HOUR_MS, LiveClouds.frameTime(said.warning, null))
        assertNull("a word nobody said", LiveCloudStore.fetch.get(url("plain"))!!.warning)
        for (path in listOf("nowhere", "broken", "toobig")) assertNull(path, LiveCloudStore.fetch.get(url(path)))
        assertTrue(asked.all { "User-Agent: ${WeatherSources.AGENT}" in it })
    }

    @Test
    fun `an answer in words is read as it was written`() {
        for ((name, fetch) in listOf("the weather" to WeatherStore.fetch, "the magnetic index" to KpStore.fetch)) {
            assertEquals(name, words, fetch.get(url("words")))
            for (path in listOf("nowhere", "broken")) assertNull("$name, $path", fetch.get(url(path)))
        }
        assertTrue(asked.all { "User-Agent: ${WeatherSources.AGENT}" in it })
    }

    /** And the one that tells: what it is told goes whole, and whether it was heard comes back. */
    @Test
    fun `the house is told in the words it was meant to be`() {
        assertTrue(IftttStore.post.send(url("plain"), words))
        assertEquals(listOf(words), told.toList())
        assertTrue(asked[0], asked[0].startsWith("POST /plain ") && "Content-Type: application/json" in asked[0])
        for (path in listOf("nowhere", "broken")) assertFalse(path, IftttStore.post.send(url(path), words))
    }

    /** With nobody there at all, nothing, and nobody's thread brought down. */
    @Test
    fun `with nobody there there is nothing`() {
        val gone = url("picture")
        server.close()
        // Whoever is waiting at the door as it is closed can let one more in.
        serving.join()
        assertNull(daily.get(gone))
        assertNull(LiveCloudStore.fetch.get(gone))
        assertNull(WeatherStore.fetch.get(gone))
        assertNull(daily.get("not an address"))
        assertFalse(IftttStore.post.send(gone, words))
    }
}

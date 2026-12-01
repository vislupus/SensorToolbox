package com.vislupus.toolbox.domain

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Collections
import java.util.concurrent.Executors

/** Runs the speed-test engine against a throw-away HTTP server on the loopback interface. */
class NetTestTest {
    private lateinit var server: HttpServer
    private lateinit var base: String

    @Volatile
    private var downStatus = 200

    @Volatile
    private var downDelayMs = 0L

    @Volatile
    private var uploaded = 0L

    private class Recorder : NetTest.Listener {
        val phases: MutableList<Int> = Collections.synchronizedList(ArrayList())
        val finals: MutableMap<Int, Float> = Collections.synchronizedMap(HashMap())
        @Volatile var live = 0
        @Volatile var ping = Float.NaN
        @Volatile var jitter = Float.NaN
        @Volatile var finished = false
        @Volatile var error: String? = null
        @Volatile var onDownload: (() -> Unit)? = null

        override fun onPhase(phase: Int) {
            phases.add(phase)
            if (phase == NetTest.PHASE_DOWNLOAD) onDownload?.invoke()
        }

        override fun onLatency(pingMs: Float, jitterMs: Float) {
            ping = pingMs
            jitter = jitterMs
        }

        override fun onSpeed(phase: Int, mbps: Float, final: Boolean) {
            if (final) finals[phase] = mbps else live++
        }

        override fun onFinished(error: String?) {
            this.error = error
            finished = true
        }
    }

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.executor = Executors.newCachedThreadPool()
        server.createContext("/__down") { exchange -> serveDown(exchange) }
        server.createContext("/__up") { exchange ->
            val buffer = ByteArray(8192)
            exchange.requestBody.use { body ->
                while (true) {
                    val n = body.read(buffer)
                    if (n < 0) break
                    synchronized(this) { uploaded += n }
                }
            }
            exchange.sendResponseHeaders(200, -1)
            exchange.close()
        }
        server.start()
        base = "http://127.0.0.1:" + server.address.port
    }

    private fun serveDown(exchange: HttpExchange) {
        val bytes = exchange.requestURI.query.substringAfter("bytes=").toLong()
        if (downStatus != 200) {
            exchange.sendResponseHeaders(downStatus, -1)
            exchange.close()
            return
        }
        exchange.sendResponseHeaders(200, if (bytes == 0L) -1 else bytes)
        val chunk = ByteArray(16 * 1024)
        var left = bytes
        try {
            exchange.responseBody.use { out ->
                while (left > 0) {
                    val n = minOf(left, chunk.size.toLong()).toInt()
                    out.write(chunk, 0, n)
                    left -= n
                    if (downDelayMs > 0) Thread.sleep(downDelayMs)
                }
            }
        } catch (e: java.io.IOException) {
            // The client stopped reading: expected when the time limit cuts a stream.
        }
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    private fun limits(down: Long, up: Long, millis: Long) =
        NetTest.Limits(
            latencySamples = 4, downloadBytes = down, uploadBytes = up, phaseMillis = millis,
            downloadStreams = 3, uploadStreams = 2, timeoutMillis = 3000
        )

    @Test
    fun fullRunReportsLatencyAndBothSpeeds() {
        val recorder = Recorder()
        NetTest(base, recorder).run(limits(3_000_000, 1_000_000, 5000))
        assertTrue(recorder.finished)
        assertNull(recorder.error)
        assertEquals(listOf(NetTest.PHASE_LATENCY, NetTest.PHASE_DOWNLOAD, NetTest.PHASE_UPLOAD), recorder.phases.toList())
        assertTrue("ping " + recorder.ping, recorder.ping >= 0f && recorder.ping < 1000f)
        assertTrue(recorder.jitter >= 0f)
        assertTrue("download " + recorder.finals, recorder.finals.getValue(NetTest.PHASE_DOWNLOAD) > 1f)
        assertTrue("upload " + recorder.finals, recorder.finals.getValue(NetTest.PHASE_UPLOAD) > 1f)
        // Every upload stream is sent in full when there is time: 2 streams of 500 kB.
        assertEquals(1_000_000L, uploaded)
    }

    @Test
    fun timeLimitCutsASlowDownloadButStillReportsASpeed() {
        downDelayMs = 20 // about 0.8 MB/s per stream: far too slow for 50 MB in half a second
        val recorder = Recorder()
        val started = System.nanoTime()
        NetTest(base, recorder).run(limits(50_000_000, 100_000, 500))
        val seconds = (System.nanoTime() - started) / 1e9
        assertNull(recorder.error)
        assertTrue("took $seconds s", seconds < 6.0)
        val speed = recorder.finals.getValue(NetTest.PHASE_DOWNLOAD)
        assertTrue("download $speed", speed > 0.5f && speed < 200f)
        assertTrue(recorder.live > 0)
    }

    @Test
    fun serverErrorIsReported() {
        downStatus = 500
        val recorder = Recorder()
        NetTest(base, recorder).run(limits(1_000_000, 1_000_000, 2000))
        assertTrue(recorder.finished)
        assertNotNull(recorder.error)
        assertTrue(recorder.error, recorder.error!!.contains("500"))
        assertEquals(listOf(NetTest.PHASE_LATENCY), recorder.phases.toList())
    }

    @Test
    fun unreachableServerIsReported() {
        val port = server.address.port
        server.stop(0)
        val recorder = Recorder()
        NetTest("http://127.0.0.1:$port", recorder).run(limits(1_000_000, 1_000_000, 2000))
        assertTrue(recorder.finished)
        assertNotNull(recorder.error)
    }

    @Test
    fun cancelStopsTheTest() {
        downDelayMs = 20
        val recorder = Recorder()
        val test = NetTest(base, recorder)
        recorder.onDownload = { Thread { Thread.sleep(300); test.cancel() }.start() }
        val started = System.nanoTime()
        test.run(limits(50_000_000, 1_000_000, 10_000))
        assertTrue((System.nanoTime() - started) / 1e9 < 5.0)
        assertEquals(NetTest.CANCELLED, recorder.error)
        assertTrue(NetTest.PHASE_UPLOAD !in recorder.phases)
    }

    @Test
    fun helpers() {
        assertEquals(8f, NetTest.mbps(1_000_000, 1_000_000_000), 1e-4f)
        assertEquals(0f, NetTest.mbps(1_000_000, 0), 0f)
        assertEquals(20f, NetTest.median(listOf(30f, 10f, 20f)), 0f)
        assertEquals(25f, NetTest.median(listOf(40f, 10f, 20f, 30f)), 0f)
        assertTrue(NetTest.median(emptyList()).isNaN())
        assertEquals(10f, NetTest.jitter(listOf(10f, 20f, 10f, 20f)), 1e-5f)
        assertEquals(0f, NetTest.jitter(listOf(10f)), 0f)
    }
}

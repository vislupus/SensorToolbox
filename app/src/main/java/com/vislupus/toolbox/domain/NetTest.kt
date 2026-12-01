package com.vislupus.toolbox.domain

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.atomic.AtomicLong

/**
 * Small HTTP speed test: latency and jitter from repeated tiny requests, then download and
 * upload throughput over several parallel connections. It talks to a server that offers
 * "GET <base>/__down?bytes=N" and "POST <base>/__up" (the Cloudflare speed-test endpoints).
 *
 * [run] blocks and must be called on a worker thread; the listener is called on that thread
 * and on the stream threads. Every phase is limited both in time and in bytes.
 */
class NetTest(private val baseUrl: String, private val listener: Listener) {
    interface Listener {
        fun onPhase(phase: Int)

        /** Median round trip and mean difference between consecutive round trips, ms. */
        fun onLatency(pingMs: Float, jitterMs: Float)

        /** Throughput in megabits per second; [final] marks the phase result. */
        fun onSpeed(phase: Int, mbps: Float, final: Boolean)

        /** [error] is null on success, otherwise a short technical reason. */
        fun onFinished(error: String?)
    }

    class Limits(
        val latencySamples: Int,
        val downloadBytes: Long,
        val uploadBytes: Long,
        val phaseMillis: Long,
        val downloadStreams: Int,
        val uploadStreams: Int,
        val timeoutMillis: Int
    )

    @Volatile
    private var cancelled = false
    private val open = ArrayList<HttpURLConnection>()

    /** Stops the test as soon as possible; safe to call from any thread. */
    fun cancel() {
        cancelled = true
        closeAll()
    }

    fun run(limits: Limits) {
        try {
            listener.onPhase(PHASE_LATENCY)
            measureLatency(limits)
            if (!cancelled) {
                listener.onPhase(PHASE_DOWNLOAD)
                measureTransfer(PHASE_DOWNLOAD, limits.downloadStreams, limits.downloadBytes, limits)
            }
            if (!cancelled) {
                listener.onPhase(PHASE_UPLOAD)
                measureTransfer(PHASE_UPLOAD, limits.uploadStreams, limits.uploadBytes, limits)
            }
            listener.onFinished(if (cancelled) CANCELLED else null)
        } catch (e: IOException) {
            listener.onFinished(if (cancelled) CANCELLED else (e.message ?: e.javaClass.simpleName))
        } finally {
            closeAll()
        }
    }

    private fun connect(path: String, limits: Limits): HttpURLConnection {
        val connection = URI(baseUrl + path).toURL().openConnection() as HttpURLConnection
        connection.connectTimeout = limits.timeoutMillis
        connection.readTimeout = limits.timeoutMillis
        connection.useCaches = false
        connection.setRequestProperty("Accept-Encoding", "identity")
        synchronized(open) { open.add(connection) }
        return connection
    }

    private fun release(connection: HttpURLConnection, reuse: Boolean) {
        synchronized(open) { open.remove(connection) }
        if (!reuse) connection.disconnect()
    }

    private fun closeAll() {
        val copy = synchronized(open) { ArrayList(open).also { open.clear() } }
        for (connection in copy) connection.disconnect()
    }

    private fun measureLatency(limits: Limits) {
        val samples = ArrayList<Float>()
        // The first request also pays for DNS, TCP and TLS set-up, so it is not counted.
        for (i in 0..limits.latencySamples) {
            if (cancelled) return
            val start = System.nanoTime()
            val connection = connect("/__down?bytes=0", limits)
            try {
                val code = connection.responseCode
                if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
                val scratch = ByteArray(SCRATCH_BYTES)
                connection.inputStream.use { stream -> while (stream.read(scratch) >= 0) Unit }
            } finally {
                release(connection, reuse = true)
            }
            if (i > 0) samples.add((System.nanoTime() - start) / 1e6f)
        }
        if (samples.isEmpty()) return
        listener.onLatency(median(samples), jitter(samples))
    }

    private fun measureTransfer(phase: Int, streams: Int, totalBytes: Long, limits: Limits) {
        val counter = AtomicLong()
        val failure = arrayOfNulls<String>(1)
        val perStream = totalBytes / streams
        firstByteAt.set(0L)
        lastDoneAt.set(0L)
        val threads = List(streams) {
            Thread({
                try {
                    if (phase == PHASE_DOWNLOAD) download(perStream, counter, limits) else upload(perStream, counter, limits)
                } catch (e: IOException) {
                    if (!cancelled) synchronized(failure) { failure[0] = e.message ?: e.javaClass.simpleName }
                } finally {
                    lastDoneAt.set(System.nanoTime())
                }
            }, "net-test-$phase-$it")
        }
        deadline = System.nanoTime() + limits.phaseMillis * 1_000_000L
        for (thread in threads) thread.start()

        var lastBytes = 0L
        var lastAt = System.nanoTime()
        while (!cancelled && threads.any { it.isAlive } && System.nanoTime() < deadline) {
            try {
                Thread.sleep(SAMPLE_MS)
            } catch (e: InterruptedException) {
                cancelled = true
                break
            }
            val now = System.nanoTime()
            val bytes = counter.get()
            if (bytes > lastBytes) listener.onSpeed(phase, mbps(bytes - lastBytes, now - lastAt), false)
            lastBytes = bytes
            lastAt = now
        }
        // If every stream finished by itself, the transfer ended when the last one did;
        // otherwise time is up (or the user stopped) and the remaining streams are cut now.
        val finishedAlone = threads.none { it.isAlive }
        val cutAt = System.nanoTime()
        deadline = 0L
        closeAll()
        for (thread in threads) {
            try {
                thread.join(JOIN_MS)
            } catch (e: InterruptedException) {
                cancelled = true
            }
        }
        if (cancelled) return
        val bytes = counter.get()
        val startAt = firstByteAt.get()
        if (bytes == 0L || startAt == 0L) throw IOException(synchronized(failure) { failure[0] } ?: "no data")
        val endAt = if (finishedAlone && lastDoneAt.get() != 0L) lastDoneAt.get() else cutAt
        listener.onSpeed(phase, mbps(bytes, endAt - startAt), true)
    }

    @Volatile
    private var deadline = 0L
    private val firstByteAt = AtomicLong()
    private val lastDoneAt = AtomicLong()

    private fun expired(): Boolean = cancelled || deadline == 0L || System.nanoTime() >= deadline

    /** Counts transferred bytes and remembers when the very first ones moved. */
    private fun count(counter: AtomicLong, n: Int) {
        if (firstByteAt.get() == 0L) firstByteAt.compareAndSet(0L, System.nanoTime())
        counter.addAndGet(n.toLong())
    }

    private fun download(bytes: Long, counter: AtomicLong, limits: Limits) {
        val connection = connect("/__down?bytes=$bytes", limits)
        try {
            val code = connection.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IOException("HTTP $code")
            val buffer = ByteArray(BUFFER_BYTES)
            connection.inputStream.use { stream ->
                while (!expired()) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    count(counter, n)
                }
            }
        } finally {
            release(connection, reuse = false)
        }
    }

    private fun upload(bytes: Long, counter: AtomicLong, limits: Limits) {
        val connection = connect("/__up", limits)
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/octet-stream")
            connection.setFixedLengthStreamingMode(bytes)
            val buffer = ByteArray(UPLOAD_CHUNK_BYTES)
            var sent = 0L
            val stream = connection.outputStream
            firstByteAt.compareAndSet(0L, System.nanoTime())
            while (sent < bytes && !expired()) {
                val n = minOf(buffer.size.toLong(), bytes - sent).toInt()
                stream.write(buffer, 0, n)
                sent += n
                count(counter, n)
            }
            if (sent == bytes) {
                stream.close()
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("HTTP $code")
            }
        } finally {
            release(connection, reuse = false)
        }
    }

    companion object {
        const val PHASE_LATENCY = 0
        const val PHASE_DOWNLOAD = 1
        const val PHASE_UPLOAD = 2
        const val CANCELLED = "cancelled"

        private const val BUFFER_BYTES = 64 * 1024
        private const val UPLOAD_CHUNK_BYTES = 16 * 1024
        private const val SCRATCH_BYTES = 256
        private const val SAMPLE_MS = 200L
        private const val JOIN_MS = 1500L

        fun mbps(bytes: Long, nanos: Long): Float =
            if (nanos <= 0L) 0f else (bytes * 8.0 / (nanos / 1e9) / 1e6).toFloat()

        fun median(values: List<Float>): Float {
            if (values.isEmpty()) return Float.NaN
            val sorted = values.sorted()
            val mid = sorted.size / 2
            return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
        }

        /** Mean absolute difference between consecutive samples. */
        fun jitter(values: List<Float>): Float {
            if (values.size < 2) return 0f
            var sum = 0f
            for (i in 1 until values.size) sum += kotlin.math.abs(values[i] - values[i - 1])
            return sum / (values.size - 1)
        }
    }
}

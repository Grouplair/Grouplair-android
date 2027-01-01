package org.thoughtcrime.securesms.api.http

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.thoughtcrime.securesms.api.ApiExecutorContext
import java.io.IOException
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

/** A real local server that first says nothing at all and answers later. */
class OkHttpApiExecutorTest {
    private val silent = AtomicBoolean(true)
    private val server = ServerSocket(0).also { s ->
        thread(isDaemon = true) {
            while (true) {
                val c = try { s.accept() } catch (e: IOException) { return@thread }
                thread(isDaemon = true) {
                    runCatching {
                        val input = c.getInputStream().bufferedReader()
                        while (input.readLine().isNotEmpty()) Unit
                        if (silent.get()) Thread.sleep(60_000)
                        c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: text/plain\r\nContent-Length: 2\r\nConnection: close\r\n\r\nok".toByteArray())
                        c.close()
                    }
                }
            }
        }
    }
    private val request = HttpRequest(url = "http://127.0.0.1:${server.localPort}/".toHttpUrl(), method = "GET", headers = emptyMap(), body = null)

    @After fun stop() = server.close()

    @Test fun givingUpMakesRoomForTheNextRequestAtOnce() = runBlocking(Dispatchers.Default) {
        val slots = Semaphore(20)
        val executor = OkHttpApiExecutor(createRegularNodeOkHttpClient().build(), slots)
        val hanging = List(20) { async { withTimeoutOrNull(500) { executor.send(ApiExecutorContext(), request) } } }
        hanging.awaitAll().forEach { assertNull(it) }
        assertEquals(20, slots.availablePermits)
        silent.set(false)
        val answer = withTimeoutOrNull(5_000) { executor.send(ApiExecutorContext(), request) }
        assertEquals(200, answer?.statusCode)
    }

    @Test fun moreThanFiveRequestsToOneNodeRunAtOnce() = runBlocking(Dispatchers.Default) {
        silent.set(false)
        val executor = OkHttpApiExecutor(createRegularNodeOkHttpClient().build(), Semaphore(20))
        val answers = List(40) { async { executor.send(ApiExecutorContext(), request).statusCode } }.awaitAll()
        assertTrue(answers.all { it == 200 })
    }

    @Test fun aRefusedConnectionIsAnOrdinaryError() = runBlocking(Dispatchers.Default) {
        server.close()
        val executor = OkHttpApiExecutor(createRegularNodeOkHttpClient().build(), Semaphore(1))
        val e = runCatching { executor.send(ApiExecutorContext(), request) }.exceptionOrNull()
        assertTrue("$e", e is IOException && e !is CancellationException)
    }
}

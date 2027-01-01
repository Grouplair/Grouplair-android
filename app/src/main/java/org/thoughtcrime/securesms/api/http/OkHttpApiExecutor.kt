package org.thoughtcrime.securesms.api.http

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.session.libsignal.utilities.ByteArraySlice.Companion.toRequestBody
import org.session.libsignal.utilities.Log
import org.thoughtcrime.securesms.api.ApiExecutorContext
import java.io.IOException

class OkHttpApiExecutor(
    private val client: OkHttpClient,
    private val semaphore: Semaphore,
) : HttpApiExecutor {
    override suspend fun send(ctx: ApiExecutorContext, req: HttpRequest): HttpResponse {
        return semaphore.withPermit {
            // Encoding the body can take a moment, keep it off the caller's thread
            val call = withContext(Dispatchers.IO) { client.newCall(req.toOkHttpRequest()) }
            call.await()
        }
    }

    /**
     * Grouplair: a blocking execute() went on for up to two minutes after the caller had given up, and kept its place among the few
     * requests that may run at once. Twenty of those (a big invite, a node that hangs) and nothing in the app got through any more.
     */
    private suspend fun okhttp3.Call.await(): HttpResponse = suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { cancel() }
        enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: IOException) = waiting.resumeWith(Result.failure(e))
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) =
                waiting.resumeWith(runCatching { response.use { it.toHttpResponse() } })
        })
    }

    private fun HttpRequest.toOkHttpRequest(): okhttp3.Request {
        val httpBody = when (body) {
            is HttpBody.Text -> body.text.toRequestBody()
            is HttpBody.Bytes -> body.bytes.toRequestBody()
            is HttpBody.ByteSlice -> body.slice.toRequestBody()
            null -> null
        }

        val builder = okhttp3.Request.Builder()
            .url(url)
            .method(method, httpBody)

        for ((key, value) in this.headers) {
            builder.addHeader(key, value)
        }

        return builder.build()
    }

    private fun okhttp3.Response.toHttpResponse(): HttpResponse {
        val bytes = body.bytes()

        // Can we convert it to text?
        val text = if (body.contentType()?.type == "text" ||
            body.contentType()?.subtype == "json" ||
            body.contentType()?.subtype == "xml"
        ) {
            runCatching {
                bytes.decodeToString(throwOnInvalidSequence = true)
            }.getOrNull()
        } else {
            null
        }

        return HttpResponse(
            statusCode = this.code,
            headers = headers.toMap(),
            body = if (text != null) {
                HttpBody.Text(text)
            } else {
                HttpBody.Bytes(bytes)
            }
        )
    }
}
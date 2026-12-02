package com.lorryowner.app.network

import java.io.BufferedReader
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.SocketTimeoutException
import java.net.URL
import javax.net.ssl.SSLException

/**
 * Shared HTTP helper with bounded cold-start retry for idempotent GET requests
 * against cloud backends that may take a few seconds to wake from idle sleep.
 */
object HttpRetryHelper {

    const val DEFAULT_CONNECT_TIMEOUT_MS = 20000
    const val DEFAULT_READ_TIMEOUT_MS = 30000
    const val DEFAULT_RETRY_DELAY_MS = 2000L

    data class HttpGetResult(
        val statusCode: Int,
        val body: String?
    )

    /**
     * Executes an authenticated HTTP GET request, retrying once when a cloud proxy or container
     * cold start produces a transient gateway error (502/503/504) or transient socket/connect timeout.
     */
    fun executeGetWithColdStartRetry(
        endpointUrl: String,
        token: String,
        maxTransientRetries: Int = 1,
        retryDelayMs: Long = DEFAULT_RETRY_DELAY_MS,
        connectTimeoutMs: Int = DEFAULT_CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = DEFAULT_READ_TIMEOUT_MS
    ): HttpGetResult {
        var attempt = 0
        var lastIoException: IOException? = null

        while (attempt <= maxTransientRetries) {
            var connection: HttpURLConnection? = null
            try {
                val url = URL(endpointUrl)
                connection = (url.openConnection(Proxy.NO_PROXY) as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = connectTimeoutMs
                    readTimeout = readTimeoutMs
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("Authorization", "Bearer $token")
                }

                val code = connection.responseCode
                val body = if (code in 200..299) {
                    connection.inputStream.bufferedReader().use(BufferedReader::readText)
                } else {
                    runCatching {
                        connection.errorStream?.bufferedReader()?.use(BufferedReader::readText)
                    }.getOrNull()
                }

                if (isTransientGatewayStatus(code) && attempt < maxTransientRetries) {
                    attempt++
                    sleepQuietly(retryDelayMs)
                    continue
                }

                return HttpGetResult(statusCode = code, body = body)
            } catch (e: IOException) {
                lastIoException = e
                if (isTransientIoException(e) && attempt < maxTransientRetries) {
                    attempt++
                    sleepQuietly(retryDelayMs)
                    continue
                }
                throw e
            } finally {
                connection?.disconnect()
            }
        }

        throw lastIoException ?: IOException("HTTP GET failed after retries")
    }

    fun isTransientGatewayStatus(statusCode: Int): Boolean {
        return statusCode == 502 || statusCode == 503 || statusCode == 504
    }

    fun formatHttpErrorMessage(statusCode: Int, body: String?): String {
        if (isTransientGatewayStatus(statusCode)) {
            return "Server is waking up (HTTP $statusCode). Please wait a few seconds and tap Retry."
        }
        if (statusCode == HttpURLConnection.HTTP_UNAUTHORIZED) {
            return "Session expired (HTTP 401). Please log in again."
        }
        val trimmed = body?.trim().orEmpty()
        return if (trimmed.isNotEmpty() && !trimmed.startsWith("<")) {
            "HTTP $statusCode: $trimmed"
        } else {
            "HTTP $statusCode"
        }
    }

    fun formatNetworkExceptionMessage(e: Exception): String {
        return when (e) {
            is SocketTimeoutException, is ConnectException ->
                "Server connection timed out while waking up. Please wait a few seconds and tap Retry."
            else -> e.message ?: "Network request failed"
        }
    }

    private fun isTransientIoException(e: IOException): Boolean {
        return e is SocketTimeoutException || e is ConnectException || e is SSLException
    }

    private fun sleepQuietly(delayMs: Long) {
        if (delayMs <= 0L) return
        try {
            Thread.sleep(delayMs)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }
}

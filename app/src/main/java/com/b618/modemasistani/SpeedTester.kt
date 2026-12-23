package com.b618.modemasistani

import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit
import kotlin.math.abs

object SpeedTester {

    private val http = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    fun runQuickTest(): SpeedTestResult {
        // 1. Ping & Jitter (HTTP HEAD to Cloudflare/Google 204 endpoint)
        val pingUrl = "https://www.google.com/generate_204"
        val rtts = mutableListOf<Long>()
        repeat(4) {
            try {
                val t0 = System.nanoTime()
                val req = Request.Builder().url(pingUrl).head().build()
                http.newCall(req).execute().use { it.close() }
                val ms = (System.nanoTime() - t0) / 1_000_000L
                if (ms in 1..4000) rtts.add(ms)
            } catch (_: Exception) { }
        }
        val avgPing = if (rtts.isNotEmpty()) rtts.average().toLong() else -1L
        val jitter = if (rtts.size >= 2) {
            rtts.zipWithNext { a, b -> abs(a - b) }.average().toLong()
        } else 0L

        // 2. Timed Download Speed Test (Cloudflare 10MB endpoint, capped at 5 seconds)
        val dlUrl = "https://speed.cloudflare.com/__down?bytes=10000000"
        var totalBytes = 0L
        val startNs = System.nanoTime()
        var note = "Tamamlandı"

        try {
            val req = Request.Builder().url(dlUrl).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    note = "İndirme sunucusu yanıt vermedi (${resp.code})"
                } else {
                    val stream = resp.body?.byteStream()
                    val buf = ByteArray(16 * 1024)
                    if (stream != null) {
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            totalBytes += read
                            val elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000.0
                            if (elapsedSec >= 5.0) break
                        }
                    }
                }
            }
        } catch (e: Exception) {
            note = "Hız testi yarıda kesildi: ${e.message}"
        }

        val elapsedSec = ((System.nanoTime() - startNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val dlMbps = (totalBytes * 8.0) / (elapsedSec * 1_000_000.0)

        return SpeedTestResult(
            pingMs = avgPing,
            jitterMs = jitter,
            downloadMbps = dlMbps,
            note = note
        )
    }
}

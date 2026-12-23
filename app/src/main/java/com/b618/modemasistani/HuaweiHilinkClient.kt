package com.b618.modemasistani

import android.util.Base64
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class HuaweiHilinkClient(private val rawHost: String) {

    private val baseUrl: String = if (rawHost.startsWith("http")) {
        rawHost.trimEnd('/')
    } else {
        "http://${rawHost.trim().trimEnd('/')}"
    }

    private val cookieStore = HashMap<String, MutableList<Cookie>>()
    private val cookieJar = object : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            if (cookies.isNotEmpty()) {
                val list = cookieStore.getOrPut(url.host) { mutableListOf() }
                for (c in cookies) {
                    list.removeAll { it.name == c.name }
                    list.add(c)
                }
            }
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return cookieStore[url.host].orEmpty()
        }
    }

    private val client = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .writeTimeout(8, TimeUnit.SECONDS)
        .build()

    private var sessionHeader: String = ""
    private var requestToken: String = ""
    private val xmlMediaType = "application/xml; charset=utf-8".toMediaType()

    private fun extractTag(xml: String, tag: String): String? {
        val matcher = Pattern.compile("<$tag>(.*?)</$tag>", Pattern.DOTALL or Pattern.CASE_INSENSITIVE)
            .matcher(xml)
        return if (matcher.find()) matcher.group(1)?.trim() else null
    }

    private fun sha256Hex(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun base64(input: String): String {
        return Base64.encodeToString(input.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
    }

    private fun parseNumber(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Pattern.compile("-?\\d+").matcher(raw)
        return if (match.find()) match.group()?.toIntOrNull() else null
    }

    private fun refreshSesTokInfo(keepExistingSession: Boolean = false) {
        val reqBuilder = Request.Builder().url("$baseUrl/api/webserver/SesTokInfo").get()
        if (keepExistingSession && sessionHeader.isNotEmpty() && cookieStore.isEmpty()) {
            reqBuilder.header("Cookie", sessionHeader)
        }
        client.newCall(reqBuilder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            val ses = extractTag(body, "SesInfo")
            val tok = extractTag(body, "TokInfo")
            if (!ses.isNullOrEmpty() && (!keepExistingSession || sessionHeader.isEmpty())) {
                sessionHeader = ses
            }
            if (!tok.isNullOrEmpty()) requestToken = tok
            val setCookie = resp.header("Set-Cookie")
            if (!setCookie.isNullOrEmpty() && (!keepExistingSession || sessionHeader.isEmpty())) {
                sessionHeader = setCookie.substringBefore(";")
            }
        }
    }

    private fun applyHeaders(builder: Request.Builder) {
        if (cookieStore.isEmpty() && sessionHeader.isNotEmpty()) {
            builder.header("Cookie", sessionHeader)
        }
        if (requestToken.isNotEmpty()) {
            builder.header("__RequestVerificationToken", requestToken)
        }
    }

    private fun captureTokenAndCookie(resp: okhttp3.Response) {
        val nextTok = resp.header("__RequestVerificationToken")
        if (!nextTok.isNullOrEmpty()) {
            requestToken = nextTok.split("#").first().trim()
        }
        val setCookie = resp.header("Set-Cookie")
        if (!setCookie.isNullOrEmpty()) {
            sessionHeader = setCookie.substringBefore(";")
        }
    }

    private fun getXml(path: String): String {
        val reqBuilder = Request.Builder().url("$baseUrl$path").get()
        applyHeaders(reqBuilder)
        client.newCall(reqBuilder.build()).execute().use { resp ->
            captureTokenAndCookie(resp)
            return resp.body?.string().orEmpty()
        }
    }

    private fun safeGetXml(path: String): String {
        return try { getXml(path) } catch (_: Exception) { "" }
    }

    private fun postXml(path: String, xmlBody: String): String {
        val reqBuilder = Request.Builder()
            .url("$baseUrl$path")
            .post(xmlBody.toRequestBody(xmlMediaType))
        applyHeaders(reqBuilder)
        client.newCall(reqBuilder.build()).execute().use { resp ->
            captureTokenAndCookie(resp)
            return resp.body?.string().orEmpty()
        }
    }

    fun login(username: String, password: String): Result<Unit> {
        return try {
            cookieStore.clear()
            sessionHeader = ""
            requestToken = ""
            refreshSesTokInfo(keepExistingSession = false)

            if (requestToken.isEmpty()) {
                return Result.failure(Exception("Modemden oturum anahtarı alınamadı ($baseUrl)."))
            }

            val stateXml = getXml("/api/user/state-login")
            val state = extractTag(stateXml, "State")
            if (state == "0") return Result.success(Unit)

            val passwordType = extractTag(stateXml, "password_type") ?: "4"
            val encodedPass = if (passwordType == "4") {
                base64(sha256Hex(username + base64(sha256Hex(password)) + requestToken))
            } else {
                base64(password)
            }

            val body = """<?xml version="1.0" encoding="UTF-8"?>
<request>
  <Username>$username</Username>
  <Password>$encodedPass</Password>
  <password_type>$passwordType</password_type>
</request>"""

            val resp = postXml("/api/user/login", body)
            if (resp.contains("<response>OK</response>")) {
                refreshSesTokInfo(keepExistingSession = true)
                Result.success(Unit)
            } else {
                val errCode = extractTag(resp, "code") ?: "bilinmiyor"
                val msg = when (errCode) {
                    "108001", "108002", "108006" -> "Kullanıcı adı veya şifre hatalı."
                    "108007" -> "Çok fazla hatalı deneme yapıldı. 1 dk bekle."
                    else -> "Giriş başarısız (Hata kodu: $errCode)."
                }
                Result.failure(Exception(msg))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Modeme ulaşılamadı: ${e.message}"))
        }
    }

    fun fetchSignalData(): Result<SignalData> {
        return try {
            val signalXml = getXml("/api/device/signal")
            val errCode = extractTag(signalXml, "code")
            if (signalXml.contains("<error>") && !errCode.isNullOrEmpty()) {
                return Result.failure(Exception("Modem sinyal izni vermedi (Kod: $errCode). Tekrar 'Bağlan ve Ölç'e bas."))
            }

            val statusXml = safeGetXml("/api/monitoring/status")
            val netModeXml = safeGetXml("/api/net/net-mode")
            val deviceXml = safeGetXml("/api/device/information")
            val trafficXml = safeGetXml("/api/monitoring/traffic-statistics")
            val plmnXml = safeGetXml("/api/net/current-plmn")

            val netTypeCode = extractTag(statusXml, "CurrentNetworkType")
            val netType = when (netTypeCode) {
                "19" -> "4G / 4.5G (LTE)"
                "101" -> "4.5G+ (LTE-A)"
                "41" -> "3G (WCDMA)"
                else -> netTypeCode ?: "--"
            }

            val data = SignalData(
                rsrp = parseNumber(extractTag(signalXml, "rsrp")),
                rsrq = parseNumber(extractTag(signalXml, "rsrq")),
                sinr = parseNumber(extractTag(signalXml, "sinr")),
                rssi = parseNumber(extractTag(signalXml, "rssi")),
                pci = extractTag(signalXml, "pci") ?: "--",
                band = extractTag(signalXml, "band") ?: "--",
                cellId = extractTag(signalXml, "cell_id") ?: "--",
                dlBandwidth = extractTag(signalXml, "dlbandwidth") ?: "--",
                ulBandwidth = extractTag(signalXml, "ulbandwidth") ?: "--",
                networkType = netType,
                networkModeCode = extractTag(netModeXml, "NetworkMode") ?: "03",
                allowedLteBandHex = extractTag(netModeXml, "LTEBand") ?: "--",
                deviceName = extractTag(deviceXml, "DeviceName") ?: "Huawei B618s-22d",
                softwareVersion = extractTag(deviceXml, "SoftwareVersion") ?: "--",
                operatorName = extractTag(plmnXml, "FullName") ?: extractTag(plmnXml, "ShortName") ?: "--",
                wanIp = extractTag(statusXml, "WanIPAddress") ?: "--",
                signalBars = extractTag(statusXml, "SignalIcon")?.toIntOrNull(),
                downloadRateBps = extractTag(trafficXml, "CurrentDownloadRate")?.toLongOrNull() ?: 0L,
                uploadRateBps = extractTag(trafficXml, "CurrentUploadRate")?.toLongOrNull() ?: 0L,
                totalDownloadBytes = extractTag(trafficXml, "TotalDownload")?.toLongOrNull() ?: 0L,
                totalUploadBytes = extractTag(trafficXml, "TotalUpload")?.toLongOrNull() ?: 0L,
                uptimeSeconds = extractTag(trafficXml, "CurrentConnectTime")?.toLongOrNull() ?: 0L,
                connectedUsers = extractTag(statusXml, "CurrentWifiUser")?.toIntOrNull()
            )
            Result.success(data)
        } catch (e: Exception) {
            Result.failure(Exception("Sinyal verisi okunamadı: ${e.message}"))
        }
    }

    fun setLteBands(bands: List<Int>?, networkMode: String = "03"): Result<String> {
        return try {
            refreshSesTokInfo(keepExistingSession = true)
            val lteHex = if (bands == null || bands.isEmpty()) {
                "7FFFFFFFFFFFFFFF"
            } else {
                var mask = 0L
                for (b in bands) {
                    mask = mask or (1L shl (b - 1))
                }
                mask.toString(16)
            }

            val body = """<?xml version="1.0" encoding="UTF-8"?>
<request>
  <NetworkMode>$networkMode</NetworkMode>
  <NetworkBand>3FFFFFFF</NetworkBand>
  <LTEBand>$lteHex</LTEBand>
</request>"""

            val resp = postXml("/api/net/net-mode", body)
            if (resp.contains("<response>OK</response>")) {
                Result.success(lteHex)
            } else {
                val code = extractTag(resp, "code") ?: "bilinmiyor"
                Result.failure(Exception("Bant değiştirilemedi (Kod: $code)"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Bant isteği hatası: ${e.message}"))
        }
    }

    fun reconnectMobileData(): Result<Unit> {
        return try {
            refreshSesTokInfo(keepExistingSession = true)
            val offXml = """<?xml version="1.0" encoding="UTF-8"?><request><dataswitch>0</dataswitch></request>"""
            postXml("/api/dialup/mobile-dataswitch", offXml)
            Thread.sleep(2500)
            refreshSesTokInfo(keepExistingSession = true)
            val onXml = """<?xml version="1.0" encoding="UTF-8"?><request><dataswitch>1</dataswitch></request>"""
            val resp = postXml("/api/dialup/mobile-dataswitch", onXml)
            if (resp.contains("<response>OK</response>")) Result.success(Unit)
            else Result.failure(Exception("Bağlantı yenileme başarısız."))
        } catch (e: Exception) {
            Result.failure(Exception("Yenileme hatası: ${e.message}"))
        }
    }

    fun rebootModem(): Result<Unit> {
        return try {
            refreshSesTokInfo(keepExistingSession = true)
            val body = """<?xml version="1.0" encoding="UTF-8"?><request><Control>1</Control></request>"""
            val resp = postXml("/api/device/control", body)
            if (resp.contains("<response>OK</response>")) Result.success(Unit)
            else {
                val code = extractTag(resp, "code") ?: "bilinmiyor"
                Result.failure(Exception("Yeniden başlatma başarısız (Kod: $code)"))
            }
        } catch (e: Exception) {
            Result.failure(Exception("Reboot hatası: ${e.message}"))
        }
    }
}

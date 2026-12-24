package com.mutiarawrt.huaweimanager.data

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

class HilinkClient(rawHost: String) {
    val host: String = if (rawHost.startsWith("http://") || rawHost.startsWith("https://")) {
        rawHost.trimEnd('/')
    } else {
        "http://${rawHost.trim().trimEnd('/')}"
    }

    private var session: String = ""
    private var token: String = ""

    private val cookieJar = object : CookieJar {
        private val store = HashMap<String, List<Cookie>>()
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            store[url.host] = cookies
        }
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            return store[url.host].orEmpty()
        }
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .writeTimeout(4, TimeUnit.SECONDS)
        .cookieJar(cookieJar)
        .build()

    companion object {
        fun xget(xml: String, tag: String): String? {
            val startTag = "<$tag>"
            val endTag = "</$tag>"
            val start = xml.indexOf(startTag)
            if (start == -1) return null
            val contentStart = start + startTag.length
            val end = xml.indexOf(endTag, contentStart)
            if (end == -1) return null
            val content = xml.substring(contentStart, end).trim()
            return content.ifEmpty { null }
        }

        private fun sha256Hex(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }
        }

        private fun encodePasswordType4(user: String, pass: String, token: String): String {
            val rawShaHex = sha256Hex(pass)
            val base64RawSha = Base64.encodeToString(rawShaHex.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val concat = "$user$base64RawSha$token"
            val finalShaHex = sha256Hex(concat)
            return Base64.encodeToString(finalShaHex.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        }

        fun fmtBits(bytesPerSec: Double): String {
            val units = arrayOf("b/s", "Kb/s", "Mb/s", "Gb/s", "Tb/s")
            var x = bytesPerSec * 8.0
            var i = 0
            while (x >= 1000.0 && i < 4) {
                x /= 1000.0
                i++
            }
            return String.format(Locale.US, "%.2f %s", x, units[i])
        }

        fun fmtBytes(bytes: Double): String {
            val units = arrayOf("B", "kB", "MB", "GB", "TB")
            var x = bytes
            var i = 0
            while (x >= 1024.0 && i < 4) {
                x /= 1024.0
                i++
            }
            return String.format(Locale.US, "%.2f %s", x, units[i])
        }

        fun fmtTime(sec: Long): String {
            val s = sec % 60
            var m = sec / 60
            var h = m / 60
            m %= 60
            val d = h / 24
            h %= 24
            return if (d > 0) {
                String.format(Locale.US, "%dd %02d:%02d:%02d", d, h, m, s)
            } else {
                String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
            }
        }
    }

    private fun simpleGet(ep: String): String {
        val req = Request.Builder()
            .url("$host/$ep")
            .get()
            .build()
        client.newCall(req).execute().use { resp ->
            return resp.body?.string().orEmpty()
        }
    }

    private fun fetchEp(ep: String): String {
        return try {
            val req = Request.Builder()
                .url("$host/$ep")
                .addHeader("Cookie", session)
                .addHeader("__RequestVerificationToken", token)
                .addHeader("X-Requested-With", "XMLHttpRequest")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                resp.body?.string().orEmpty()
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun postEp(ep: String, body: String, contentType: String = "application/x-www-form-urlencoded; charset=UTF-8"): String {
        val req = Request.Builder()
            .url("$host/$ep")
            .addHeader("Cookie", session)
            .addHeader("__RequestVerificationToken", token)
            .addHeader("X-Requested-With", "XMLHttpRequest")
            .post(body.toRequestBody(contentType.toMediaType()))
            .build()
        client.newCall(req).execute().use { resp ->
            return resp.body?.string().orEmpty()
        }
    }

    suspend fun ensureLoggedIn(user: String, pass: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val res = simpleGet("api/webserver/SesTokInfo")
            session = xget(res, "SesInfo") ?: return@withContext Result.failure(Exception("session_null"))
            token = xget(res, "TokInfo") ?: return@withContext Result.failure(Exception("token_null"))

            val encPassword = encodePasswordType4(user, pass, token)
            val body = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><request><Username>$user</Username><Password>$encPassword</Password><password_type>4</password_type></request>"

            val loginRes = postEp("api/user/login", body, "application/xml")
            if (!loginRes.contains("<response>OK</response>")) {
                return@withContext Result.failure(Exception("login_failed"))
            }

            val res2 = simpleGet("api/webserver/SesTokInfo")
            session = xget(res2, "SesInfo") ?: session
            token = xget(res2, "TokInfo") ?: token
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchDashboard(user: String, pass: String): Result<ModemDashboard> = withContext(Dispatchers.IO) {
        try {
            if (session.isEmpty() || token.isEmpty()) {
                ensureLoggedIn(user, pass).getOrElse { return@withContext Result.failure(it) }
            }

            var status = fetchEp("api/monitoring/status")
            if (status.contains("125002") || status.contains("125003") || status.isEmpty()) {
                ensureLoggedIn(user, pass).getOrElse { return@withContext Result.failure(it) }
                status = fetchEp("api/monitoring/status")
            }

            val signal = fetchEp("api/device/signal")
            val traffic = fetchEp("api/monitoring/traffic-statistics")
            val devinfo = fetchEp("api/device/information")
            val curplmn = fetchEp("api/net/current-plmn")
            val sigpara = fetchEp("api/net/signal-para")
            val addprm = fetchEp("config/deviceinformation/add_param.xml")

            val crx = xget(traffic, "CurrentDownload")?.toDoubleOrNull() ?: 0.0
            val ctx = xget(traffic, "CurrentUpload")?.toDoubleOrNull() ?: 0.0
            val trx = xget(traffic, "TotalDownload")?.toDoubleOrNull() ?: 0.0
            val ttx = xget(traffic, "TotalUpload")?.toDoubleOrNull() ?: 0.0
            val cconn = xget(traffic, "CurrentConnectTime")?.toLongOrNull() ?: 0L
            val tconn = xget(traffic, "TotalConnectTime")?.toLongOrNull() ?: cconn
            val rxRate = xget(traffic, "CurrentDownloadRate")?.toDoubleOrNull() ?: 0.0
            val txRate = xget(traffic, "CurrentUploadRate")?.toDoubleOrNull() ?: 0.0

            var deviceMode = xget(signal, "mode") ?: xget(status, "CurrentNetworkType").orEmpty()
            if (deviceMode.isNotEmpty() && !deviceMode.all { it.isDigit() }) {
                val lmode = deviceMode.lowercase(Locale.US)
                deviceMode = when {
                    lmode.contains("lte") || lmode.contains("4g") -> "7"
                    lmode.contains("wcdma") || lmode.contains("umts") || lmode.contains("hspa") || lmode.contains("3g") -> "2"
                    lmode.contains("gsm") || lmode.contains("edge") || lmode.contains("2g") -> "0"
                    else -> ""
                }
            }

            val apLacHex = xget(addprm, "lac")?.uppercase(Locale.US)
            val lacDec = apLacHex?.toLongOrNull(16)

            val sgCell = xget(signal, "cell_id")?.toLongOrNull()
            var cellDec = sgCell
            var cellHex = sgCell?.toString(16)?.uppercase(Locale.US)

            if (cellHex == null) {
                val apCellHex = xget(addprm, "cell_id")?.trim()?.uppercase(Locale.US)
                if (apCellHex != null && apCellHex.all { it.isDigit() || it in 'A'..'F' }) {
                    cellDec = apCellHex.toLongOrNull(16)
                    cellHex = apCellHex
                }
            }

            if (deviceMode.isEmpty()) {
                deviceMode = when {
                    xget(addprm, "earfcn1") != null || xget(addprm, "earfcn2") != null -> "7"
                    xget(sigpara, "Rscp") != null || xget(sigpara, "Ecio") != null -> "2"
                    cellDec != null && cellDec < 65536L -> "0"
                    else -> ""
                }
            }

            var enbRnc: Long? = null
            var ci: Long? = null
            if (cellDec != null) {
                when (deviceMode) {
                    "7" -> {
                        enbRnc = cellDec shr 8
                        ci = cellDec % 256
                    }
                    "2" -> {
                        enbRnc = cellDec shr 16
                        ci = cellDec % 65536
                    }
                }
            }

            val apBand = xget(addprm, "band")
            val bandTxt = apBand?.let { b ->
                val mhz = when (b) {
                    "1" -> "2100"; "3" -> "1800"; "5" -> "850"; "7" -> "2600"
                    "8" -> "900"; "20" -> "800"; "28" -> "700"; "38" -> "2600"
                    "40" -> "2300"; "41" -> "2500"; else -> ""
                }
                if (mhz.isEmpty()) "B$b" else "B$b (${mhz}MHz)"
            }

            val bwDl = xget(addprm, "bandwidth1")?.toIntOrNull()?.div(1000)
            val bwUl = xget(addprm, "bandwidth2")?.toIntOrNull()?.div(1000)

            val dashboard = ModemDashboard(
                host = host,
                network = NetworkInfo(
                    operator = xget(curplmn, "FullName")?.split(Regex("\\s+"))?.firstOrNull(),
                    status = xget(status, "SimStatus"),
                    signal = xget(status, "SignalIcon"),
                    plmn = xget(curplmn, "Numeric"),
                    netMode = deviceMode.ifEmpty { null },
                    pci = xget(signal, "pci"),
                    rssi = xget(signal, "rssi"),
                    rsrp = xget(signal, "rsrp"),
                    sinr = xget(signal, "sinr"),
                    rsrq = xget(signal, "rsrq"),
                    rscp = xget(sigpara, "Rscp"),
                    ecio = xget(sigpara, "Ecio"),
                    lacDec = lacDec,
                    lacHex = apLacHex,
                    cellIdDec = cellDec,
                    cellIdHex = cellHex,
                    enbRnc = enbRnc,
                    cellIndex = ci,
                    band = bandTxt,
                    earfcnDl = xget(addprm, "earfcn1"),
                    earfcnUl = xget(addprm, "earfcn2"),
                    bwDl = bwDl,
                    bwUl = bwUl,
                    freqDl = xget(addprm, "freq1"),
                    freqUl = xget(addprm, "freq2")
                ),
                connection = ConnectionInfo(
                    crx = fmtBytes(crx),
                    ctx = fmtBytes(ctx),
                    trx = fmtBytes(trx),
                    ttx = fmtBytes(ttx),
                    cconn = fmtTime(cconn),
                    tconn = fmtTime(tconn)
                ),
                traffic = TrafficInfo(
                    rx = fmtBits(rxRate),
                    tx = fmtBits(txRate)
                ),
                device = DeviceInfo(
                    model = xget(devinfo, "DeviceName"),
                    serial = xget(devinfo, "SerialNumber"),
                    imei = xget(devinfo, "Imei"),
                    imsi = xget(devinfo, "Imsi"),
                    iccid = xget(devinfo, "Iccid"),
                    msisdn = xget(devinfo, "Msisdn"),
                    hardware = xget(devinfo, "HardwareVersion"),
                    software = xget(devinfo, "SoftwareVersion"),
                    webui = xget(devinfo, "WebUIVersion"),
                    mac1 = xget(devinfo, "MacAddress1"),
                    mac2 = xget(devinfo, "MacAddress2"),
                    productFamily = xget(devinfo, "ProductFamily"),
                    classify = xget(devinfo, "Classify"),
                    workmode = xget(devinfo, "workmode"),
                    wanIp = xget(devinfo, "WanIPAddress")
                )
            )
            Result.success(dashboard)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listSms(user: String, pass: String, page: Int = 1, count: Int = 20): Result<SmsListResult> = withContext(Dispatchers.IO) {
        try {
            if (session.isEmpty() || token.isEmpty()) {
                ensureLoggedIn(user, pass).getOrElse { return@withContext Result.failure(it) }
            }
            val payload = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><request><PageIndex>$page</PageIndex><ReadCount>$count</ReadCount><BoxType>1</BoxType><SortType>0</SortType><Ascending>0</Ascending><UnreadPreferred>0</UnreadPreferred></request>"
            val res = postEp("api/sms/sms-list", payload)
            val cnt = xget(res, "Count")?.toIntOrNull() ?: 0
            val messages = mutableListOf<SmsMessage>()
            res.split("<Message>").drop(1).forEach { block ->
                val endIdx = block.indexOf("</Message>")
                if (endIdx != -1) {
                    val msgBlock = block.substring(0, endIdx)
                    val index = xget(msgBlock, "Index")
                    val content = xget(msgBlock, "Content")
                    val date = xget(msgBlock, "Date")
                    if (index != null || content != null || date != null) {
                        messages.add(
                            SmsMessage(
                                smstat = xget(msgBlock, "Smstat")?.toIntOrNull() ?: 0,
                                index = index?.toLongOrNull() ?: 0L,
                                phone = xget(msgBlock, "Phone").orEmpty(),
                                content = content.orEmpty(),
                                date = date.orEmpty(),
                                saveType = xget(msgBlock, "SaveType")?.toIntOrNull() ?: 0,
                                priority = xget(msgBlock, "Priority")?.toIntOrNull() ?: 0,
                                smsType = xget(msgBlock, "SmsType")?.toIntOrNull() ?: 0
                            )
                        )
                    }
                }
            }
            Result.success(SmsListResult(cnt, messages))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun smsAction(user: String, pass: String, action: String, index: Long): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            if (session.isEmpty() || token.isEmpty()) {
                ensureLoggedIn(user, pass).getOrElse { return@withContext Result.failure(it) }
            }
            val endpoint = if (action == "read") "api/sms/set-read" else "api/sms/delete-sms"
            val payload = "<?xml version=\"1.0\" encoding=\"UTF-8\"?><request><Index>$index</Index></request>"
            val res = postEp(endpoint, payload)
            val ok = xget(res, "response") == "OK"
            if (ok) Result.success(true) else Result.failure(Exception("${action}_failed"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}

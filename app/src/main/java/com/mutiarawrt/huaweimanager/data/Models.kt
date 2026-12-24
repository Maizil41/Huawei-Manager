package com.mutiarawrt.huaweimanager.data

data class NetworkInfo(
    val operator: String? = null,
    val status: String? = null,
    val signal: String? = null,
    val plmn: String? = null,
    val netMode: String? = null,
    val pci: String? = null,
    val rssi: String? = null,
    val rsrp: String? = null,
    val sinr: String? = null,
    val rsrq: String? = null,
    val rscp: String? = null,
    val ecio: String? = null,
    val lacDec: Long? = null,
    val lacHex: String? = null,
    val cellIdDec: Long? = null,
    val cellIdHex: String? = null,
    val enbRnc: Long? = null,
    val cellIndex: Long? = null,
    val band: String? = null,
    val earfcnDl: String? = null,
    val earfcnUl: String? = null,
    val bwDl: Int? = null,
    val bwUl: Int? = null,
    val freqDl: String? = null,
    val freqUl: String? = null
)

data class ConnectionInfo(
    val crx: String = "0.00 B",
    val ctx: String = "0.00 B",
    val trx: String = "0.00 B",
    val ttx: String = "0.00 B",
    val cconn: String = "00:00:00",
    val tconn: String = "00:00:00"
)

data class TrafficInfo(
    val rx: String = "0.00 b/s",
    val tx: String = "0.00 b/s"
)

data class DeviceInfo(
    val model: String? = null,
    val serial: String? = null,
    val imei: String? = null,
    val imsi: String? = null,
    val iccid: String? = null,
    val msisdn: String? = null,
    val hardware: String? = null,
    val software: String? = null,
    val webui: String? = null,
    val mac1: String? = null,
    val mac2: String? = null,
    val productFamily: String? = null,
    val classify: String? = null,
    val workmode: String? = null,
    val wanIp: String? = null
)

data class ModemDashboard(
    val host: String = "",
    val network: NetworkInfo = NetworkInfo(),
    val connection: ConnectionInfo = ConnectionInfo(),
    val traffic: TrafficInfo = TrafficInfo(),
    val device: DeviceInfo = DeviceInfo()
)

data class SmsMessage(
    val smstat: Int = 0,
    val index: Long = 0,
    val phone: String = "",
    val content: String = "",
    val date: String = "",
    val saveType: Int = 0,
    val priority: Int = 0,
    val smsType: Int = 0
)

data class SmsListResult(
    val count: Int = 0,
    val messages: List<SmsMessage> = emptyList()
)

data class ModemConfig(
    val host: String = "192.168.8.1",
    val user: String = "admin",
    val pass: String = "admin",
    val autoRefresh: Boolean = true,
    val refreshIntervalSec: Int = 3
)

package com.b618.modemasistani

data class SignalData(
    val rsrp: Int? = null,
    val rsrq: Int? = null,
    val sinr: Int? = null,
    val rssi: Int? = null,
    val band: String = "--",
    val cellId: String = "--",
    val dlBandwidth: String = "--",
    val ulBandwidth: String = "--",
    val networkType: String = "--",
    val allowedLteBandHex: String = "--",
    val deviceName: String = "Huawei B618s-22d"
)

data class RoomMeasurement(
    val roomName: String,
    val rsrp: Int?,
    val sinr: Int?,
    val rsrq: Int?,
    val band: String,
    val score: Int
)

data class DiagnosisResult(
    val score: Int,
    val title: String,
    val body: String,
    val severity: Severity
)

enum class Severity {
    GOOD, WARNING, CRITICAL
}

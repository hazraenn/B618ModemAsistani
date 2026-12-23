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
    val deviceName: String = "Huawei B618s-22d",
    val downloadRateBps: Long = 0L,
    val uploadRateBps: Long = 0L,
    val connectedUsers: Int? = null
)

data class SignalHistoryEntry(
    val score: Int,
    val band: String,
    val cellId: String,
    val rsrp: Int?,
    val sinr: Int?
)

data class RoomMeasurement(
    val roomName: String,
    val rsrp: Int?,
    val sinr: Int?,
    val rsrq: Int?,
    val band: String,
    val score: Int
)

data class BandTestResult(
    val label: String,
    val bands: List<Int>?,
    val score: Int,
    val rsrp: Int?,
    val sinr: Int?,
    val rsrq: Int?
)

sealed class AiAction {
    object None : AiAction()
    data class LockBand(val label: String, val bands: List<Int>) : AiAction()
    object RunAutoOptimize : AiAction()
    object ReconnectData : AiAction()
    object RebootModem : AiAction()
}

data class DiagnosisResult(
    val score: Int,
    val title: String,
    val body: String,
    val actionLabel: String?,
    val action: AiAction,
    val severity: Severity
)

enum class Severity {
    GOOD, WARNING, CRITICAL
}

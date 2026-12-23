package com.b618.modemasistani

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var etIp: TextInputEditText
    private lateinit var etUser: TextInputEditText
    private lateinit var etPass: TextInputEditText
    private lateinit var cbRemember: CheckBox
    private lateinit var btnConnect: MaterialButton
    private lateinit var btnDemo: MaterialButton
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar

    private lateinit var tvDiagnosisTitle: TextView
    private lateinit var tvDiagnosisBody: TextView
    private lateinit var tvAntennaVerdict: TextView
    private lateinit var btnAiAction: MaterialButton
    private lateinit var btnAutoOptimize: MaterialButton
    private lateinit var swWatchdog: Switch
    private lateinit var tvOptimizeReport: TextView

    private lateinit var tvSpeedResult: TextView
    private lateinit var btnSpeedTest: MaterialButton

    private lateinit var tvScoreBadge: TextView
    private lateinit var tvDeviceLine: TextView
    private lateinit var tvLiveTraffic: TextView
    private lateinit var tvExtraInfo: TextView
    private lateinit var tvRsrp: TextView
    private lateinit var tvRsrpLabel: TextView
    private lateinit var tvSinr: TextView
    private lateinit var tvSinrLabel: TextView
    private lateinit var tvRsrq: TextView
    private lateinit var tvRsrqLabel: TextView
    private lateinit var tvRssi: TextView
    private lateinit var tvCellInfo: TextView
    private lateinit var trendView: SignalTrendView
    private lateinit var btnRefresh: MaterialButton
    private lateinit var btnAutoRefresh: MaterialButton
    private lateinit var btnShareReport: MaterialButton

    private lateinit var tvCurrentBandMask: TextView
    private lateinit var btnLock4g: MaterialButton
    private lateinit var btnModeAuto: MaterialButton
    private lateinit var btnReconnect: MaterialButton
    private lateinit var btnReboot: MaterialButton

    private lateinit var etRoomName: TextInputEditText
    private lateinit var btnSaveSpot: MaterialButton
    private lateinit var btnClearSpots: MaterialButton
    private lateinit var tvSpotsList: TextView

    private var hilinkClient: HuaweiHilinkClient? = null
    private var lastSignal: SignalData? = null
    private var lastSpeedResult: SpeedTestResult? = null
    private var lastWinningBands: List<Int>? = listOf(1, 3)
    private var lowScoreStreak = 0
    private var currentAiAction: AiAction = AiAction.None
    private var autoRefreshJob: Job? = null
    private var isDemoMode: Boolean = false
    private val signalHistory = mutableListOf<SignalHistoryEntry>()
    private val roomMeasurements = mutableListOf<RoomMeasurement>()
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.getDefault())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        loadSavedPrefs()
        loadSavedSpots()
        setupListeners()
    }

    private fun bindViews() {
        etIp = findViewById(R.id.etIp)
        etUser = findViewById(R.id.etUser)
        etPass = findViewById(R.id.etPass)
        cbRemember = findViewById(R.id.cbRemember)
        btnConnect = findViewById(R.id.btnConnect)
        btnDemo = findViewById(R.id.btnDemo)
        tvStatus = findViewById(R.id.tvStatus)
        progressBar = findViewById(R.id.progressBar)

        tvDiagnosisTitle = findViewById(R.id.tvDiagnosisTitle)
        tvDiagnosisBody = findViewById(R.id.tvDiagnosisBody)
        tvAntennaVerdict = findViewById(R.id.tvAntennaVerdict)
        btnAiAction = findViewById(R.id.btnAiAction)
        btnAutoOptimize = findViewById(R.id.btnAutoOptimize)
        swWatchdog = findViewById(R.id.swWatchdog)
        tvOptimizeReport = findViewById(R.id.tvOptimizeReport)

        tvSpeedResult = findViewById(R.id.tvSpeedResult)
        btnSpeedTest = findViewById(R.id.btnSpeedTest)

        tvScoreBadge = findViewById(R.id.tvScoreBadge)
        tvDeviceLine = findViewById(R.id.tvDeviceLine)
        tvLiveTraffic = findViewById(R.id.tvLiveTraffic)
        tvExtraInfo = findViewById(R.id.tvExtraInfo)
        tvRsrp = findViewById(R.id.tvRsrp)
        tvRsrpLabel = findViewById(R.id.tvRsrpLabel)
        tvSinr = findViewById(R.id.tvSinr)
        tvSinrLabel = findViewById(R.id.tvSinrLabel)
        tvRsrq = findViewById(R.id.tvRsrq)
        tvRsrqLabel = findViewById(R.id.tvRsrqLabel)
        tvRssi = findViewById(R.id.tvRssi)
        tvCellInfo = findViewById(R.id.tvCellInfo)
        trendView = findViewById(R.id.trendView)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnAutoRefresh = findViewById(R.id.btnAutoRefresh)
        btnShareReport = findViewById(R.id.btnShareReport)

        tvCurrentBandMask = findViewById(R.id.tvCurrentBandMask)
        btnLock4g = findViewById(R.id.btnLock4g)
        btnModeAuto = findViewById(R.id.btnModeAuto)
        btnReconnect = findViewById(R.id.btnReconnect)
        btnReboot = findViewById(R.id.btnReboot)

        etRoomName = findViewById(R.id.etRoomName)
        btnSaveSpot = findViewById(R.id.btnSaveSpot)
        btnClearSpots = findViewById(R.id.btnClearSpots)
        tvSpotsList = findViewById(R.id.tvSpotsList)
    }

    private fun loadSavedPrefs() {
        val prefs = getSharedPreferences("b618_prefs", Context.MODE_PRIVATE)
        if (prefs.getBoolean("remember", false)) {
            cbRemember.isChecked = true
            etIp.setText(prefs.getString("ip", "192.168.8.1"))
            etUser.setText(prefs.getString("user", "admin"))
            etPass.setText(prefs.getString("pass", ""))
        }
    }

    private fun savePrefs(ip: String, user: String, pass: String) {
        val prefs = getSharedPreferences("b618_prefs", Context.MODE_PRIVATE).edit()
        if (cbRemember.isChecked) {
            prefs.putBoolean("remember", true)
            prefs.putString("ip", ip)
            prefs.putString("user", user)
            prefs.putString("pass", pass)
        } else {
            prefs.clear()
        }
        prefs.apply()
    }

    private fun loadSavedSpots() {
        val prefs = getSharedPreferences("b618_spots", Context.MODE_PRIVATE)
        val raw = prefs.getString("list", "").orEmpty()
        roomMeasurements.clear()
        if (raw.isNotEmpty()) {
            raw.split("||").forEach { row ->
                val p = row.split(";;")
                if (p.size == 6) {
                    roomMeasurements.add(
                        RoomMeasurement(p[0], p[1].toIntOrNull(), p[2].toIntOrNull(), p[3].toIntOrNull(), p[4], p[5].toIntOrNull() ?: 0)
                    )
                }
            }
        }
        renderSpotsList()
    }

    private fun persistSpots() {
        val serialized = roomMeasurements.joinToString("||") {
            "${it.roomName.replace("||", " ").replace(";;", " ")};;${it.rsrp ?: ""};;${it.sinr ?: ""};;${it.rsrq ?: ""};;${it.band};;${it.score}"
        }
        getSharedPreferences("b618_spots", Context.MODE_PRIVATE).edit().putString("list", serialized).apply()
    }

    private fun setupListeners() {
        btnConnect.setOnClickListener { connectAndMeasure() }
        btnDemo.setOnClickListener { runDemoMeasurement() }
        btnRefresh.setOnClickListener { if (isDemoMode) runDemoMeasurement() else refreshSignalOnly() }
        btnAutoRefresh.setOnClickListener { toggleAutoRefresh() }
        btnAiAction.setOnClickListener { executeAiAction() }
        btnAutoOptimize.setOnClickListener { runAutoBandOptimizer() }
        btnSpeedTest.setOnClickListener { runSpeedAndPingTest() }
        btnShareReport.setOnClickListener { shareSignalReport() }

        btnLock4g.setOnClickListener { applyBands(null, "Sadece 4G", "03") }
        btnModeAuto.setOnClickListener { applyBands(null, "3G/4G Otomatik", "00") }
        btnReconnect.setOnClickListener { runReconnectData() }
        btnReboot.setOnClickListener { confirmRebootModem() }

        btnSaveSpot.setOnClickListener { saveCurrentSpot() }
        btnClearSpots.setOnClickListener {
            roomMeasurements.clear()
            persistSpots()
            renderSpotsList()
        }

        findViewById<Button>(R.id.btnBandAuto).setOnClickListener { applyBands(null, "AUTO") }
        findViewById<Button>(R.id.btnBandB1).setOnClickListener { applyBands(listOf(1), "B1") }
        findViewById<Button>(R.id.btnBandB3).setOnClickListener { applyBands(listOf(3), "B3") }
        findViewById<Button>(R.id.btnBandB7).setOnClickListener { applyBands(listOf(7), "B7") }
        findViewById<Button>(R.id.btnBandB20).setOnClickListener { applyBands(listOf(20), "B20") }
        findViewById<Button>(R.id.btnBandB1B3).setOnClickListener { applyBands(listOf(1, 3), "B1+B3") }
        findViewById<Button>(R.id.btnBandB3B7).setOnClickListener { applyBands(listOf(3, 7), "B3+B7") }
        findViewById<Button>(R.id.btnBandB1B3B7).setOnClickListener { applyBands(listOf(1, 3, 7), "B1+B3+B7") }
    }

    private fun connectAndMeasure() {
        val ip = etIp.text?.toString()?.trim().orEmpty().ifEmpty { "192.168.8.1" }
        val user = etUser.text?.toString()?.trim().orEmpty().ifEmpty { "admin" }
        val pass = etPass.text?.toString().orEmpty()
        if (pass.isEmpty()) {
            toast("Lütfen modem şifreni gir veya 'Demo' modunu dene.")
            return
        }

        isDemoMode = false
        savePrefs(ip, user, pass)
        setLoading(true, "Modeme bağlanılıyor ($ip)...")

        lifecycleScope.launch {
            val client = HuaweiHilinkClient(ip)
            val loginRes = withContext(Dispatchers.IO) { client.login(user, pass) }
            if (loginRes.isFailure) {
                setLoading(false, "Hata: ${loginRes.exceptionOrNull()?.message}")
                return@launch
            }
            hilinkClient = client
            val sigRes = withContext(Dispatchers.IO) { client.fetchSignalData() }
            setLoading(
                false,
                if (sigRes.isSuccess) "Bağlandı ✓ Sinyal değerleri güncellendi."
                else "Hata: ${sigRes.exceptionOrNull()?.message}"
            )
            sigRes.getOrNull()?.let { renderSignal(it) }
        }
    }

    private fun refreshSignalOnly() {
        val client = hilinkClient ?: run { connectAndMeasure(); return }
        setLoading(true, "Sinyal yenileniyor...")
        lifecycleScope.launch {
            val sigRes = withContext(Dispatchers.IO) { client.fetchSignalData() }
            setLoading(
                false,
                if (sigRes.isSuccess) "Sinyal güncellendi ✓"
                else "Yenileme hatası: ${sigRes.exceptionOrNull()?.message}"
            )
            sigRes.getOrNull()?.let { renderSignal(it) }
        }
    }

    private fun toggleAutoRefresh() {
        if (autoRefreshJob?.isActive == true) {
            autoRefreshJob?.cancel()
            btnAutoRefresh.text = "Canlı Takip: Kapalı"
            return
        }
        if (hilinkClient == null && !isDemoMode) {
            toast("Önce 'Bağlan ve Ölç' veya 'Demo' tuşuna bas.")
            return
        }
        btnAutoRefresh.text = "Canlı Takip: Açık (3sn)"
        autoRefreshJob = lifecycleScope.launch {
            while (isActive) {
                if (isDemoMode) {
                    runDemoMeasurement()
                } else {
                    val sigRes = withContext(Dispatchers.IO) { hilinkClient?.fetchSignalData() }
                    val sig = sigRes?.getOrNull()
                    if (sig != null) {
                        renderSignal(sig)
                        runWatchdogIfNeeded(sig)
                    }
                }
                delay(3000)
            }
        }
    }

    private suspend fun runWatchdogIfNeeded(sig: SignalData) {
        if (!swWatchdog.isChecked || isDemoMode) return
        val score = SignalAnalyzer.calculateScore(sig)
        if (score in 1..40 || sig.band == "20" || sig.band == "8") {
            lowScoreStreak++
        } else {
            lowScoreStreak = 0
        }
        if (lowScoreStreak >= 3) {
            lowScoreStreak = 0
            val targetBands = lastWinningBands ?: listOf(1, 3)
            tvStatus.text = "Akıllı Bekçi: Düşük performans algılandı → B${targetBands.joinToString("+B")} tekrar kilitleniyor..."
            withContext(Dispatchers.IO) { hilinkClient?.setLteBands(targetBands) }
            delay(3500)
        }
    }

    private fun runSpeedAndPingTest() {
        btnSpeedTest.isEnabled = false
        tvSpeedResult.text = "Test ediliyor... (~5 saniye bekle)"
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { SpeedTester.runQuickTest() }
            lastSpeedResult = res
            val pingStr = if (res.pingMs >= 0) "${res.pingMs} ms" else "Başarısız"
            tvSpeedResult.text = "İndirme: ${String.format("%.1f", res.downloadMbps)} Mbps | Ping: $pingStr | Jitter: ${res.jitterMs} ms"
            btnSpeedTest.isEnabled = true
        }
    }

    private fun shareSignalReport() {
        val sig = lastSignal ?: run { toast("Önce bir ölçüm yap."); return }
        val report = SignalAnalyzer.buildShareReport(
            data = sig,
            score = SignalAnalyzer.calculateScore(sig),
            speed = lastSpeedResult,
            history = signalHistory,
            spots = roomMeasurements
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Huawei B618s-22d Sinyal Raporu")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        startActivity(Intent.createChooser(intent, "Raporu Paylaş"))
    }

    private fun executeAiAction() {
        when (val act = currentAiAction) {
            is AiAction.LockBand -> applyBands(act.bands, act.label)
            is AiAction.RunAutoOptimize -> runAutoBandOptimizer()
            is AiAction.ReconnectData -> runReconnectData()
            is AiAction.Lock4gOnly -> applyBands(null, "Sadece 4G", "03")
            is AiAction.RebootModem -> confirmRebootModem()
            is AiAction.None -> {}
        }
    }

    private fun runAutoBandOptimizer() {
        if (!isDemoMode && hilinkClient == null) {
            toast("Önce modeme bağlan veya 'Demo' modunu aç.")
            return
        }
        val candidates = listOf(
            "B1" to listOf(1),
            "B3" to listOf(3),
            "B7" to listOf(7),
            "B1+B3" to listOf(1, 3),
            "B3+B7" to listOf(3, 7),
            "B1+B3+B7" to listOf(1, 3, 7)
        )
        btnAutoOptimize.isEnabled = false
        tvOptimizeReport.visibility = View.VISIBLE
        tvOptimizeReport.text = "Oto-optimizasyon başladı... En iyi bant aranıyor."

        lifecycleScope.launch {
            val results = mutableListOf<BandTestResult>()
            for ((idx, pair) in candidates.withIndex()) {
                val (label, bands) = pair
                setLoading(true, "Test ediliyor (${idx + 1}/${candidates.size}): $label...")
                if (isDemoMode) {
                    delay(400)
                    val sim = SignalData(-102 + Random.nextInt(22), -15 + Random.nextInt(7), 2 + Random.nextInt(20), -75, "--", bands.first().toString())
                    results.add(BandTestResult(label, bands, SignalAnalyzer.calculateScore(sim), sim.rsrp, sim.sinr, sim.rsrq))
                } else {
                    val client = hilinkClient!!
                    val setRes = withContext(Dispatchers.IO) { client.setLteBands(bands) }
                    if (setRes.isSuccess) {
                        delay(4200)
                        val sig = withContext(Dispatchers.IO) { client.fetchSignalData() }.getOrNull()
                        if (sig != null && (sig.rsrp != null || sig.sinr != null)) {
                            results.add(BandTestResult(label, bands, SignalAnalyzer.calculateScore(sig), sig.rsrp, sig.sinr, sig.rsrq))
                        }
                    }
                }
            }
            if (results.isEmpty()) {
                tvOptimizeReport.text = "Hiçbir banttan geçerli ölçüm alınamadı. AUTO moduna alınıyor."
                if (!isDemoMode) withContext(Dispatchers.IO) { hilinkClient?.setLteBands(null) }
                setLoading(false, "Oto-optimizasyon tamamlanamadı.")
                btnAutoOptimize.isEnabled = true
                return@launch
            }
            val sorted = results.sortedByDescending { it.score }
            val best = sorted.first()
            lastWinningBands = best.bands

            if (!isDemoMode) {
                setLoading(true, "Kazanan bant kilitleniyor: ${best.label}...")
                withContext(Dispatchers.IO) { hilinkClient?.setLteBands(best.bands) }
                delay(3500)
                withContext(Dispatchers.IO) { hilinkClient?.fetchSignalData() }?.getOrNull()?.let { renderSignal(it) }
            }
            tvOptimizeReport.text = sorted.mapIndexed { i, r ->
                val mark = if (i == 0) "★ SEÇİLEN: " else "${i + 1}. "
                "$mark${r.label} → ${r.score}/100 (RSRP: ${r.rsrp ?: "--"}, SINR: ${r.sinr ?: "--"})"
            }.joinToString("\n")
            setLoading(false, "En iyi bant kilitlendi: ${best.label} (${best.score}/100) ✓")
            btnAutoOptimize.isEnabled = true
        }
    }

    private fun runReconnectData() {
        if (isDemoMode) {
            toast("Demo: Mobil veri yenilendi.")
            runDemoMeasurement()
            return
        }
        val client = hilinkClient ?: run { toast("Önce modeme bağlan."); return }
        setLoading(true, "Bağlantı yenileniyor...")
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { client.reconnectMobileData() }
            if (res.isSuccess) {
                delay(3000)
                withContext(Dispatchers.IO) { client.fetchSignalData() }.getOrNull()?.let { renderSignal(it) }
                setLoading(false, "Bağlantı yenilendi ✓")
            } else {
                setLoading(false, "Yenileme hatası: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    private fun confirmRebootModem() {
        if (isDemoMode) { toast("Demo: Reboot simüle edildi."); return }
        val client = hilinkClient ?: run { toast("Önce modeme bağlan."); return }
        AlertDialog.Builder(this)
            .setTitle("Modemi Yeniden Başlat")
            .setMessage("Huawei B618s-22d yaklaşık 1 dakika kapanıp açılacak. Onaylıyor musun?")
            .setPositiveButton("Evet, Başlat") { _, _ ->
                setLoading(true, "Yeniden başlatma komutu gönderiliyor...")
                lifecycleScope.launch {
                    val res = withContext(Dispatchers.IO) { client.rebootModem() }
                    setLoading(false, if (res.isSuccess) "Modem yeniden başlatılıyor ✓" else "Hata: ${res.exceptionOrNull()?.message}")
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun applyBands(bands: List<Int>?, label: String, mode: String = "03") {
        if (isDemoMode) {
            val sample = lastSignal?.copy(
                band = if (bands == null) "3" else bands.first().toString(),
                allowedLteBandHex = if (bands == null) "7FFFFFFFFFFFFFFF" else bands.fold(0L) { acc, b -> acc or (1L shl (b - 1)) }.toString(16)
            )
            if (sample != null) renderSignal(sample)
            toast("Demo: $label seçildi.")
            return
        }
        val client = hilinkClient ?: run { toast("Önce modeme bağlan."); return }
        setLoading(true, "$label uygulanıyor...")
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { client.setLteBands(bands, mode) }
            if (res.isSuccess) {
                if (bands != null) lastWinningBands = bands
                delay(4200)
                withContext(Dispatchers.IO) { client.fetchSignalData() }.getOrNull()?.let { renderSignal(it) }
                setLoading(false, "$label uygulandı ✓")
            } else {
                setLoading(false, "Hata: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    private fun runDemoMeasurement() {
        isDemoMode = true
        val scenarios = listOf(
            SignalData(-104, -16, 2, -78, "128", "20", "41822103", "10 MHz", "10 MHz", "4G (LTE)", "03", "80000", "Huawei B618s-22d", "11.198", "Turkcell", "100.64.12.4", 3, 1_450_000L, 380_000L, 42_500_000_000L, 6_200_000_000L, 18400L, 4),
            SignalData(-93, -12, 10, -69, "128", "3", "41822101", "20 MHz", "20 MHz", "4.5G+ (LTE-A)", "03", "5", "Huawei B618s-22d", "11.198", "Turkcell", "100.64.12.4", 4, 4_200_000L, 950_000L, 42_600_000_000L, 6_250_000_000L, 18410L, 5),
            SignalData(-84, -9, 18, -62, "215", "1", "41822107", "20 MHz", "20 MHz", "4.5G+ (LTE-A)", "03", "45", "Huawei B618s-22d", "11.198", "Turkcell", "100.64.12.4", 5, 8_600_000L, 1_900_000L, 42_800_000_000L, 6_300_000_000L, 18420L, 5)
        )
        val picked = scenarios[Random.nextInt(scenarios.size)]
        tvStatus.text = "Demo Modu: Örnek Huawei B618s-22d verisi gösteriliyor."
        renderSignal(picked)
    }

    private fun renderSignal(data: SignalData) {
        lastSignal = data
        val baseScore = SignalAnalyzer.calculateScore(data)
        if (baseScore > 0) {
            signalHistory.add(SignalHistoryEntry(timeFmt.format(Date()), baseScore, data.band, data.cellId, data.rsrp, data.sinr, data.rsrq))
            if (signalHistory.size > 24) signalHistory.removeAt(0)
            trendView.updateScores(signalHistory.map { it.score })
        }

        val diagnosis = SignalAnalyzer.diagnose(data, signalHistory)
        currentAiAction = diagnosis.action

        tvScoreBadge.text = "Skor: ${diagnosis.score} / 100"
        tvDeviceLine.text = "${data.operatorName} | ${data.networkType} | Aktif Bant: B${data.band}"
        val usersStr = data.connectedUsers?.toString() ?: "--"
        tvLiveTraffic.text = "Anlık: ↓ ${SignalAnalyzer.formatRate(data.downloadRateBps)} | ↑ ${SignalAnalyzer.formatRate(data.uploadRateBps)} | Cihaz: $usersStr | ${SignalAnalyzer.formatUptime(data.uptimeSeconds)}"
        tvExtraInfo.text = "WAN IP: ${data.wanIp} | Toplam: ↓ ${SignalAnalyzer.formatGb(data.totalDownloadBytes)} / ↑ ${SignalAnalyzer.formatGb(data.totalUploadBytes)}"
        tvCurrentBandMask.text = "Mevcut izinli bantlar: ${SignalAnalyzer.formatBandMask(data.allowedLteBandHex)}"

        tvRsrp.text = data.rsrp?.let { "$it dBm" } ?: "-- dBm"
        tvRsrpLabel.text = SignalAnalyzer.rsrpLabel(data.rsrp)
        tvRsrp.setTextColor(colorForScore(data.rsrp, -85, -100))

        tvSinr.text = data.sinr?.let { "$it dB" } ?: "-- dB"
        tvSinrLabel.text = SignalAnalyzer.sinrLabel(data.sinr)
        tvSinr.setTextColor(colorForScore(data.sinr, 13, 5))

        tvRsrq.text = data.rsrq?.let { "$it dB" } ?: "-- dB"
        tvRsrqLabel.text = SignalAnalyzer.rsrqLabel(data.rsrq)
        tvRsrq.setTextColor(colorForScore(data.rsrq, -10, -14))

        tvRssi.text = data.rssi?.let { "$it dBm" } ?: "-- dBm"
        tvCellInfo.text = "eNodeB: ${SignalAnalyzer.calculateEnodebId(data.cellId)} | PCI: ${data.pci}"

        tvDiagnosisTitle.text = diagnosis.title
        tvDiagnosisBody.text = diagnosis.body
        tvAntennaVerdict.text = diagnosis.antennaVerdict
        val titleColor = when (diagnosis.severity) {
            Severity.GOOD -> R.color.accent_green
            Severity.WARNING -> R.color.accent_amber
            Severity.CRITICAL -> R.color.accent_red
        }
        tvDiagnosisTitle.setTextColor(ContextCompat.getColor(this, titleColor))

        if (diagnosis.actionLabel != null && diagnosis.action !is AiAction.None) {
            btnAiAction.visibility = View.VISIBLE
            btnAiAction.text = diagnosis.actionLabel
        } else {
            btnAiAction.visibility = View.GONE
        }
    }

    private fun colorForScore(value: Int?, goodMin: Int, midMin: Int): Int {
        val colorRes = when {
            value == null -> R.color.text_primary
            value >= goodMin -> R.color.accent_green
            value >= midMin -> R.color.accent_amber
            else -> R.color.accent_red
        }
        return ContextCompat.getColor(this, colorRes)
    }

    private fun saveCurrentSpot() {
        val sig = lastSignal ?: run { toast("Önce bir ölçüm yap."); return }
        val room = etRoomName.text?.toString()?.trim().orEmpty().ifEmpty { "Konum ${roomMeasurements.size + 1}" }
        roomMeasurements.add(RoomMeasurement(room, sig.rsrp, sig.sinr, sig.rsrq, sig.band, SignalAnalyzer.calculateScore(sig)))
        persistSpots()
        etRoomName.setText("")
        renderSpotsList()
    }

    private fun renderSpotsList() {
        if (roomMeasurements.isEmpty()) {
            tvSpotsList.text = "Henüz oda ölçümü kaydedilmedi."
            return
        }
        val sorted = roomMeasurements.sortedByDescending { it.score }
        tvSpotsList.text = sorted.mapIndexed { idx, m ->
            val prefix = if (idx == 0) "★ EN İYİ: " else "${idx + 1}. "
            "${prefix}${m.roomName} → ${m.score}/100 | RSRP: ${m.rsrp ?: "--"} dBm | SINR: ${m.sinr ?: "--"} dB | B${m.band}"
        }.joinToString("\n")
    }

    private fun setLoading(loading: Boolean, message: String) {
        progressBar.visibility = if (loading) View.VISIBLE else View.GONE
        tvStatus.text = message
        btnConnect.isEnabled = !loading
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        autoRefreshJob?.cancel()
        super.onDestroy()
    }
}

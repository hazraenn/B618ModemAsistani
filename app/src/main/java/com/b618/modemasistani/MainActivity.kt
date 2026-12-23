package com.b618.modemasistani

import android.content.Context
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
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var etIp: TextInputEditText
    private lateinit var etUser: TextInputEditText
    private lateinit var etPass: TextInputEditText
    private lateinit var cbRemember: CheckBox
    private lateinit var btnConnect: MaterialButton
    private lateinit var btnDemo: MaterialButton
    private lateinit var btnRefresh: MaterialButton
    private lateinit var btnAutoRefresh: MaterialButton
    private lateinit var tvStatus: TextView
    private lateinit var progressBar: ProgressBar

    private lateinit var tvDiagnosisTitle: TextView
    private lateinit var tvDiagnosisBody: TextView
    private lateinit var btnAiAction: MaterialButton
    private lateinit var btnAutoOptimize: MaterialButton
    private lateinit var tvOptimizeReport: TextView

    private lateinit var tvScoreBadge: TextView
    private lateinit var tvDeviceLine: TextView
    private lateinit var tvLiveTraffic: TextView
    private lateinit var tvRsrp: TextView
    private lateinit var tvRsrpLabel: TextView
    private lateinit var tvSinr: TextView
    private lateinit var tvSinrLabel: TextView
    private lateinit var tvRsrq: TextView
    private lateinit var tvRsrqLabel: TextView
    private lateinit var tvRssi: TextView
    private lateinit var tvCellInfo: TextView
    private lateinit var trendView: SignalTrendView

    private lateinit var tvCurrentBandMask: TextView
    private lateinit var btnReconnect: MaterialButton
    private lateinit var btnReboot: MaterialButton

    private lateinit var etRoomName: TextInputEditText
    private lateinit var btnSaveSpot: MaterialButton
    private lateinit var btnClearSpots: MaterialButton
    private lateinit var tvSpotsList: TextView

    private var hilinkClient: HuaweiHilinkClient? = null
    private var lastSignal: SignalData? = null
    private var currentAiAction: AiAction = AiAction.None
    private var autoRefreshJob: Job? = null
    private var isDemoMode: Boolean = false
    private val signalHistory = mutableListOf<SignalHistoryEntry>()
    private val roomMeasurements = mutableListOf<RoomMeasurement>()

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
        btnRefresh = findViewById(R.id.btnRefresh)
        btnAutoRefresh = findViewById(R.id.btnAutoRefresh)
        tvStatus = findViewById(R.id.tvStatus)
        progressBar = findViewById(R.id.progressBar)

        tvDiagnosisTitle = findViewById(R.id.tvDiagnosisTitle)
        tvDiagnosisBody = findViewById(R.id.tvDiagnosisBody)
        btnAiAction = findViewById(R.id.btnAiAction)
        btnAutoOptimize = findViewById(R.id.btnAutoOptimize)
        tvOptimizeReport = findViewById(R.id.tvOptimizeReport)

        tvScoreBadge = findViewById(R.id.tvScoreBadge)
        tvDeviceLine = findViewById(R.id.tvDeviceLine)
        tvLiveTraffic = findViewById(R.id.tvLiveTraffic)
        tvRsrp = findViewById(R.id.tvRsrp)
        tvRsrpLabel = findViewById(R.id.tvRsrpLabel)
        tvSinr = findViewById(R.id.tvSinr)
        tvSinrLabel = findViewById(R.id.tvSinrLabel)
        tvRsrq = findViewById(R.id.tvRsrq)
        tvRsrqLabel = findViewById(R.id.tvRsrqLabel)
        tvRssi = findViewById(R.id.tvRssi)
        tvCellInfo = findViewById(R.id.tvCellInfo)
        trendView = findViewById(R.id.trendView)

        tvCurrentBandMask = findViewById(R.id.tvCurrentBandMask)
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
                        RoomMeasurement(
                            roomName = p[0],
                            rsrp = p[1].toIntOrNull(),
                            sinr = p[2].toIntOrNull(),
                            rsrq = p[3].toIntOrNull(),
                            band = p[4],
                            score = p[5].toIntOrNull() ?: 0
                        )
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
        getSharedPreferences("b618_spots", Context.MODE_PRIVATE).edit()
            .putString("list", serialized)
            .apply()
    }

    private fun setupListeners() {
        btnConnect.setOnClickListener { connectAndMeasure() }
        btnDemo.setOnClickListener { runDemoMeasurement() }
        btnRefresh.setOnClickListener {
            if (isDemoMode) runDemoMeasurement() else refreshSignalOnly()
        }
        btnAutoRefresh.setOnClickListener { toggleAutoRefresh() }
        btnAiAction.setOnClickListener { executeAiAction() }
        btnAutoOptimize.setOnClickListener { runAutoBandOptimizer() }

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
        val client = hilinkClient
        if (client == null) {
            connectAndMeasure()
            return
        }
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
                    sigRes?.getOrNull()?.let { renderSignal(it) }
                }
                delay(3000)
            }
        }
    }

    private fun executeAiAction() {
        when (val act = currentAiAction) {
            is AiAction.LockBand -> applyBands(act.bands, act.label)
            is AiAction.RunAutoOptimize -> runAutoBandOptimizer()
            is AiAction.ReconnectData -> runReconnectData()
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
                    delay(450)
                    val sim = SignalData(
                        rsrp = -102 + Random.nextInt(22),
                        sinr = 2 + Random.nextInt(20),
                        rsrq = -15 + Random.nextInt(7),
                        band = bands.first().toString()
                    )
                    results.add(BandTestResult(label, bands, SignalAnalyzer.calculateScore(sim), sim.rsrp, sim.sinr, sim.rsrq))
                } else {
                    val client = hilinkClient!!
                    val setRes = withContext(Dispatchers.IO) { client.setLteBands(bands) }
                    if (setRes.isSuccess) {
                        delay(4200)
                        val sigRes = withContext(Dispatchers.IO) { client.fetchSignalData() }
                        val sig = sigRes.getOrNull()
                        if (sig != null && (sig.rsrp != null || sig.sinr != null)) {
                            results.add(
                                BandTestResult(
                                    label = label,
                                    bands = bands,
                                    score = SignalAnalyzer.calculateScore(sig),
                                    rsrp = sig.rsrp,
                                    sinr = sig.sinr,
                                    rsrq = sig.rsrq
                                )
                            )
                        }
                    }
                }
            }

            if (results.isEmpty()) {
                tvOptimizeReport.text = "Hiçbir banttan geçerli ölçüm alınamadı. Modem AUTO moduna alınıyor."
                if (!isDemoMode) {
                    withContext(Dispatchers.IO) { hilinkClient?.setLteBands(null) }
                }
                setLoading(false, "Oto-optimizasyon tamamlanamadı.")
                btnAutoOptimize.isEnabled = true
                return@launch
            }

            val sorted = results.sortedByDescending { it.score }
            val best = sorted.first()

            if (!isDemoMode) {
                setLoading(true, "Kazanan bant kilitleniyor: ${best.label}...")
                withContext(Dispatchers.IO) { hilinkClient?.setLteBands(best.bands) }
                delay(3500)
                val finalSig = withContext(Dispatchers.IO) { hilinkClient?.fetchSignalData() }
                finalSig?.getOrNull()?.let { renderSignal(it) }
            }

            val reportLines = sorted.mapIndexed { i, r ->
                val mark = if (i == 0) "★ SEÇİLEN: " else "${i + 1}. "
                "$mark${r.label} → ${r.score}/100 (RSRP: ${r.rsrp ?: "--"}, SINR: ${r.sinr ?: "--"})"
            }
            tvOptimizeReport.text = reportLines.joinToString("\n")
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
        val client = hilinkClient
        if (client == null) {
            toast("Önce modeme bağlan.")
            return
        }
        setLoading(true, "Bağlantı yenileniyor (mobil veri kapatılıp açılıyor)...")
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { client.reconnectMobileData() }
            if (res.isSuccess) {
                delay(3000)
                val sig = withContext(Dispatchers.IO) { client.fetchSignalData() }
                sig.getOrNull()?.let { renderSignal(it) }
                setLoading(false, "Bağlantı yenilendi ve yeni değerler okundu ✓")
            } else {
                setLoading(false, "Yenileme hatası: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    private fun confirmRebootModem() {
        if (isDemoMode) {
            toast("Demo: Yeniden başlatma komutu simüle edildi.")
            return
        }
        val client = hilinkClient
        if (client == null) {
            toast("Önce modeme bağlan.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Modemi Yeniden Başlat")
            .setMessage("Huawei B618s-22d yaklaşık 1 dakika kapanıp açılacak. Onaylıyor musun?")
            .setPositiveButton("Evet, Başlat") { _, _ ->
                setLoading(true, "Yeniden başlatma komutu gönderiliyor...")
                lifecycleScope.launch {
                    val res = withContext(Dispatchers.IO) { client.rebootModem() }
                    setLoading(
                        false,
                        if (res.isSuccess) "Modem yeniden başlatılıyor ✓ (1 dk sonra tekrar bağlan)"
                        else "Hata: ${res.exceptionOrNull()?.message}"
                    )
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun applyBands(bands: List<Int>?, label: String) {
        if (isDemoMode) {
            val sample = lastSignal?.copy(
                band = if (bands == null) "3" else bands.first().toString(),
                allowedLteBandHex = if (bands == null) "7FFFFFFFFFFFFFFF" else bands.fold(0L) { acc, b -> acc or (1L shl (b - 1)) }.toString(16)
            )
            if (sample != null) renderSignal(sample)
            toast("Demo: $label seçildi.")
            return
        }

        val client = hilinkClient
        if (client == null) {
            toast("Önce modeme bağlan.")
            return
        }

        setLoading(true, "$label bandı uygulanıyor...")
        lifecycleScope.launch {
            val res = withContext(Dispatchers.IO) { client.setLteBands(bands) }
            if (res.isSuccess) {
                delay(4200)
                val sigRes = withContext(Dispatchers.IO) { client.fetchSignalData() }
                sigRes.getOrNull()?.let { renderSignal(it) }
                setLoading(false, "Bant: $label uygulandı ve güncellendi ✓")
            } else {
                setLoading(false, "Bant hatası: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    private fun runDemoMeasurement() {
        isDemoMode = true
        val scenarios = listOf(
            SignalData(-104, 2, -16, -78, "20", "41822103", "10 MHz", "10 MHz", "4G (LTE)", "80000", "Huawei B618s-22d", 1_450_000L, 380_000L, 4),
            SignalData(-93, 10, -12, -69, "3", "41822101", "20 MHz", "20 MHz", "4.5G+ (LTE-A)", "5", "Huawei B618s-22d", 4_200_000L, 950_000L, 5),
            SignalData(-84, 18, -9, -62, "1", "41822107", "20 MHz", "20 MHz", "4.5G+ (LTE-A)", "45", "Huawei B618s-22d", 8_600_000L, 1_900_000L, 5)
        )
        val picked = scenarios[Random.nextInt(scenarios.size)]
        tvStatus.text = "Demo Modu: Örnek Huawei B618s-22d verisi gösteriliyor."
        renderSignal(picked)
    }

    private fun renderSignal(data: SignalData) {
        lastSignal = data
        val baseScore = SignalAnalyzer.calculateScore(data)
        if (baseScore > 0) {
            signalHistory.add(SignalHistoryEntry(baseScore, data.band, data.cellId, data.rsrp, data.sinr))
            if (signalHistory.size > 20) signalHistory.removeAt(0)
            trendView.updateScores(signalHistory.map { it.score })
        }

        val diagnosis = SignalAnalyzer.diagnose(data, signalHistory)
        currentAiAction = diagnosis.action

        tvScoreBadge.text = "Skor: ${diagnosis.score} / 100"
        tvDeviceLine.text = "${data.deviceName} | ${data.networkType} | Aktif Bant: B${data.band}"
        val usersStr = data.connectedUsers?.toString() ?: "--"
        tvLiveTraffic.text = "Anlık İndirme: ${SignalAnalyzer.formatRate(data.downloadRateBps)} | Yükleme: ${SignalAnalyzer.formatRate(data.uploadRateBps)} | Cihaz: $usersStr"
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
        tvCellInfo.text = "Cell: ${data.cellId} | BW: ${data.dlBandwidth}"

        tvDiagnosisTitle.text = diagnosis.title
        tvDiagnosisBody.text = diagnosis.body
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
        val sig = lastSignal
        if (sig == null) {
            toast("Önce bir ölçüm yap ('Bağlan ve Ölç' veya 'Demo').")
            return
        }
        val room = etRoomName.text?.toString()?.trim().orEmpty()
            .ifEmpty { "Konum ${roomMeasurements.size + 1}" }
        val score = SignalAnalyzer.calculateScore(sig)
        roomMeasurements.add(
            RoomMeasurement(
                roomName = room,
                rsrp = sig.rsrp,
                sinr = sig.sinr,
                rsrq = sig.rsrq,
                band = sig.band,
                score = score
            )
        )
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
        val lines = sorted.mapIndexed { idx, m ->
            val prefix = if (idx == 0) "★ EN İYİ: " else "${idx + 1}. "
            "${prefix}${m.roomName} → Skor: ${m.score}/100 | RSRP: ${m.rsrp ?: "--"} dBm | SINR: ${m.sinr ?: "--"} dB | Bant: B${m.band}"
        }
        tvSpotsList.text = lines.joinToString("\n")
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

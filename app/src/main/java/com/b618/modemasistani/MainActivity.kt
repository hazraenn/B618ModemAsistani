package com.b618.modemasistani

import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.*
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

    private lateinit var tvScoreBadge: TextView
    private lateinit var tvDeviceLine: TextView
    private lateinit var tvRsrp: TextView
    private lateinit var tvRsrpLabel: TextView
    private lateinit var tvSinr: TextView
    private lateinit var tvSinrLabel: TextView
    private lateinit var tvRsrq: TextView
    private lateinit var tvRsrqLabel: TextView
    private lateinit var tvRssi: TextView
    private lateinit var tvCellInfo: TextView

    private lateinit var tvDiagnosisTitle: TextView
    private lateinit var tvDiagnosisBody: TextView
    private lateinit var tvCurrentBandMask: TextView

    private lateinit var etRoomName: TextInputEditText
    private lateinit var btnSaveSpot: MaterialButton
    private lateinit var btnClearSpots: MaterialButton
    private lateinit var tvSpotsList: TextView

    private var hilinkClient: HuaweiHilinkClient? = null
    private var lastSignal: SignalData? = null
    private var autoRefreshJob: Job? = null
    private var isDemoMode: Boolean = false
    private val roomMeasurements = mutableListOf<RoomMeasurement>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bindViews()
        loadSavedPrefs()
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

        tvScoreBadge = findViewById(R.id.tvScoreBadge)
        tvDeviceLine = findViewById(R.id.tvDeviceLine)
        tvRsrp = findViewById(R.id.tvRsrp)
        tvRsrpLabel = findViewById(R.id.tvRsrpLabel)
        tvSinr = findViewById(R.id.tvSinr)
        tvSinrLabel = findViewById(R.id.tvSinrLabel)
        tvRsrq = findViewById(R.id.tvRsrq)
        tvRsrqLabel = findViewById(R.id.tvRsrqLabel)
        tvRssi = findViewById(R.id.tvRssi)
        tvCellInfo = findViewById(R.id.tvCellInfo)

        tvDiagnosisTitle = findViewById(R.id.tvDiagnosisTitle)
        tvDiagnosisBody = findViewById(R.id.tvDiagnosisBody)
        tvCurrentBandMask = findViewById(R.id.tvCurrentBandMask)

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

    private fun setupListeners() {
        btnConnect.setOnClickListener { connectAndMeasure() }
        btnDemo.setOnClickListener { runDemoMeasurement() }
        btnRefresh.setOnClickListener {
            if (isDemoMode) runDemoMeasurement() else refreshSignalOnly()
        }
        btnAutoRefresh.setOnClickListener { toggleAutoRefresh() }

        btnSaveSpot.setOnClickListener { saveCurrentSpot() }
        btnClearSpots.setOnClickListener {
            roomMeasurements.clear()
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
                else "Giriş yapıldı ama veri okunamadı: ${sigRes.exceptionOrNull()?.message}"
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
                tvStatus.text = "Bant kilidi uygulandı: $label ✓ (5 sn içinde yeni değer okunacak)"
                delay(4500)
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
            SignalData(-104, 2, -16, -78, "20", "41822103", "10 MHz", "10 MHz", "4G (LTE)", "80000"),
            SignalData(-93, 10, -12, -69, "3", "41822101", "20 MHz", "20 MHz", "4.5G+ (LTE-A)", "5"),
            SignalData(-84, 18, -9, -62, "1", "41822107", "20 MHz", "20 MHz", "4.5G+ (LTE-A)", "45")
        )
        val picked = scenarios[Random.nextInt(scenarios.size)]
        tvStatus.text = "Demo Modu: Örnek Huawei B618s-22d sinyali gösteriliyor."
        renderSignal(picked)
    }

    private fun renderSignal(data: SignalData) {
        lastSignal = data
        val diagnosis = SignalAnalyzer.diagnose(data)

        tvScoreBadge.text = "Skor: ${diagnosis.score} / 100"
        tvDeviceLine.text = "${data.deviceName} | ${data.networkType} | Aktif Bant: B${data.band}"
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

package com.b618.modemasistani

object SignalAnalyzer {

    fun calculateScore(data: SignalData): Int {
        if (data.rsrp == null && data.sinr == null && data.rsrq == null) return 0
        val rsrpScore = when (val v = data.rsrp) {
            null -> 35
            in -80..0 -> 100
            in -90..-81 -> 85
            in -100..-91 -> 65
            in -110..-101 -> 40
            else -> 15
        }
        val sinrScore = when (val v = data.sinr) {
            null -> 35
            in 20..60 -> 100
            in 13..19 -> 82
            in 5..12 -> 55
            in 0..4 -> 30
            else -> 10
        }
        val rsrqScore = when (val v = data.rsrq) {
            null -> 35
            in -10..0 -> 100
            in -12..-11 -> 80
            in -15..-13 -> 55
            else -> 25
        }
        return ((rsrpScore * 0.40) + (sinrScore * 0.40) + (rsrqScore * 0.20)).toInt().coerceIn(0, 100)
    }

    fun calculateEnodebId(cellId: String): String {
        val id = cellId.trim().toLongOrNull() ?: return "--"
        return (id / 256L).toString()
    }

    fun rsrpLabel(rsrp: Int?): String = when (rsrp) {
        null -> "Okunamadı"
        in -80..0 -> "Mükemmel"
        in -90..-81 -> "İyi"
        in -100..-91 -> "Orta"
        in -110..-101 -> "Zayıf"
        else -> "Çok Zayıf"
    }

    fun sinrLabel(sinr: Int?): String = when (sinr) {
        null -> "Okunamadı"
        in 20..60 -> "Mükemmel"
        in 13..19 -> "İyi"
        in 5..12 -> "Orta"
        in 0..4 -> "Zayıf (Parazitli)"
        else -> "Kötü (Aşırı Gürültü)"
    }

    fun rsrqLabel(rsrq: Int?): String = when (rsrq) {
        null -> "Okunamadı"
        in -10..0 -> "Mükemmel"
        in -12..-11 -> "İyi"
        in -15..-13 -> "Orta (Yoğun)"
        else -> "Zayıf (Çok Yoğun)"
    }

    fun antennaDecision(data: SignalData, history: List<SignalHistoryEntry>): String {
        val rsrps = history.mapNotNull { it.rsrp }.ifEmpty { listOfNotNull(data.rsrp) }
        if (rsrps.isEmpty()) return "Dış anten kararı için en az 1 ölçüm gerekiyor."
        val avgRsrp = rsrps.average()
        return when {
            avgRsrp <= -102.0 -> "Dış Anten Kararı: Ortalama RSRP ${avgRsrp.toInt()} dBm (çok zayıf). 2 adet TS-9 uçlu dış mekan anteni belirgin hız artışı sağlar (SMA alma!)."
            avgRsrp <= -93.0 -> "Dış Anten Kararı: Ortalama RSRP ${avgRsrp.toInt()} dBm. Önce pencere kenarı + bant kilitleme dene; hız hâlâ düşükse 2x TS-9 anten faydalı olur."
            else -> "Dış Anten Kararı: Ortalama RSRP ${avgRsrp.toInt()} dBm (güçlü). Dış antene gerek yok; odak noktan bant seçimi ve 5 GHz Wi-Fi olmalı."
        }
    }

    fun diagnose(data: SignalData, history: List<SignalHistoryEntry> = emptyList()): DiagnosisResult {
        if (data.rsrp == null && data.sinr == null && data.rsrq == null) {
            return DiagnosisResult(
                score = 0,
                title = "Sinyal Verisi Okunamadı",
                body = "Modemden RSRP / SINR verisi alınamadı. Wi-Fi bağlantını ve modem şifreni kontrol edip tekrar 'Bağlan ve Ölç' tuşuna bas.",
                antennaVerdict = antennaDecision(data, history),
                actionLabel = null,
                action = AiAction.None,
                severity = Severity.WARNING
            )
        }

        val score = calculateScore(data)
        val reasons = mutableListOf<String>()
        var severity = Severity.GOOD
        var action: AiAction = AiAction.None
        var actionLabel: String? = null

        val rsrp = data.rsrp
        val sinr = data.sinr
        val rsrq = data.rsrq
        val band = data.band.trim().removePrefix("B").removePrefix("b")

        if (data.networkType.contains("3G")) {
            severity = Severity.CRITICAL
            reasons.add("• Acil: Modem 3G şebekesine düşmüş! Hemen '4G Sabit' moduna almanı öneriyorum.")
            action = AiAction.Lock4gOnly
            actionLabel = "Sadece 4G Moduna Kilitle"
        }

        val recentBands = history.takeLast(8).map { it.band }.filter { it != "--" }.distinct()
        val recentCells = history.takeLast(8).map { it.cellId }.filter { it != "--" }.distinct()
        val bandHopping = recentBands.size >= 2
        val cellHopping = recentCells.size >= 2

        if (bandHopping) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• AI Tespit: Son ölçümlerde modem B${recentBands.joinToString(" ↔ B")} arasında atlama yaptı. Hızın bu yüzden oynuyor.")
            if (action is AiAction.None) {
                action = AiAction.RunAutoOptimize
                actionLabel = "En İyi Bandı Otomatik Bul ve Kilitle"
            }
        }

        if (cellHopping) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• AI Tespit: Modem ${recentCells.size} farklı baz istasyonu hücresine (Cell ID) gidip geliyor.")
        }

        if (band == "20" || band == "8") {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• Karar: Şu an kapsama odaklı ama yavaş/kalabalık B$band bandındasın. Daha hızlı B1+B3 bandına geçmeni öneriyorum.")
            if (action is AiAction.None) {
                action = AiAction.LockBand("B1+B3", listOf(1, 3))
                actionLabel = "B1+B3 Bandını Şimdi Kilitle"
            }
        }

        if (rsrp != null && rsrp < -100) {
            severity = Severity.CRITICAL
            reasons.add("• RSRP çok düşük ($rsrp dBm): Sinyal eve zayıf giriyor. Modemi dışarı bakan pencere kenarına ve yüksekte koy.")
            if (action is AiAction.None) {
                action = AiAction.RunAutoOptimize
                actionLabel = "En İyi Bandı Otomatik Test Et"
            }
        } else if (rsrp != null && rsrp < -90) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• RSRP orta ($rsrp dBm): Modemi cama biraz daha yaklaştırmak hızı artırır.")
        }

        if (sinr != null && sinr < 3) {
            severity = Severity.CRITICAL
            reasons.add("• SINR çok düşük ($sinr dB): Ortamda parazit veya baz istasyonu yükü yüksek. Oto-optimizasyonla temiz bandı bulalım.")
            if (action is AiAction.None) {
                action = AiAction.RunAutoOptimize
                actionLabel = "Temiz Bandı Otomatik Bul"
            }
        } else if (sinr != null && sinr < 13) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• SINR orta ($sinr dB): Modemi birkaç cm/derece çevirip yüksek SINR yakalamaya çalış.")
        }

        if (rsrq != null && rsrq < -14) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• RSRQ düşük ($rsrq dB): Bağlandığın baz istasyonu yoğun. Bağlantıyı yenilemek veya bant değiştirmek fayda sağlar.")
            if (action is AiAction.None) {
                action = AiAction.ReconnectData
                actionLabel = "Bağlantıyı Yenile (Temiz Oturum)"
            }
        }

        if (score >= 78 && !bandHopping && severity == Severity.GOOD) {
            reasons.add("• Mükemmel! Modem sağlıklı çalışıyor ($score/100). Ev içi hız düşükse telefonunu 5 GHz Wi-Fi ağına al.")
        } else if (action is AiAction.None && score < 70) {
            action = AiAction.RunAutoOptimize
            actionLabel = "Otomatik En İyi Bandı Bul"
        }

        val title = when (severity) {
            Severity.GOOD -> "AI Kararı: Bağlantı İyi ($score/100)"
            Severity.WARNING -> "AI Kararı: İyileştirme Fırsatı Var ($score/100)"
            Severity.CRITICAL -> "AI Kararı: Müdahale Öneriliyor ($score/100)"
        }

        return DiagnosisResult(
            score = score,
            title = title,
            body = reasons.joinToString("\n\n"),
            antennaVerdict = antennaDecision(data, history),
            actionLabel = actionLabel,
            action = action,
            severity = severity
        )
    }

    fun formatBandMask(hex: String): String {
        val clean = hex.trim().removePrefix("0x").removePrefix("0X")
        if (clean.isEmpty() || clean == "--") return "--"
        if (clean.equals("7FFFFFFFFFFFFFFF", ignoreCase = true)) return "AUTO (Tüm Bantlar)"
        return try {
            val mask = clean.toLong(16)
            val bands = mutableListOf<String>()
            for (b in listOf(1, 3, 7, 8, 20, 28, 38, 40)) {
                if ((mask and (1L shl (b - 1))) != 0L) bands.add("B$b")
            }
            if (bands.isEmpty()) "0x$clean" else bands.joinToString("+")
        } catch (_: Exception) {
            "0x$clean"
        }
    }

    fun formatRate(bytesPerSec: Long): String {
        val mbps = (bytesPerSec * 8.0) / 1_000_000.0
        return if (mbps >= 0.1) String.format("%.1f Mbps", mbps)
        else String.format("%.0f Kbps", (bytesPerSec * 8.0) / 1_000.0)
    }

    fun formatGb(bytes: Long): String {
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        return String.format("%.2f GB", gb)
    }

    fun formatUptime(sec: Long): String {
        if (sec <= 0L) return "--"
        val h = sec / 3600
        val m = (sec % 3600) / 60
        return "${h}s ${m}dk"
    }

    fun buildShareReport(
        data: SignalData,
        score: Int,
        speed: SpeedTestResult?,
        history: List<SignalHistoryEntry>,
        spots: List<RoomMeasurement>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("=== Huawei B618s-22d Sinyal Raporu ===")
        sb.appendLine("Operatör: ${data.operatorName} | Şebeke: ${data.networkType}")
        sb.appendLine("Cihaz: ${data.deviceName} (FW: ${data.softwareVersion})")
        sb.appendLine("Aktif Bant: B${data.band} (İzinli: ${formatBandMask(data.allowedLteBandHex)})")
        sb.appendLine("Cell ID: ${data.cellId} | eNodeB: ${calculateEnodebId(data.cellId)} | PCI: ${data.pci} | BW: ${data.dlBandwidth}")
        sb.appendLine("RSRP: ${data.rsrp ?: "--"} dBm | SINR: ${data.sinr ?: "--"} dB | RSRQ: ${data.rsrq ?: "--"} dB | RSSI: ${data.rssi ?: "--"} dBm")
        sb.appendLine("AI Skor: $score / 100")
        sb.appendLine("WAN IP: ${data.wanIp} | Bağlı Cihaz: ${data.connectedUsers ?: "--"} | Çalışma: ${formatUptime(data.uptimeSeconds)}")
        sb.appendLine("Veri Kullanımı: İndirme ${formatGb(data.totalDownloadBytes)} / Yükleme ${formatGb(data.totalUploadBytes)}")
        if (speed != null) {
            sb.appendLine("Hız Testi: ${String.format("%.1f", speed.downloadMbps)} Mbps | Ping: ${speed.pingMs} ms | Jitter: ${speed.jitterMs} ms")
        }
        sb.appendLine(antennaDecision(data, history))
        if (spots.isNotEmpty()) {
            sb.appendLine("\n--- Oda Ölçümleri ---")
            spots.sortedByDescending { it.score }.forEachIndexed { i, m ->
                sb.appendLine("${i + 1}. ${m.roomName}: ${m.score}/100 (RSRP ${m.rsrp ?: "--"}, SINR ${m.sinr ?: "--"}, B${m.band})")
            }
        }
        return sb.toString()
    }
}

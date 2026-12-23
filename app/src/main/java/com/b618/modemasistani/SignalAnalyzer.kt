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

    fun diagnose(data: SignalData, history: List<SignalHistoryEntry> = emptyList()): DiagnosisResult {
        if (data.rsrp == null && data.sinr == null && data.rsrq == null) {
            return DiagnosisResult(
                score = 0,
                title = "Sinyal Verisi Okunamadı",
                body = "Modemden RSRP / SINR verisi alınamadı. Wi-Fi bağlantını ve modem şifreni kontrol edip tekrar 'Bağlan ve Ölç' tuşuna bas.",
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

        // Geçmiş analiz: Bant atlaması ve hücre değişimi tespiti
        val recentBands = history.takeLast(8).map { it.band }.filter { it != "--" }.distinct()
        val recentCells = history.takeLast(8).map { it.cellId }.filter { it != "--" }.distinct()
        val bandHopping = recentBands.size >= 2
        val cellHopping = recentCells.size >= 2

        if (bandHopping) {
            severity = Severity.WARNING
            reasons.add("• AI Tespit: Son ölçümlerde modem B${recentBands.joinToString(" ↔ B")} arasında atlama yaptı. Hızının 10–70 Mbps arası oynamasının ana nedeni bu.")
            action = AiAction.RunAutoOptimize
            actionLabel = "En İyi Bandı Otomatik Bul ve Kilitle"
        }

        if (cellHopping) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• AI Tespit: Modem sürekli farklı baz istasyonu hücresine (${recentCells.size} farklı Cell ID) geçiyor.")
        }

        if (band == "20" || band == "8") {
            severity = Severity.WARNING
            reasons.add("• Karar: Şu an kapsama odaklı ama yavaş/kalabalık olan B$band bandındasın. Daha hızlı B1+B3 bandına geçmeni öneriyorum.")
            if (action is AiAction.None) {
                action = AiAction.LockBand("B1+B3", listOf(1, 3))
                actionLabel = "B1+B3 Bandını Şimdi Kilitle"
            }
        }

        if (rsrp != null && rsrp < -100) {
            severity = Severity.CRITICAL
            reasons.add("• RSRP çok düşük ($rsrp dBm): Sinyal eve zayıf giriyor. Modemi mutlaka dışarı bakan pencere kenarına ve yüksekte koy; tüm pencerelerde -100 altıysa 2 adet TS-9 dış anten gerekir.")
            if (action is AiAction.None) {
                action = AiAction.RunAutoOptimize
                actionLabel = "En İyi Bandı Otomatik Test Et"
            }
        } else if (rsrp != null && rsrp < -90) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• RSRP orta seviyede ($rsrp dBm): Modemi cama birkaç metre daha yaklaştırmak hızı artırır.")
        }

        if (sinr != null && sinr < 3) {
            severity = Severity.CRITICAL
            reasons.add("• SINR çok düşük ($sinr dB): Ortamda ciddi parazit veya baz istasyonu yükü var. Önce oto-optimizasyonla temiz bandı bulalım; düzelmezse bağlantıyı yenile.")
            if (action is AiAction.None) {
                action = AiAction.RunAutoOptimize
                actionLabel = "Temiz Bandı Otomatik Bul"
            }
        } else if (sinr != null && sinr < 13) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• SINR orta ($sinr dB): Modemin yerini birkaç cm/derece çevirip yüksek SINR yakalamaya çalış.")
        }

        if (rsrq != null && rsrq < -14) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            reasons.add("• RSRQ düşük ($rsrq dB): Bağlandığın baz istasyonu yoğun. Bağlantıyı yenileyip (yeni IP/oturum) tekrar ölçmek veya bant kilitlemek fayda sağlar.")
            if (action is AiAction.None) {
                action = AiAction.ReconnectData
                actionLabel = "Bağlantıyı Yenile (Temiz Oturum)"
            }
        }

        if (score >= 78 && !bandHopping && severity == Severity.GOOD) {
            reasons.add("• Mükemmel! Modem şu an ideal değerlerle çalışıyor ($score/100). Ev içi cihazlarında hız düşük görünüyorsa 2.4 GHz yerine 5 GHz Wi-Fi ağına bağlı olduğundan emin ol.")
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
        return if (mbps >= 0.1) {
            String.format("%.1f Mbps", mbps)
        } else {
            val kbps = (bytesPerSec * 8.0) / 1_000.0
            String.format("%.0f Kbps", kbps)
        }
    }
}

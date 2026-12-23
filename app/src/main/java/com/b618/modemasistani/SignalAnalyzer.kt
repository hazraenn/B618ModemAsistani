package com.b618.modemasistani

object SignalAnalyzer {

    fun calculateScore(data: SignalData): Int {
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

    fun diagnose(data: SignalData): DiagnosisResult {
        val score = calculateScore(data)
        val tips = mutableListOf<String>()
        var severity = Severity.GOOD

        val rsrp = data.rsrp
        val sinr = data.sinr
        val rsrq = data.rsrq
        val band = data.band.trim()

        if (band == "20" || band == "B20" || band == "8" || band == "B8") {
            severity = Severity.WARNING
            tips.add("• Modem şu an kapsama odaklı ama yavaş/kalabalık olan B$band bandına bağlı. Bu yüzden hızın 10-25 Mbps seviyelerine düşüyor olabilir. Aşağıdaki '4. Tek Tıkla Bant Kilitleme' bölümünden B1, B3 veya B1+B3 dene.")
        }

        if (rsrp != null && rsrp < -100) {
            severity = Severity.CRITICAL
            tips.add("• RSRP çok düşük ($rsrp dBm): Sinyal eve zayıf ulaşıyor. Modemi mutlaka dışarı bakan pencere kenarına ve yüksek bir yere al. Tüm camlarda -100 dBm altındaysa 2 adet TS-9 uçlu dış anten belirgin fark yaratır.")
        } else if (rsrp != null && rsrp < -90) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            tips.add("• RSRP orta seviyede ($rsrp dBm): Modemi birkaç metre daha pencereye yaklaştırmak veya yönünü baz istasyonuna çevirmek hızı artırır.")
        }

        if (sinr != null && sinr < 5) {
            severity = Severity.CRITICAL
            tips.add("• SINR çok düşük ($sinr dB): Ortamda gürültü/parazit yüksek. Hızın aniden 10 Mbps'ye düşüp 70 Mbps'ye çıkmasının ana sebebi budur. Modemi TV, ayna, metal yüzey ve kalın duvarlardan uzaklaştır; farklı bant (B1/B3/B7) kilitle.")
        } else if (sinr != null && sinr < 13) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            tips.add("• SINR orta seviyede ($sinr dB): Sinyal temizliğini artırmak için modem konumunu birkaç cm/derece oynatarak en yüksek SINR değerini yakala.")
        }

        if (rsrq != null && rsrq < -14) {
            if (severity == Severity.GOOD) severity = Severity.WARNING
            tips.add("• RSRQ düşük ($rsrq dB): Bağlandığın baz istasyonunda yoğunluk var. Akşam saatlerinde hız dalgalanması bundan kaynaklanır; farklı bir frekans bandı (ör. B7 veya B1+B3) kilitlemek yardımcı olabilir.")
        }

        if (rsrp != null && rsrp >= -90 && sinr != null && sinr >= 13 && rsrq != null && rsrq >= -12) {
            tips.add("• Sinyal değerlerin gayet sağlıklı! Modeminde donanımsal bir sorun görünmüyor. Ev içi cihazlarında hız düşükse 2.4 GHz yerine 5 GHz Wi-Fi ağına bağlanarak veya Ethernet kablosuyla test et.")
        }

        if (tips.isEmpty()) {
            tips.add("• Tüm değerler okunamadıysa modemin Wi-Fi ağına bağlı olduğundan ve giriş bilgilerinin doğru olduğundan emin ol.")
        }

        val title = when (severity) {
            Severity.GOOD -> "Bağlantı Sağlıklı (Skor: $score/100)"
            Severity.WARNING -> "İyileştirilebilir Dalgalanma Tespit Edildi (Skor: $score/100)"
            Severity.CRITICAL -> "Zayıf Sinyal / Parazit Tespit Edildi (Skor: $score/100)"
        }

        return DiagnosisResult(
            score = score,
            title = title,
            body = tips.joinToString("\n\n"),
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
}

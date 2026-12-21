package com.example.data

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ThemeMode(val labelAr: String) {
    SYSTEM("تلقائي"),
    LIGHT("فاتح"),
    DARK("داكن")
}

enum class MeterFilter(val labelAr: String) {
    ALL("الكل"),
    DUE("عليه رصيد"),
    PAID("مسدّد"),
    NO_READING("بانتظار قراءة")
}

data class AppSettings(
    val businessName: String = "خدمات قراءة الكهرباء",
    val collectorPhone: String = "",
    val defaultRatePerKwh: Double = 0.50,
    val defaultFixedFee: Double = 0.0,
    val currency: String = "ر.س",
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)

data class SubscriberSummary(
    val subscriber: SubscriberEntity,
    val latestReading: MeterReadingEntity?,
    val previousReadingValue: Double?,
    val readingsCount: Int,
    val totalConsumptionKwh: Double,
    val totalBilled: Double,
    val totalPaid: Double
) {
    val balanceDue: Double get() = totalBilled - totalPaid
    val lastConsumptionKwh: Double get() = latestReading?.consumptionKwh ?: 0.0
    val isPaidUp: Boolean get() = readingsCount > 0 && balanceDue <= 0.01
    val hasOutstandingBalance: Boolean get() = balanceDue > 0.01
}

data class DashboardStats(
    val activeSubscribers: Int = 0,
    val totalConsumptionKwh: Double = 0.0,
    val totalBilled: Double = 0.0,
    val totalCollected: Double = 0.0,
    val totalOutstanding: Double = 0.0
)

data class PaymentWithSubscriber(
    val payment: PaymentEntity,
    val subscriberName: String,
    val meterNumber: String
)

data class OcrResult(
    val candidates: List<String>,
    val bestCandidate: String?,
    val rawText: String
)

object FormatUtils {
    private val enSymbols = DecimalFormatSymbols(Locale.US)
    private val moneyFormat = DecimalFormat("#,##0.00", enSymbols)
    private val kwhFormat = DecimalFormat("#,##0.##", enSymbols)
    private val meterFormat = DecimalFormat("0.##", enSymbols)
    private val dateFormat = SimpleDateFormat("dd/MM/yyyy", Locale.US)
    private val dateTimeFormat = SimpleDateFormat("dd/MM/yyyy  HH:mm", Locale.US)
    private val monthFormat = SimpleDateFormat("MM/yyyy", Locale.US)
    private val fileDateFormat = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)

    fun money(amount: Double, currency: String): String {
        val clean = if (kotlin.math.abs(amount) < 0.005) 0.0 else amount
        return "${moneyFormat.format(clean)} $currency"
    }

    fun moneyPlain(amount: Double): String {
        val clean = if (kotlin.math.abs(amount) < 0.005) 0.0 else amount
        return moneyFormat.format(clean)
    }

    fun kwh(value: Double): String = kwhFormat.format(value)

    fun meterDigits(value: Double): String = meterFormat.format(value)

    fun date(millis: Long): String = dateFormat.format(Date(millis))

    fun dateTime(millis: Long): String = dateTimeFormat.format(Date(millis))

    fun monthYear(millis: Long): String = monthFormat.format(Date(millis))

    fun fileTimestamp(): String = fileDateFormat.format(Date())

    /**
     * Normalize Eastern Arabic/Persian numerals and decimal separators so user typing works smoothly.
     */
    fun normalizeNumberInput(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                '٠', '۰' -> sb.append('0')
                '١', '۱' -> sb.append('1')
                '٢', '۲' -> sb.append('2')
                '٣', '۳' -> sb.append('3')
                '٤', '۴' -> sb.append('4')
                '٥', '۵' -> sb.append('5')
                '٦', '۶' -> sb.append('6')
                '٧', '۷' -> sb.append('7')
                '٨', '۸' -> sb.append('8')
                '٩', '۹' -> sb.append('9')
                ',', '٫', '،' -> sb.append('.')
                in '0'..'9', '.' -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun parseDoubleOrNull(input: String): Double? {
        val normalized = normalizeNumberInput(input.trim())
        if (normalized.isEmpty()) return null
        return normalized.toDoubleOrNull()
    }
}

package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.AppSettings
import com.example.data.FormatUtils
import com.example.data.InputMethod
import com.example.data.MeterReadingEntity
import com.example.data.PaymentEntity
import com.example.data.PaymentMethod
import com.example.data.SubscriberEntity
import com.example.data.SubscriberSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfReportGenerator {
    // A4 size at 72 dpi (standard crisp PDF points)
    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 32f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)

    private val TEAL = Color.parseColor("#0B4F4A")
    private val TEAL_SOFT = Color.parseColor("#E6F2F0")
    private val AMBER = Color.parseColor("#F59E0B")
    private val SLATE = Color.parseColor("#1E293B")
    private val MUTED = Color.parseColor("#64748B")
    private val BORDER = Color.parseColor("#CBD5E1")
    private val ROW_ALT = Color.parseColor("#F8FAFC")
    private val EMERALD = Color.parseColor("#047857")
    private val EMERALD_BG = Color.parseColor("#D1FAE5")
    private val CORAL = Color.parseColor("#B91C1C")
    private val CORAL_BG = Color.parseColor("#FEE2E2")

    private fun cairoTypeface(context: Context): Typeface {
        return ResourcesCompat.getFont(context, R.font.cairo) ?: Typeface.DEFAULT
    }

    private fun ensureReportsDir(context: Context): File {
        val dir = File(context.cacheDir, "reports")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    suspend fun generateSubscriberStatement(
        context: Context,
        subscriber: SubscriberEntity,
        readingsAsc: List<MeterReadingEntity>,
        paymentsDesc: List<PaymentEntity>,
        settings: AppSettings,
        includeLatestPhoto: Boolean = true
    ): File = withContext(Dispatchers.IO) {
        val typeface = cairoTypeface(context)
        val document = PdfDocument()
        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var y = 0f

        fun newPage() {
            drawFooter(canvas, typeface, pageNum, settings.businessName)
            document.finishPage(page)
            pageNum++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            y = MARGIN
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > PAGE_HEIGHT - 48f) newPage()
        }

        // Header banner
        y = drawHeaderBanner(
            canvas = canvas,
            typeface = typeface,
            businessName = settings.businessName,
            collectorPhone = settings.collectorPhone,
            reportTitle = "كشف حساب مشترك كهرباء",
            subtitle = "تاريخ الإصدار: ${FormatUtils.date(System.currentTimeMillis())}"
        )
        y += 14f

        // Subscriber info card
        y = drawSubscriberInfoBox(canvas, typeface, subscriber, settings, y)
        y += 12f

        // Financial summary KPI row
        val totalConsumption = readingsAsc.sumOf { it.consumptionKwh }
        val totalBilled = readingsAsc.sumOf { it.totalCost }
        val totalPaid = paymentsDesc.sumOf { it.amount }
        val balanceDue = totalBilled - totalPaid

        y = drawSummaryBand(
            canvas = canvas,
            typeface = typeface,
            yStart = y,
            items = listOf(
                SummaryBox("إجمالي الاستهلاك", "${FormatUtils.kwh(totalConsumption)} ك.و.س", TEAL_SOFT, TEAL),
                SummaryBox("إجمالي الفواتير", FormatUtils.money(totalBilled, settings.currency), ROW_ALT, SLATE),
                SummaryBox("إجمالي المدفوع", FormatUtils.money(totalPaid, settings.currency), EMERALD_BG, EMERALD),
                SummaryBox(
                    if (balanceDue > 0.01) "الرصيد المتبقي" else "الحالة المالية",
                    if (balanceDue > 0.01) FormatUtils.money(balanceDue, settings.currency) else "مسدّد بالكامل",
                    if (balanceDue > 0.01) CORAL_BG else EMERALD_BG,
                    if (balanceDue > 0.01) CORAL else EMERALD
                )
            )
        )
        y += 16f

        // Readings table
        ensureSpace(70f)
        y = drawSectionHeading(canvas, typeface, "سجل القراءات وفارق الاستهلاك (${readingsAsc.size})", y)
        y += 6f

        if (readingsAsc.isEmpty()) {
            y = drawEmptyBox(canvas, typeface, "لا توجد قراءات مسجلة لهذا المشترك حتى الآن.", y)
        } else {
            val cols = listOf(
                TableCol("الإجمالي", 0.16f),
                TableCol("الرسوم", 0.11f),
                TableCol("السعر", 0.10f),
                TableCol("الاستهلاك", 0.14f),
                TableCol("الحالية", 0.14f),
                TableCol("السابقة", 0.13f),
                TableCol("الطريقة", 0.09f),
                TableCol("التاريخ", 0.13f)
            )
            y = drawTableHeader(canvas, typeface, cols, y)
            readingsAsc.forEachIndexed { idx, r ->
                ensureSpace(26f)
                val methodLabel = runCatching { InputMethod.valueOf(r.inputMethod).labelAr }.getOrDefault("يدوي")
                val rowValues = listOf(
                    FormatUtils.moneyPlain(r.totalCost),
                    FormatUtils.moneyPlain(r.fixedFee),
                    FormatUtils.moneyPlain(r.ratePerKwh),
                    FormatUtils.kwh(r.consumptionKwh),
                    FormatUtils.meterDigits(r.readingValue),
                    r.previousReading?.let { FormatUtils.meterDigits(it) } ?: "افتتاحية",
                    methodLabel,
                    FormatUtils.date(r.readingDate)
                )
                y = drawTableRow(canvas, typeface, cols, rowValues, y, idx % 2 == 1, highlightColIndex = 0)
            }
            // Readings totals row
            ensureSpace(26f)
            y = drawTableRow(
                canvas, typeface, cols,
                listOf(
                    FormatUtils.moneyPlain(totalBilled),
                    FormatUtils.moneyPlain(readingsAsc.sumOf { it.fixedFee }),
                    "—",
                    FormatUtils.kwh(totalConsumption),
                    "—", "—", "—", "الإجمالي"
                ),
                y, isAlt = false, isTotal = true, highlightColIndex = 0
            )
        }
        y += 16f

        // Payments table
        ensureSpace(70f)
        y = drawSectionHeading(canvas, typeface, "سجل الدفعات المالية (${paymentsDesc.size})", y)
        y += 6f

        if (paymentsDesc.isEmpty()) {
            y = drawEmptyBox(canvas, typeface, "لا توجد دفعات مسجلة حتى الآن.", y)
        } else {
            val payCols = listOf(
                TableCol("ملاحظات", 0.34f),
                TableCol("طريقة الدفع", 0.20f),
                TableCol("المبلغ (${settings.currency})", 0.24f),
                TableCol("التاريخ", 0.22f)
            )
            y = drawTableHeader(canvas, typeface, payCols, y)
            paymentsDesc.forEachIndexed { idx, p ->
                ensureSpace(26f)
                val methodLabel = runCatching { PaymentMethod.valueOf(p.method).labelAr }.getOrDefault("نقدي")
                y = drawTableRow(
                    canvas, typeface, payCols,
                    listOf(
                        p.notes.ifBlank { p.referenceNote.ifBlank { "—" } },
                        methodLabel,
                        FormatUtils.moneyPlain(p.amount),
                        FormatUtils.date(p.paymentDate)
                    ),
                    y, idx % 2 == 1, highlightColIndex = 2
                )
            }
            ensureSpace(26f)
            y = drawTableRow(
                canvas, typeface, payCols,
                listOf("—", "—", FormatUtils.moneyPlain(totalPaid), "إجمالي المدفوع"),
                y, isAlt = false, isTotal = true, highlightColIndex = 2
            )
        }

        // Optional latest meter photo proof
        val latestPhotoReading = readingsAsc.lastOrNull { !it.photoPath.isNullOrBlank() }
        if (includeLatestPhoto && latestPhotoReading != null) {
            val bitmap = PhotoStorage.loadBitmapFromFile(latestPhotoReading.photoPath, maxSize = 900)
            if (bitmap != null) {
                y += 16f
                ensureSpace(190f)
                y = drawSectionHeading(
                    canvas, typeface,
                    "صورة آخر قراءة موثّقة (${FormatUtils.meterDigits(latestPhotoReading.readingValue)} ك.و.س — ${FormatUtils.date(latestPhotoReading.readingDate)})",
                    y
                )
                y += 8f
                val maxImgW = CONTENT_WIDTH * 0.65f
                val maxImgH = 150f
                val ratio = minOf(maxImgW / bitmap.width, maxImgH / bitmap.height)
                val drawW = bitmap.width * ratio
                val drawH = bitmap.height * ratio
                val left = MARGIN + (CONTENT_WIDTH - drawW) / 2f
                val dst = RectF(left, y, left + drawW, y + drawH)
                val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = BORDER
                    style = Paint.Style.STROKE
                    strokeWidth = 1f
                }
                canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), dst, null)
                canvas.drawRect(dst, framePaint)
                bitmap.recycle()
                y += drawH + 8f
            }
        }

        drawFooter(canvas, typeface, pageNum, settings.businessName)
        document.finishPage(page)

        val safeMeter = subscriber.meterNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val file = File(ensureReportsDir(context), "statement_${safeMeter}_${FormatUtils.fileTimestamp()}.pdf")
        FileOutputStream(file).use { out -> document.writeTo(out) }
        document.close()
        file
    }

    suspend fun generateAllSubscribersReport(
        context: Context,
        summaries: List<SubscriberSummary>,
        settings: AppSettings
    ): File = withContext(Dispatchers.IO) {
        val typeface = cairoTypeface(context)
        val document = PdfDocument()
        var pageNum = 1
        var pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas
        var y = 0f

        fun newPage() {
            drawFooter(canvas, typeface, pageNum, settings.businessName)
            document.finishPage(page)
            pageNum++
            pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create()
            page = document.startPage(pageInfo)
            canvas = page.canvas
            y = MARGIN
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > PAGE_HEIGHT - 48f) newPage()
        }

        y = drawHeaderBanner(
            canvas = canvas,
            typeface = typeface,
            businessName = settings.businessName,
            collectorPhone = settings.collectorPhone,
            reportTitle = "الكشف الإجمالي لجميع المشتركين",
            subtitle = "تاريخ الإصدار: ${FormatUtils.date(System.currentTimeMillis())}   •   عدد العدادات: ${summaries.size}"
        )
        y += 14f

        val totalKwh = summaries.sumOf { it.totalConsumptionKwh }
        val totalBilled = summaries.sumOf { it.totalBilled }
        val totalPaid = summaries.sumOf { it.totalPaid }
        val totalDue = summaries.sumOf { it.balanceDue.coerceAtLeast(0.0) }

        y = drawSummaryBand(
            canvas = canvas,
            typeface = typeface,
            yStart = y,
            items = listOf(
                SummaryBox("إجمالي الاستهلاك", "${FormatUtils.kwh(totalKwh)} ك.و.س", TEAL_SOFT, TEAL),
                SummaryBox("إجمالي الفواتير", FormatUtils.money(totalBilled, settings.currency), ROW_ALT, SLATE),
                SummaryBox("إجمالي المحصّل", FormatUtils.money(totalPaid, settings.currency), EMERALD_BG, EMERALD),
                SummaryBox("المتبقي للتحصيل", FormatUtils.money(totalDue, settings.currency), CORAL_BG, CORAL)
            )
        )
        y += 16f

        y = drawSectionHeading(canvas, typeface, "ملخص حسابات المشتركين والعدادات", y)
        y += 6f

        val cols = listOf(
            TableCol("المتبقي", 0.14f),
            TableCol("المدفوع", 0.13f),
            TableCol("المستحق", 0.13f),
            TableCol("الاستهلاك", 0.13f),
            TableCol("آخر قراءة", 0.13f),
            TableCol("رقم العداد", 0.14f),
            TableCol("اسم المشترك", 0.20f)
        )
        y = drawTableHeader(canvas, typeface, cols, y)

        if (summaries.isEmpty()) {
            y = drawEmptyBox(canvas, typeface, "لا يوجد مشتركون مسجلون بعد.", y)
        } else {
            summaries.forEachIndexed { idx, s ->
                ensureSpace(26f)
                val lastRead = s.latestReading?.let { FormatUtils.meterDigits(it.readingValue) } ?: "—"
                y = drawTableRow(
                    canvas, typeface, cols,
                    listOf(
                        FormatUtils.moneyPlain(s.balanceDue),
                        FormatUtils.moneyPlain(s.totalPaid),
                        FormatUtils.moneyPlain(s.totalBilled),
                        FormatUtils.kwh(s.totalConsumptionKwh),
                        lastRead,
                        s.subscriber.meterNumber,
                        s.subscriber.name
                    ),
                    y, idx % 2 == 1, highlightColIndex = 0
                )
            }
            ensureSpace(26f)
            y = drawTableRow(
                canvas, typeface, cols,
                listOf(
                    FormatUtils.moneyPlain(totalDue),
                    FormatUtils.moneyPlain(totalPaid),
                    FormatUtils.moneyPlain(totalBilled),
                    FormatUtils.kwh(totalKwh),
                    "—", "—", "الإجمالي العام"
                ),
                y, isAlt = false, isTotal = true, highlightColIndex = 0
            )
        }

        drawFooter(canvas, typeface, pageNum, settings.businessName)
        document.finishPage(page)

        val file = File(ensureReportsDir(context), "summary_all_${FormatUtils.fileTimestamp()}.pdf")
        FileOutputStream(file).use { out -> document.writeTo(out) }
        document.close()
        file
    }

    fun sharePdf(context: Context, pdfFile: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(intent, "مشاركة كشف PDF")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun printPdf(context: Context, pdfFile: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback?,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback?.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(pdfFile.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback?.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor?,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback?
            ) {
                if (destination == null) {
                    callback?.onWriteFailed("تعذر فتح وجهة الطباعة")
                    return
                }
                runCatching {
                    FileInputStream(pdfFile).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback?.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                }.onFailure { err ->
                    callback?.onWriteFailed(err.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }

    // ---- Drawing Helpers with Proper Arabic RTL Shaping ----

    private data class SummaryBox(val label: String, val value: String, val bgColor: Int, val textColor: Int)
    private data class TableCol(val title: String, val widthFraction: Float)

    private fun drawHeaderBanner(
        canvas: Canvas,
        typeface: Typeface,
        businessName: String,
        collectorPhone: String,
        reportTitle: String,
        subtitle: String
    ): Float {
        val bannerHeight = 98f
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), bannerHeight, bgPaint)

        // Accent bar
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AMBER }
        canvas.drawRect(0f, bannerHeight - 5f, PAGE_WIDTH.toFloat(), bannerHeight, accentPaint)

        // Right side: business name & phone
        drawRtlText(canvas, businessName, MARGIN, 20f, CONTENT_WIDTH * 0.56f, 17f, Color.WHITE, typeface, bold = true)
        if (collectorPhone.isNotBlank()) {
            drawRtlText(canvas, "هاتف: $collectorPhone", MARGIN, 46f, CONTENT_WIDTH * 0.56f, 10.5f, Color.parseColor("#CCFBF1"), typeface)
        }

        // Left side (still aligned cleanly): report title & date
        drawRtlText(canvas, reportTitle, MARGIN, 22f, CONTENT_WIDTH, 13.5f, AMBER, typeface, bold = true, align = Layout.Alignment.ALIGN_OPPOSITE)
        drawRtlText(canvas, subtitle, MARGIN, 52f, CONTENT_WIDTH, 9.5f, Color.parseColor("#E2E8F0"), typeface, align = Layout.Alignment.ALIGN_OPPOSITE)
        drawRtlText(canvas, "تم الإنشاء محلياً عبر تطبيق قارئ العداد", MARGIN, 68f, CONTENT_WIDTH, 8.5f, Color.parseColor("#99F6E4"), typeface, align = Layout.Alignment.ALIGN_OPPOSITE)

        return bannerHeight
    }

    private fun drawSubscriberInfoBox(
        canvas: Canvas,
        typeface: Typeface,
        subscriber: SubscriberEntity,
        settings: AppSettings,
        yStart: Float
    ): Float {
        val boxH = 66f
        val rect = RectF(MARGIN, yStart, PAGE_WIDTH - MARGIN, yStart + boxH)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(rect, 8f, 8f, fill)
        canvas.drawRoundRect(rect, 8f, 8f, stroke)

        val rate = subscriber.customRatePerKwh ?: settings.defaultRatePerKwh
        val fee = subscriber.customFixedFee ?: settings.defaultFixedFee

        val pad = 12f
        val innerW = CONTENT_WIDTH - (pad * 2)
        drawRtlText(canvas, "المشترك: ${subscriber.name}", MARGIN + pad, yStart + 9f, innerW, 12.5f, SLATE, typeface, bold = true)
        drawRtlText(canvas, "رقم العداد: ${subscriber.meterNumber}", MARGIN + pad, yStart + 10f, innerW, 11f, TEAL, typeface, bold = true, align = Layout.Alignment.ALIGN_OPPOSITE)

        val contactLine = buildString {
            if (subscriber.phone.isNotBlank()) append("الهاتف: ${subscriber.phone}")
            if (subscriber.address.isNotBlank()) {
                if (isNotEmpty()) append("   •   ")
                append("الموقع: ${subscriber.address}")
            }
            if (isEmpty()) append("بيانات التواصل غير مسجلة")
        }
        drawRtlText(canvas, contactLine, MARGIN + pad, yStart + 38f, innerW, 9.5f, MUTED, typeface)
        drawRtlText(
            canvas,
            "التسعيرة: ${FormatUtils.moneyPlain(rate)} ${settings.currency}/ك.و.س   •   الرسوم الثابتة: ${FormatUtils.money(fee, settings.currency)}",
            MARGIN + pad, yStart + 38f, innerW, 9.5f, MUTED, typeface, align = Layout.Alignment.ALIGN_OPPOSITE
        )
        return yStart + boxH
    }

    private fun drawSummaryBand(
        canvas: Canvas,
        typeface: Typeface,
        yStart: Float,
        items: List<SummaryBox>
    ): Float {
        val gap = 8f
        val boxW = (CONTENT_WIDTH - gap * (items.size - 1)) / items.size
        val boxH = 54f
        // Draw RTL order (first item on right)
        items.forEachIndexed { idx, item ->
            val left = (PAGE_WIDTH - MARGIN) - boxW - (idx * (boxW + gap))
            val rect = RectF(left, yStart, left + boxW, yStart + boxH)
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = item.bgColor }
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BORDER
                style = Paint.Style.STROKE
                strokeWidth = 0.6f
            }
            canvas.drawRoundRect(rect, 7f, 7f, bg)
            canvas.drawRoundRect(rect, 7f, 7f, stroke)
            drawRtlText(canvas, item.label, left + 6f, yStart + 8f, boxW - 12f, 8.8f, MUTED, typeface, align = Layout.Alignment.ALIGN_CENTER)
            drawRtlText(canvas, item.value, left + 6f, yStart + 25f, boxW - 12f, 11.2f, item.textColor, typeface, bold = true, align = Layout.Alignment.ALIGN_CENTER)
        }
        return yStart + boxH
    }

    private fun drawSectionHeading(canvas: Canvas, typeface: Typeface, title: String, y: Float): Float {
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AMBER }
        canvas.drawRoundRect(RectF(PAGE_WIDTH - MARGIN - 4f, y + 3f, PAGE_WIDTH - MARGIN, y + 19f), 2f, 2f, barPaint)
        drawRtlText(canvas, title, MARGIN, y, CONTENT_WIDTH - 10f, 11.5f, TEAL, typeface, bold = true)
        return y + 22f
    }

    private fun drawTableHeader(canvas: Canvas, typeface: Typeface, cols: List<TableCol>, y: Float): Float {
        val rowH = 26f
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL }
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, bg)
        var x = MARGIN
        cols.forEach { col ->
            val w = CONTENT_WIDTH * col.widthFraction
            drawRtlText(canvas, col.title, x + 2f, y + 6f, w - 4f, 8.4f, Color.WHITE, typeface, bold = true, align = Layout.Alignment.ALIGN_CENTER)
            x += w
        }
        return y + rowH
    }

    private fun drawTableRow(
        canvas: Canvas,
        typeface: Typeface,
        cols: List<TableCol>,
        values: List<String>,
        y: Float,
        isAlt: Boolean,
        isTotal: Boolean = false,
        highlightColIndex: Int = -1
    ): Float {
        val rowH = 24f
        val bgColor = when {
            isTotal -> TEAL_SOFT
            isAlt -> ROW_ALT
            else -> Color.WHITE
        }
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bgColor }
        canvas.drawRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowH, bg)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        canvas.drawLine(MARGIN, y + rowH, PAGE_WIDTH - MARGIN, y + rowH, border)

        var x = MARGIN
        cols.forEachIndexed { idx, col ->
            val w = CONTENT_WIDTH * col.widthFraction
            val txt = values.getOrElse(idx) { "" }
            val color = if (isTotal || idx == highlightColIndex) TEAL else SLATE
            drawRtlText(
                canvas, txt, x + 2f, y + 5f, w - 4f,
                if (isTotal) 8.4f else 8.2f,
                color, typeface,
                bold = isTotal || idx == highlightColIndex,
                align = Layout.Alignment.ALIGN_CENTER
            )
            x += w
        }
        return y + rowH
    }

    private fun drawEmptyBox(canvas: Canvas, typeface: Typeface, message: String, y: Float): Float {
        val h = 34f
        val rect = RectF(MARGIN, y, PAGE_WIDTH - MARGIN, y + h)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ROW_ALT }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        canvas.drawRoundRect(rect, 6f, 6f, bg)
        canvas.drawRoundRect(rect, 6f, 6f, border)
        drawRtlText(canvas, message, MARGIN + 8f, y + 9f, CONTENT_WIDTH - 16f, 9.5f, MUTED, typeface, align = Layout.Alignment.ALIGN_CENTER)
        return y + h
    }

    private fun drawFooter(canvas: Canvas, typeface: Typeface, pageNum: Int, businessName: String) {
        val lineY = PAGE_HEIGHT - 32f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER
            strokeWidth = 0.7f
        }
        canvas.drawLine(MARGIN, lineY, PAGE_WIDTH - MARGIN, lineY, linePaint)
        drawRtlText(canvas, "$businessName  —  كشف رسمي صادر بدون إنترنت", MARGIN, lineY + 6f, CONTENT_WIDTH, 8.2f, MUTED, typeface)
        drawRtlText(canvas, "صفحة $pageNum", MARGIN, lineY + 6f, CONTENT_WIDTH, 8.2f, MUTED, typeface, align = Layout.Alignment.ALIGN_OPPOSITE)
    }

    private fun drawRtlText(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        width: Float,
        textSizeSp: Float,
        color: Int,
        typeface: Typeface,
        bold: Boolean = false,
        align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ) {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            this.textSize = textSizeSp
            this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
        }
        val safeWidth = width.toInt().coerceAtLeast(10)
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(align)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setMaxLines(2)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}

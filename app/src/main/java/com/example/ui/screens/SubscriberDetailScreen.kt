package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AppSettings
import com.example.data.FormatUtils
import com.example.data.InputMethod
import com.example.data.MeterReadingEntity
import com.example.data.PaymentEntity
import com.example.data.PaymentMethod
import com.example.data.SubscriberEntity
import com.example.data.SubscriberSummary
import com.example.ui.components.AddEditSubscriberSheet
import com.example.ui.components.AddPaymentSheet
import com.example.ui.components.ConfirmDeleteDialog
import com.example.ui.components.ConsumptionBarChart
import com.example.ui.components.FullScreenPhotoDialog
import com.example.ui.components.ManualReadingSheet
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.CoralDue
import com.example.ui.theme.CoralDueTextDark
import com.example.ui.theme.EmeraldPaid
import com.example.ui.theme.EmeraldPaidDark
import com.example.ui.theme.MeterNumberStyle
import com.example.ui.theme.NumericAmountStyle
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriberDetailScreen(
    subscriber: SubscriberEntity,
    readingsDesc: List<MeterReadingEntity>,
    paymentsDesc: List<PaymentEntity>,
    settings: AppSettings,
    isExportingPdf: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onOpenCameraScan: () -> Unit,
    onUpdateSubscriber: (name: String, meter: String, phone: String, address: String, rate: Double?, fee: Double?, notes: String) -> Unit,
    onDeleteSubscriber: () -> Unit,
    onAddManualReading: (value: Double, rate: Double, fee: Double, date: Long, notes: String) -> Unit,
    onUpdateReading: (MeterReadingEntity) -> Unit,
    onDeleteReading: (MeterReadingEntity) -> Unit,
    onSavePayment: (id: Long, amount: Double, date: Long, method: PaymentMethod, ref: String, notes: String) -> Unit,
    onDeletePayment: (PaymentEntity) -> Unit,
    onExportPdf: (printImmediately: Boolean) -> Unit
) {
    BackHandler { onBack() }

    val isDark = isSystemInDarkTheme()
    val totalConsumption = remember(readingsDesc) { readingsDesc.sumOf { it.consumptionKwh } }
    val totalBilled = remember(readingsDesc) { readingsDesc.sumOf { it.totalCost } }
    val totalPaid = remember(paymentsDesc) { paymentsDesc.sumOf { it.amount } }
    val balanceDue = totalBilled - totalPaid
    val latestReading = readingsDesc.firstOrNull()

    val summary = remember(subscriber, readingsDesc, paymentsDesc) {
        SubscriberSummary(
            subscriber = subscriber,
            latestReading = latestReading,
            previousReadingValue = latestReading?.previousReading,
            readingsCount = readingsDesc.size,
            totalConsumptionKwh = totalConsumption,
            totalBilled = totalBilled,
            totalPaid = totalPaid
        )
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    var showEditSubSheet by remember { mutableStateOf(false) }
    var showDeleteSubDialog by remember { mutableStateOf(false) }
    var showManualReadingSheet by remember { mutableStateOf(false) }
    var editingReading by remember { mutableStateOf<MeterReadingEntity?>(null) }
    var deletingReading by remember { mutableStateOf<MeterReadingEntity?>(null) }
    var showPaymentSheet by remember { mutableStateOf(false) }
    var editingPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var deletingPayment by remember { mutableStateOf<PaymentEntity?>(null) }
    var previewPhotoReading by remember { mutableStateOf<MeterReadingEntity?>(null) }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = subscriber.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "عداد: ${subscriber.meterNumber}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = MeterNumberStyle.fontFamily,
                                fontFeatureSettings = "tnum"
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onExportPdf(false) },
                        enabled = !isExportingPdf,
                        modifier = Modifier.testTag("detail_share_pdf_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_share))
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = "خيارات")
                        }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("طباعة كشف PDF") },
                                leadingIcon = { Icon(Icons.Rounded.Print, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    onExportPdf(true)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("تعديل بيانات المشترك") },
                                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showEditSubSheet = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("حذف المشترك", color = MaterialTheme.colorScheme.error) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                                },
                                onClick = {
                                    showMenu = false
                                    showDeleteSubDialog = true
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Financial summary header card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            FinancialMetric(
                                label = "إجمالي الفواتير",
                                value = FormatUtils.money(totalBilled, settings.currency),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            FinancialMetric(
                                label = "المدفوع",
                                value = FormatUtils.money(totalPaid, settings.currency),
                                color = if (isDark) EmeraldPaid else EmeraldPaidDark,
                                modifier = Modifier.weight(1f)
                            )
                            FinancialMetric(
                                label = if (balanceDue > 0.01) "المتبقي" else "الحالة",
                                value = if (balanceDue > 0.01) FormatUtils.money(balanceDue, settings.currency) else "مسدّد",
                                color = if (balanceDue > 0.01) {
                                    if (isDark) CoralDueTextDark else CoralDue
                                } else {
                                    if (isDark) EmeraldPaid else EmeraldPaidDark
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (subscriber.phone.isNotBlank() || subscriber.address.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (subscriber.phone.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.Phone, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(subscriber.phone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                                if (subscriber.address.isNotBlank()) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(subscriber.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }

                        val activeRate = subscriber.customRatePerKwh ?: settings.defaultRatePerKwh
                        val activeFee = subscriber.customFixedFee ?: settings.defaultFixedFee
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "التسعيرة: ${FormatUtils.moneyPlain(activeRate)} ${settings.currency}/ك.و.س • رسوم ثابتة: ${FormatUtils.money(activeFee, settings.currency)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Primary action buttons
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onOpenCameraScan,
                            modifier = Modifier
                                .weight(1.2f)
                                .heightIn(min = 50.dp)
                                .testTag("detail_camera_scan_btn")
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("قراءة بالكاميرا", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showManualReadingSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 50.dp)
                                .testTag("detail_manual_reading_btn")
                        ) {
                            Icon(Icons.Rounded.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("إدخال يدوي")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showPaymentSheet = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_add_payment_btn")
                        ) {
                            Icon(Icons.Rounded.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تسجيل دفعة")
                        }
                        OutlinedButton(
                            onClick = { onExportPdf(false) },
                            enabled = !isExportingPdf,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("detail_export_pdf_btn")
                        ) {
                            Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isExportingPdf) "جاري الإنشاء..." else "كشف PDF")
                        }
                    }
                }
            }

            if (readingsDesc.count { it.previousReading != null } >= 1) {
                item {
                    ConsumptionBarChart(readingsDesc = readingsDesc)
                }
            }

            // Segmented Tabs
            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("القراءات (${readingsDesc.size})")
                    }
                    SegmentedButton(
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text("الدفعات (${paymentsDesc.size})")
                    }
                }
            }

            if (selectedTab == 0) {
                if (readingsDesc.isEmpty()) {
                    item {
                        EmptyListNotice(
                            icon = Icons.Rounded.ElectricMeter,
                            text = "لا توجد قراءات مسجلة بعد. اضغط على «قراءة بالكاميرا» أو «إدخال يدوي» لتسجيل القراءة الافتتاحية."
                        )
                    }
                } else {
                    items(readingsDesc, key = { "r_${it.id}" }) { reading ->
                        ReadingHistoryCard(
                            reading = reading,
                            currency = settings.currency,
                            onPhotoClick = { previewPhotoReading = reading },
                            onEditClick = { editingReading = reading },
                            onDeleteClick = { deletingReading = reading }
                        )
                    }
                }
            } else {
                if (paymentsDesc.isEmpty()) {
                    item {
                        EmptyListNotice(
                            icon = Icons.Rounded.Payments,
                            text = "لم يتم تسجيل أي دفعات مالية لهذا المشترك حتى الآن."
                        )
                    }
                } else {
                    items(paymentsDesc, key = { "p_${it.id}" }) { payment ->
                        PaymentHistoryCard(
                            payment = payment,
                            currency = settings.currency,
                            onEditClick = { editingPayment = payment },
                            onDeleteClick = { deletingPayment = payment }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(36.dp)) }
        }
    }

    if (showEditSubSheet) {
        AddEditSubscriberSheet(
            existing = subscriber,
            settings = settings,
            onDismiss = { showEditSubSheet = false },
            onSave = { name, meter, phone, address, rate, fee, notes ->
                onUpdateSubscriber(name, meter, phone, address, rate, fee, notes)
                showEditSubSheet = false
            }
        )
    }

    if (showDeleteSubDialog) {
        ConfirmDeleteDialog(
            title = "حذف المشترك",
            message = "هل أنت متأكد من حذف «${subscriber.name}» وجميع قراءاته وصوره ودفعاته نهائياً؟",
            onConfirm = {
                showDeleteSubDialog = false
                onDeleteSubscriber()
            },
            onDismiss = { showDeleteSubDialog = false }
        )
    }

    if (showManualReadingSheet) {
        ManualReadingSheet(
            subscriber = subscriber,
            previousReading = latestReading?.readingValue,
            settings = settings,
            onSwitchToCamera = {
                showManualReadingSheet = false
                onOpenCameraScan()
            },
            onDismiss = { showManualReadingSheet = false },
            onSave = { value, rate, fee, date, notes ->
                onAddManualReading(value, rate, fee, date, notes)
                showManualReadingSheet = false
            }
        )
    }

    editingReading?.let { target ->
        ManualReadingSheet(
            subscriber = subscriber,
            previousReading = target.previousReading,
            settings = settings,
            existingReading = target,
            onDismiss = { editingReading = null },
            onSave = { value, rate, fee, date, notes ->
                onUpdateReading(
                    target.copy(
                        readingValue = value,
                        ratePerKwh = rate,
                        fixedFee = fee,
                        readingDate = date,
                        notes = notes.trim()
                    )
                )
                editingReading = null
            }
        )
    }

    deletingReading?.let { target ->
        ConfirmDeleteDialog(
            title = "حذف القراءة",
            message = "سيتم حذف قراءة ${FormatUtils.meterDigits(target.readingValue)} وصورتها وإعادة احتساب الفارق للقراءات الأخرى تلقائياً.",
            onConfirm = {
                onDeleteReading(target)
                deletingReading = null
            },
            onDismiss = { deletingReading = null }
        )
    }

    if (showPaymentSheet) {
        AddPaymentSheet(
            subscribers = listOf(summary),
            fixedSubscriber = summary,
            currency = settings.currency,
            onDismiss = { showPaymentSheet = false },
            onSave = { _, amount, date, method, ref, notes ->
                onSavePayment(0L, amount, date, method, ref, notes)
                showPaymentSheet = false
            }
        )
    }

    editingPayment?.let { target ->
        AddPaymentSheet(
            subscribers = listOf(summary),
            fixedSubscriber = summary,
            currency = settings.currency,
            existingPayment = target,
            onDismiss = { editingPayment = null },
            onSave = { _, amount, date, method, ref, notes ->
                onSavePayment(target.id, amount, date, method, ref, notes)
                editingPayment = null
            }
        )
    }

    deletingPayment?.let { target ->
        ConfirmDeleteDialog(
            title = "حذف الدفعة",
            message = "هل تريد حذف دفعة بقيمة ${FormatUtils.money(target.amount, settings.currency)}؟",
            onConfirm = {
                onDeletePayment(target)
                deletingPayment = null
            },
            onDismiss = { deletingPayment = null }
        )
    }

    previewPhotoReading?.let { target ->
        target.photoPath?.let { path ->
            FullScreenPhotoDialog(
                photoPath = path,
                readingLabel = "${FormatUtils.meterDigits(target.readingValue)} ك.و.س",
                dateLabel = FormatUtils.dateTime(target.readingDate),
                onDismiss = { previewPhotoReading = null }
            )
        }
    }
}

@Composable
private fun FinancialMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            style = NumericAmountStyle.copy(fontSize = MaterialTheme.typography.titleSmall.fontSize),
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ReadingHistoryCard(
    reading: MeterReadingEntity,
    currency: String,
    onPhotoClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val methodLabel = remember(reading.inputMethod) {
        runCatching { InputMethod.valueOf(reading.inputMethod).labelAr }.getOrDefault("يدوي")
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!reading.photoPath.isNullOrBlank()) {
                    AsyncImage(
                        model = File(reading.photoPath),
                        contentDescription = stringResource(R.string.cd_meter_photo),
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(62.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onPhotoClick)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = FormatUtils.meterDigits(reading.readingValue),
                            style = MeterNumberStyle,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = methodLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = FormatUtils.date(reading.readingDate) +
                            (reading.previousReading?.let { " • السابقة: ${FormatUtils.meterDigits(it)}" } ?: " • قراءة افتتاحية"),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row {
                    IconButton(onClick = onEditClick) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = stringResource(R.string.action_edit),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDeleteClick) {
                        Icon(
                            imageVector = Icons.Rounded.Delete,
                            contentDescription = stringResource(R.string.action_delete),
                            modifier = Modifier.size(20.dp),
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (reading.previousReading != null || reading.fixedFee > 0.0) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Bolt, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(16.dp))
                        Text(
                            text = if (reading.previousReading != null) {
                                "الفارق: ${FormatUtils.kwh(reading.consumptionKwh)} ك.و.س"
                            } else {
                                "رسوم افتتاحية"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = FormatUtils.money(reading.totalCost, currency),
                        style = NumericAmountStyle,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (reading.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = reading.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PaymentHistoryCard(
    payment: PaymentEntity,
    currency: String,
    onEditClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val isDark = isSystemInDarkTheme()
    val methodLabel = remember(payment.method) {
        runCatching { PaymentMethod.valueOf(payment.method).labelAr }.getOrDefault("نقدي")
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = FormatUtils.money(payment.amount, currency),
                    style = NumericAmountStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (isDark) EmeraldPaid else EmeraldPaidDark
                )
                Text(
                    text = "${FormatUtils.date(payment.paymentDate)} • $methodLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (payment.referenceNote.isNotBlank() || payment.notes.isNotBlank()) {
                    Text(
                        text = listOf(payment.referenceNote, payment.notes).filter { it.isNotBlank() }.joinToString(" - "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            IconButton(onClick = onEditClick) {
                Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_edit), modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onDeleteClick) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.action_delete),
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyListNotice(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(36.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

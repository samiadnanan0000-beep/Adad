package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ElectricMeter
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AppSettings
import com.example.data.FormatUtils
import com.example.data.MeterReadingEntity
import com.example.data.PaymentEntity
import com.example.data.PaymentMethod
import com.example.data.SubscriberEntity
import com.example.data.SubscriberSummary
import com.example.ui.theme.MeterNumberStyle
import com.example.ui.theme.NumericAmountStyle
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditSubscriberSheet(
    existing: SubscriberEntity? = null,
    settings: AppSettings,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        meterNumber: String,
        phone: String,
        address: String,
        customRate: Double?,
        customFee: Double?,
        notes: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var meterNumber by remember { mutableStateOf(existing?.meterNumber ?: "") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var address by remember { mutableStateOf(existing?.address ?: "") }
    var customRate by remember { mutableStateOf(existing?.customRatePerKwh?.let { FormatUtils.meterDigits(it) } ?: "") }
    var customFee by remember { mutableStateOf(existing?.customFixedFee?.let { FormatUtils.meterDigits(it) } ?: "") }
    var notes by remember { mutableStateOf(existing?.notes ?: "") }
    var nameError by remember { mutableStateOf(false) }
    var meterError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existing == null) "إضافة مشترك وعدّاد جديد" else "تعديل بيانات المشترك",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    nameError = false
                },
                label = { Text("اسم المشترك *") },
                isError = nameError,
                supportingText = if (nameError) ({ Text("يرجى إدخال اسم المشترك") }) else null,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("subscriber_name_input")
            )

            OutlinedTextField(
                value = meterNumber,
                onValueChange = {
                    meterNumber = it
                    meterError = false
                },
                label = { Text("رقم العداد *") },
                isError = meterError,
                supportingText = if (meterError) ({ Text("يرجى إدخال رقم العداد") }) else null,
                singleLine = true,
                textStyle = MeterNumberStyle.copy(fontSize = MaterialTheme.typography.bodyLarge.fontSize),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("meter_number_input")
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("رقم الهاتف") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("الشقة / الموقع") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Text(
                text = "تسعيرة مخصصة (اتركها فارغة لاستخدام الافتراضية)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = customRate,
                    onValueChange = { customRate = FormatUtils.normalizeNumberInput(it) },
                    label = { Text("سعر ك.و.س (${settings.currency})") },
                    placeholder = { Text(FormatUtils.moneyPlain(settings.defaultRatePerKwh)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = customFee,
                    onValueChange = { customFee = FormatUtils.normalizeNumberInput(it) },
                    label = { Text("رسوم ثابتة") },
                    placeholder = { Text(FormatUtils.moneyPlain(settings.defaultFixedFee)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات (اختياري)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("إلغاء")
                }
                Button(
                    onClick = {
                        val validName = name.trim().isNotEmpty()
                        val validMeter = meterNumber.trim().isNotEmpty()
                        nameError = !validName
                        meterError = !validMeter
                        if (validName && validMeter) {
                            onSave(
                                name,
                                meterNumber,
                                phone,
                                address,
                                FormatUtils.parseDoubleOrNull(customRate),
                                FormatUtils.parseDoubleOrNull(customFee),
                                notes
                            )
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 50.dp)
                        .testTag("save_subscriber_button")
                ) {
                    Text("حفظ المشترك", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManualReadingSheet(
    subscriber: SubscriberEntity,
    previousReading: Double?,
    settings: AppSettings,
    existingReading: MeterReadingEntity? = null,
    onSwitchToCamera: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (readingValue: Double, rate: Double, fixedFee: Double, dateMillis: Long, notes: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val effectivePrev = if (existingReading != null) existingReading.previousReading else previousReading
    val defaultRate = existingReading?.ratePerKwh ?: subscriber.customRatePerKwh ?: settings.defaultRatePerKwh
    val defaultFee = existingReading?.fixedFee
        ?: if (effectivePrev == null) 0.0 else (subscriber.customFixedFee ?: settings.defaultFixedFee)

    var readingText by remember { mutableStateOf(existingReading?.let { FormatUtils.meterDigits(it.readingValue) } ?: "") }
    var rateText by remember { mutableStateOf(FormatUtils.meterDigits(defaultRate)) }
    var feeText by remember { mutableStateOf(if (defaultFee == 0.0) "" else FormatUtils.meterDigits(defaultFee)) }
    var notes by remember { mutableStateOf(existingReading?.notes ?: "") }
    var selectedDate by remember { mutableLongStateOf(existingReading?.readingDate ?: System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var inputError by remember { mutableStateOf(false) }

    val parsedReading = FormatUtils.parseDoubleOrNull(readingText)
    val parsedRate = FormatUtils.parseDoubleOrNull(rateText) ?: defaultRate
    val parsedFee = FormatUtils.parseDoubleOrNull(feeText) ?: 0.0
    val diff = if (parsedReading != null && effectivePrev != null) parsedReading - effectivePrev else 0.0
    val isLowerThanPrev = parsedReading != null && effectivePrev != null && parsedReading < effectivePrev
    val estimatedCost = if (effectivePrev == null) parsedFee else (max(0.0, diff) * parsedRate + parsedFee)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (existingReading == null) "تسجيل قراءة جديدة" else "تعديل القراءة",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${subscriber.name} • عداد ${subscriber.meterNumber}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (onSwitchToCamera != null && existingReading == null) {
                    OutlinedButton(
                        onClick = onSwitchToCamera,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("بالكاميرا")
                    }
                }
            }

            if (effectivePrev != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("القراءة السابقة:", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            text = "${FormatUtils.meterDigits(effectivePrev)} ك.و.س",
                            style = MeterNumberStyle.copy(fontSize = MaterialTheme.typography.titleMedium.fontSize),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "هذه أول قراءة (افتتاحية) للعداد، وسيتم حساب الاستهلاك بدءاً من القراءة القادمة.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            OutlinedTextField(
                value = readingText,
                onValueChange = {
                    readingText = FormatUtils.normalizeNumberInput(it)
                    inputError = false
                },
                label = { Text("رقم القراءة الحالية (ك.و.س) *") },
                isError = inputError,
                supportingText = if (inputError) ({ Text("يرجى إدخال رقم قراءة صحيح") }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                textStyle = MeterNumberStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("manual_reading_input")
            )

            if (isLowerThanPrev) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "تنبيه: القراءة المدخلة أقل من القراءة السابقة. تأكد من الرقم قبل الحفظ.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = FormatUtils.normalizeNumberInput(it) },
                    label = { Text("سعر الكيلوواط (${settings.currency})") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = feeText,
                    onValueChange = { feeText = FormatUtils.normalizeNumberInput(it) },
                    label = { Text("رسوم اختيارية") },
                    placeholder = { Text("0") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            // Live calculation preview
            if (parsedReading != null) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("فارق الاستهلاك", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = if (effectivePrev == null) "افتتاحية" else "${FormatUtils.kwh(max(0.0, diff))} ك.و.س",
                                style = NumericAmountStyle,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("إجمالي الفاتورة", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = FormatUtils.money(estimatedCost, settings.currency),
                                style = NumericAmountStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("التاريخ: ${FormatUtils.date(selectedDate)}")
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات (اختياري)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("إلغاء")
                }
                Button(
                    onClick = {
                        if (parsedReading == null || parsedReading < 0.0) {
                            inputError = true
                        } else {
                            onSave(parsedReading, parsedRate, parsedFee, selectedDate, notes)
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 50.dp)
                        .testTag("save_reading_button")
                ) {
                    Text("حفظ القراءة", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showDatePicker) {
        DatePickerModal(
            initialMillis = selectedDate,
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddPaymentSheet(
    subscribers: List<SubscriberSummary>,
    fixedSubscriber: SubscriberSummary? = null,
    currency: String,
    existingPayment: PaymentEntity? = null,
    onDismiss: () -> Unit,
    onSave: (subscriberId: Long, amount: Double, dateMillis: Long, method: PaymentMethod, ref: String, notes: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedSubId by remember {
        mutableStateOf(
            existingPayment?.subscriberId
                ?: fixedSubscriber?.subscriber?.id
                ?: subscribers.firstOrNull()?.subscriber?.id
                ?: 0L
        )
    }
    val selectedSummary = fixedSubscriber ?: subscribers.find { it.subscriber.id == selectedSubId }
    var amountText by remember {
        mutableStateOf(
            existingPayment?.let { FormatUtils.meterDigits(it.amount) }
                ?: selectedSummary?.balanceDue?.takeIf { it > 0.01 }?.let { FormatUtils.meterDigits(Math.round(it * 100.0) / 100.0) }
                ?: ""
        )
    }
    var selectedMethod by remember {
        mutableStateOf(
            existingPayment?.let { runCatching { PaymentMethod.valueOf(it.method) }.getOrDefault(PaymentMethod.CASH) }
                ?: PaymentMethod.CASH
        )
    }
    var selectedDate by remember { mutableLongStateOf(existingPayment?.paymentDate ?: System.currentTimeMillis()) }
    var refNote by remember { mutableStateOf(existingPayment?.referenceNote ?: "") }
    var notes by remember { mutableStateOf(existingPayment?.notes ?: "") }
    var showDatePicker by remember { mutableStateOf(false) }
    var showSubPicker by remember { mutableStateOf(false) }
    var amountError by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (existingPayment == null) "تسجيل دفعة مالية" else "تعديل الدفعة",
                style = MaterialTheme.typography.titleLarge
            )

            if (fixedSubscriber == null && existingPayment == null) {
                OutlinedButton(
                    onClick = { showSubPicker = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                ) {
                    Icon(Icons.Rounded.ElectricMeter, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = selectedSummary?.let { "${it.subscriber.name} (${it.subscriber.meterNumber})" }
                            ?: "اختر المشترك"
                    )
                }
            } else if (selectedSummary != null) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(selectedSummary.subscriber.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "المتبقي: ${FormatUtils.money(selectedSummary.balanceDue.coerceAtLeast(0.0), currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = FormatUtils.normalizeNumberInput(it)
                    amountError = false
                },
                label = { Text("المبلغ المدفوع ($currency) *") },
                isError = amountError,
                supportingText = if (amountError) ({ Text("يرجى إدخال مبلغ صحيح أكبر من صفر") }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                textStyle = MeterNumberStyle,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("payment_amount_input")
            )

            Text(
                text = "طريقة الدفع",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PaymentMethod.entries.forEach { method ->
                    FilterChip(
                        selected = selectedMethod == method,
                        onClick = { selectedMethod = method },
                        label = { Text(method.labelAr) },
                        modifier = Modifier.heightIn(min = 48.dp)
                    )
                }
            }

            OutlinedButton(
                onClick = { showDatePicker = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("تاريخ الدفعة: ${FormatUtils.date(selectedDate)}")
            }

            OutlinedTextField(
                value = refNote,
                onValueChange = { refNote = it },
                label = { Text("رقم الإيصال / المرجع (اختياري)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("ملاحظات (اختياري)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 50.dp)
                ) {
                    Text("إلغاء")
                }
                Button(
                    onClick = {
                        val parsed = FormatUtils.parseDoubleOrNull(amountText)
                        if (parsed == null || parsed <= 0.0 || selectedSubId == 0L) {
                            amountError = true
                        } else {
                            onSave(selectedSubId, parsed, selectedDate, selectedMethod, refNote, notes)
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .heightIn(min = 50.dp)
                        .testTag("save_payment_button")
                ) {
                    Text("حفظ الدفعة", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showDatePicker) {
        DatePickerModal(
            initialMillis = selectedDate,
            onDateSelected = {
                selectedDate = it
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false }
        )
    }

    if (showSubPicker) {
        SubscriberPickerDialog(
            title = "اختر المشترك للدفعة",
            subscribers = subscribers,
            onSelect = {
                selectedSubId = it.subscriber.id
                if (amountText.isBlank() && it.balanceDue > 0.01) {
                    amountText = FormatUtils.meterDigits(Math.round(it.balanceDue * 100.0) / 100.0)
                }
                showSubPicker = false
            },
            onDismiss = { showSubPicker = false }
        )
    }
}

@Composable
fun SubscriberPickerDialog(
    title: String,
    subscribers: List<SubscriberSummary>,
    onSelect: (SubscriberSummary) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
        text = {
            if (subscribers.isEmpty()) {
                Text("لا يوجد مشتركون مسجلون بعد. أضف مشتركاً أولاً للبدء.")
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(subscribers, key = { it.subscriber.id }) { summary ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable { onSelect(summary) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = summary.subscriber.name,
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "عداد: ${summary.subscriber.meterNumber}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                summary.latestReading?.let {
                                    Text(
                                        text = FormatUtils.meterDigits(it.readingValue),
                                        style = MeterNumberStyle.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("إغلاق")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickerModal(
    initialMillis: Long,
    onDateSelected: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                onDateSelected(state.selectedDateMillis ?: initialMillis)
            }) {
                Text("اختيار", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("إلغاء")
            }
        }
    ) {
        DatePicker(state = state)
    }
}

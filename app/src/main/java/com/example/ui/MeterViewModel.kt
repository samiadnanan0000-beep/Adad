package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.AppSettings
import com.example.data.DashboardStats
import com.example.data.InputMethod
import com.example.data.MeterFilter
import com.example.data.MeterReadingEntity
import com.example.data.MeterRepository
import com.example.data.PaymentEntity
import com.example.data.PaymentMethod
import com.example.data.PaymentWithSubscriber
import com.example.data.SettingsStore
import com.example.data.SubscriberEntity
import com.example.data.SubscriberSummary
import com.example.data.ThemeMode
import com.example.util.PdfReportGenerator
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed class UiEvent {
    data class Snackbar(val message: String) : UiEvent()
    data class PdfReady(val file: File, val title: String, val printImmediately: Boolean) : UiEvent()
}

data class HomeUiState(
    val summaries: List<SubscriberSummary> = emptyList(),
    val filteredSummaries: List<SubscriberSummary> = emptyList(),
    val stats: DashboardStats = DashboardStats(),
    val searchQuery: String = "",
    val activeFilter: MeterFilter = MeterFilter.ALL,
    val settings: AppSettings = AppSettings(),
    val isLoading: Boolean = true
)

class MeterViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: MeterRepository

    private val _searchQuery = MutableStateFlow("")
    private val _activeFilter = MutableStateFlow(MeterFilter.ALL)
    private val _isExportingPdf = MutableStateFlow(false)
    val isExportingPdf: StateFlow<Boolean> = _isExportingPdf.asStateFlow()

    private val _events = MutableSharedFlow<UiEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<UiEvent> = _events.asSharedFlow()

    init {
        val db = AppDatabase.getInstance(application)
        val settingsStore = SettingsStore(application)
        repository = MeterRepository(db.meterDao(), settingsStore)
    }

    val settings: StateFlow<AppSettings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AppSettings())

    val allSummaries: StateFlow<List<SubscriberSummary>> = combine(
        repository.allSubscribers,
        repository.allReadings,
        repository.allPayments
    ) { subscribers, readings, payments ->
        val readingsBySub = readings.groupBy { it.subscriberId }
        val paymentsBySub = payments.groupBy { it.subscriberId }

        subscribers.map { sub ->
            val subReadings = readingsBySub[sub.id].orEmpty() // already DESC
            val subPayments = paymentsBySub[sub.id].orEmpty()
            val latest = subReadings.firstOrNull()
            val prevVal = latest?.previousReading ?: subReadings.getOrNull(1)?.readingValue
            SubscriberSummary(
                subscriber = sub,
                latestReading = latest,
                previousReadingValue = prevVal,
                readingsCount = subReadings.size,
                totalConsumptionKwh = subReadings.sumOf { it.consumptionKwh },
                totalBilled = subReadings.sumOf { it.totalCost },
                totalPaid = subPayments.sumOf { it.amount }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val homeUiState: StateFlow<HomeUiState> = combine(
        allSummaries,
        _searchQuery,
        _activeFilter,
        settings
    ) { summaries, query, filter, currentSettings ->
        val trimmed = query.trim().lowercase()
        val filtered = summaries.filter { summary ->
            val matchesQuery = trimmed.isEmpty() ||
                summary.subscriber.name.lowercase().contains(trimmed) ||
                summary.subscriber.meterNumber.lowercase().contains(trimmed) ||
                summary.subscriber.address.lowercase().contains(trimmed)

            val matchesFilter = when (filter) {
                MeterFilter.ALL -> true
                MeterFilter.DUE -> summary.hasOutstandingBalance
                MeterFilter.PAID -> summary.isPaidUp
                MeterFilter.NO_READING -> summary.readingsCount == 0
            }
            matchesQuery && matchesFilter
        }

        val stats = DashboardStats(
            activeSubscribers = summaries.size,
            totalConsumptionKwh = summaries.sumOf { it.totalConsumptionKwh },
            totalBilled = summaries.sumOf { it.totalBilled },
            totalCollected = summaries.sumOf { it.totalPaid },
            totalOutstanding = summaries.sumOf { it.balanceDue.coerceAtLeast(0.0) }
        )

        HomeUiState(
            summaries = summaries,
            filteredSummaries = filtered,
            stats = stats,
            searchQuery = query,
            activeFilter = filter,
            settings = currentSettings,
            isLoading = false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), HomeUiState())

    val paymentsWithSubscribers: StateFlow<List<PaymentWithSubscriber>> = combine(
        repository.allPayments,
        repository.allSubscribers
    ) { payments, subscribers ->
        val subMap = subscribers.associateBy { it.id }
        payments.mapNotNull { payment ->
            val sub = subMap[payment.subscriberId] ?: return@mapNotNull null
            PaymentWithSubscriber(
                payment = payment,
                subscriberName = sub.name,
                meterNumber = sub.meterNumber
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun observeSubscriber(id: Long) = repository.observeSubscriber(id)
    fun observeReadingsForSubscriber(id: Long) = repository.observeReadingsForSubscriber(id)
    fun observePaymentsForSubscriber(id: Long) = repository.observePaymentsForSubscriber(id)

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterChange(filter: MeterFilter) {
        _activeFilter.value = filter
    }

    fun saveSubscriber(
        id: Long = 0,
        name: String,
        meterNumber: String,
        phone: String,
        address: String,
        customRate: Double?,
        customFee: Double?,
        notes: String,
        onSaved: (Long) -> Unit = {}
    ) {
        viewModelScope.launch {
            val savedId = repository.saveSubscriber(
                SubscriberEntity(
                    id = id,
                    name = name.trim(),
                    meterNumber = meterNumber.trim(),
                    phone = phone.trim(),
                    address = address.trim(),
                    customRatePerKwh = customRate,
                    customFixedFee = customFee,
                    notes = notes.trim()
                )
            )
            _events.emit(UiEvent.Snackbar(if (id == 0L) "تمت إضافة المشترك بنجاح" else "تم تحديث بيانات المشترك"))
            onSaved(savedId)
        }
    }

    fun deleteSubscriber(subscriber: SubscriberEntity, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteSubscriber(subscriber)
            _events.emit(UiEvent.Snackbar("تم حذف المشترك وجميع سجلاته"))
            onDeleted()
        }
    }

    fun addReading(
        subscriberId: Long,
        readingValue: Double,
        ratePerKwh: Double,
        fixedFee: Double,
        readingDate: Long,
        photoPath: String?,
        inputMethod: InputMethod,
        notes: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.addReading(
                subscriberId = subscriberId,
                readingValue = readingValue,
                ratePerKwh = ratePerKwh,
                fixedFee = fixedFee,
                readingDate = readingDate,
                photoPath = photoPath,
                inputMethod = inputMethod,
                notes = notes
            )
            _events.emit(UiEvent.Snackbar("تم حفظ القراءة وحساب الاستهلاك بنجاح"))
            onSaved()
        }
    }

    fun updateReading(reading: MeterReadingEntity, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            repository.updateReading(reading)
            _events.emit(UiEvent.Snackbar("تم تحديث القراءة وإعادة حساب الفوارق"))
            onSaved()
        }
    }

    fun deleteReading(reading: MeterReadingEntity) {
        viewModelScope.launch {
            repository.deleteReading(reading)
            _events.emit(UiEvent.Snackbar("تم حذف القراءة وإعادة حساب الأرصدة"))
        }
    }

    fun savePayment(
        id: Long = 0,
        subscriberId: Long,
        amount: Double,
        paymentDate: Long,
        method: PaymentMethod,
        referenceNote: String,
        notes: String,
        onSaved: () -> Unit = {}
    ) {
        viewModelScope.launch {
            repository.savePayment(
                PaymentEntity(
                    id = id,
                    subscriberId = subscriberId,
                    amount = amount,
                    paymentDate = paymentDate,
                    method = method.name,
                    referenceNote = referenceNote.trim(),
                    notes = notes.trim()
                )
            )
            _events.emit(UiEvent.Snackbar(if (id == 0L) "تم تسجيل الدفعة بنجاح" else "تم تحديث الدفعة"))
            onSaved()
        }
    }

    fun deletePayment(payment: PaymentEntity) {
        viewModelScope.launch {
            repository.deletePayment(payment)
            _events.emit(UiEvent.Snackbar("تم حذف الدفعة"))
        }
    }

    fun updateSettings(newSettings: AppSettings) {
        viewModelScope.launch {
            repository.updateSettings(newSettings)
            _events.emit(UiEvent.Snackbar("تم حفظ الإعدادات"))
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.updateThemeMode(mode)
        }
    }

    fun exportSubscriberPdf(subscriberId: Long, printImmediately: Boolean, includePhoto: Boolean = true) {
        if (_isExportingPdf.value) return
        viewModelScope.launch {
            _isExportingPdf.value = true
            runCatching {
                val subscriber = repository.getSubscriber(subscriberId)
                    ?: error("المشترك غير موجود")
                val readings = repository.getReadingsAsc(subscriberId)
                val payments = repository.getPayments(subscriberId)
                val currentSettings = repository.currentSettings()
                val file = PdfReportGenerator.generateSubscriberStatement(
                    context = getApplication(),
                    subscriber = subscriber,
                    readingsAsc = readings,
                    paymentsDesc = payments,
                    settings = currentSettings,
                    includeLatestPhoto = includePhoto
                )
                _events.emit(
                    UiEvent.PdfReady(
                        file = file,
                        title = "كشف حساب - ${subscriber.name}",
                        printImmediately = printImmediately
                    )
                )
            }.onFailure { err ->
                _events.emit(UiEvent.Snackbar("تعذر إنشاء الكشف: ${err.localizedMessage ?: "خطأ غير متوقع"}"))
            }
            _isExportingPdf.value = false
        }
    }

    fun exportAllSubscribersPdf(printImmediately: Boolean) {
        if (_isExportingPdf.value) return
        viewModelScope.launch {
            _isExportingPdf.value = true
            runCatching {
                val currentSettings = repository.currentSettings()
                val file = PdfReportGenerator.generateAllSubscribersReport(
                    context = getApplication(),
                    summaries = allSummaries.value,
                    settings = currentSettings
                )
                _events.emit(
                    UiEvent.PdfReady(
                        file = file,
                        title = "الكشف الإجمالي لجميع المشتركين",
                        printImmediately = printImmediately
                    )
                )
            }.onFailure { err ->
                _events.emit(UiEvent.Snackbar("تعذر إنشاء التقرير: ${err.localizedMessage ?: "خطأ غير متوقع"}"))
            }
            _isExportingPdf.value = false
        }
    }
}

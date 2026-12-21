package com.example.data

import com.example.util.PhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlin.math.max

class MeterRepository(
    private val dao: MeterDao,
    private val settingsStore: SettingsStore
) {
    val allSubscribers: Flow<List<SubscriberEntity>> = dao.observeAllSubscribers()
    val allReadings: Flow<List<MeterReadingEntity>> = dao.observeAllReadings()
    val allPayments: Flow<List<PaymentEntity>> = dao.observeAllPayments()
    val settings: Flow<AppSettings> = settingsStore.settingsFlow

    fun observeSubscriber(id: Long): Flow<SubscriberEntity?> = dao.observeSubscriberById(id)
    fun observeReadingsForSubscriber(id: Long): Flow<List<MeterReadingEntity>> = dao.observeReadingsForSubscriber(id)
    fun observePaymentsForSubscriber(id: Long): Flow<List<PaymentEntity>> = dao.observePaymentsForSubscriber(id)

    suspend fun getSubscriber(id: Long): SubscriberEntity? = dao.getSubscriberById(id)
    suspend fun getLatestReading(subscriberId: Long): MeterReadingEntity? = dao.getLatestReadingForSubscriber(subscriberId)
    suspend fun getReadingsAsc(subscriberId: Long): List<MeterReadingEntity> = dao.getReadingsForSubscriberAsc(subscriberId)
    suspend fun getPayments(subscriberId: Long): List<PaymentEntity> = dao.getPaymentsForSubscriber(subscriberId)

    suspend fun saveSubscriber(subscriber: SubscriberEntity): Long = withContext(Dispatchers.IO) {
        if (subscriber.id == 0L) {
            dao.insertSubscriber(subscriber)
        } else {
            dao.updateSubscriber(subscriber)
            subscriber.id
        }
    }

    suspend fun deleteSubscriber(subscriber: SubscriberEntity) = withContext(Dispatchers.IO) {
        // Delete local meter photos before cascading DB delete
        val readings = dao.getReadingsForSubscriberAsc(subscriber.id)
        readings.forEach { PhotoStorage.deletePhoto(it.photoPath) }
        dao.deleteSubscriber(subscriber)
    }

    suspend fun addReading(
        subscriberId: Long,
        readingValue: Double,
        ratePerKwh: Double,
        fixedFee: Double,
        readingDate: Long,
        photoPath: String?,
        inputMethod: InputMethod,
        notes: String
    ): Long = withContext(Dispatchers.IO) {
        val insertedId = dao.insertReading(
            MeterReadingEntity(
                subscriberId = subscriberId,
                readingValue = readingValue,
                previousReading = null,
                consumptionKwh = 0.0,
                ratePerKwh = ratePerKwh,
                fixedFee = fixedFee,
                totalCost = 0.0,
                readingDate = readingDate,
                photoPath = photoPath,
                inputMethod = inputMethod.name,
                notes = notes.trim()
            )
        )
        recalculateSubscriberReadings(subscriberId)
        insertedId
    }

    suspend fun updateReading(reading: MeterReadingEntity) = withContext(Dispatchers.IO) {
        dao.updateReading(reading)
        recalculateSubscriberReadings(reading.subscriberId)
    }

    suspend fun deleteReading(reading: MeterReadingEntity) = withContext(Dispatchers.IO) {
        PhotoStorage.deletePhoto(reading.photoPath)
        dao.deleteReading(reading)
        recalculateSubscriberReadings(reading.subscriberId)
    }

    /**
     * Keeps consumption diffs and total costs 100% consistent whenever any reading
     * is added out-of-order, edited, or deleted.
     */
    private suspend fun recalculateSubscriberReadings(subscriberId: Long) {
        val readings = dao.getReadingsForSubscriberAsc(subscriberId)
        if (readings.isEmpty()) return
        val updated = mutableListOf<MeterReadingEntity>()
        var prev: Double? = null
        for (reading in readings) {
            val consumption = if (prev == null) 0.0 else max(0.0, reading.readingValue - prev)
            val cost = if (prev == null) {
                // Opening/baseline reading carries only any explicit fixed fee entered (usually 0)
                reading.fixedFee
            } else {
                (consumption * reading.ratePerKwh) + reading.fixedFee
            }
            if (reading.previousReading != prev ||
                kotlin.math.abs(reading.consumptionKwh - consumption) > 0.0001 ||
                kotlin.math.abs(reading.totalCost - cost) > 0.0001
            ) {
                updated.add(
                    reading.copy(
                        previousReading = prev,
                        consumptionKwh = consumption,
                        totalCost = cost
                    )
                )
            }
            prev = reading.readingValue
        }
        if (updated.isNotEmpty()) {
            dao.updateReadings(updated)
        }
    }

    suspend fun savePayment(payment: PaymentEntity): Long = withContext(Dispatchers.IO) {
        if (payment.id == 0L) {
            dao.insertPayment(payment)
        } else {
            dao.updatePayment(payment)
            payment.id
        }
    }

    suspend fun deletePayment(payment: PaymentEntity) = withContext(Dispatchers.IO) {
        dao.deletePayment(payment)
    }

    suspend fun updateSettings(settings: AppSettings) = settingsStore.updateSettings(settings)
    suspend fun updateThemeMode(mode: ThemeMode) = settingsStore.updateThemeMode(mode)
    suspend fun currentSettings(): AppSettings = settingsStore.settingsFlow.first()
}

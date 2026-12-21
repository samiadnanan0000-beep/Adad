package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MeterDao {
    // Subscribers
    @Query("SELECT * FROM subscribers ORDER BY name ASC")
    fun observeAllSubscribers(): Flow<List<SubscriberEntity>>

    @Query("SELECT * FROM subscribers WHERE id = :id LIMIT 1")
    fun observeSubscriberById(id: Long): Flow<SubscriberEntity?>

    @Query("SELECT * FROM subscribers WHERE id = :id LIMIT 1")
    suspend fun getSubscriberById(id: Long): SubscriberEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubscriber(subscriber: SubscriberEntity): Long

    @Update
    suspend fun updateSubscriber(subscriber: SubscriberEntity)

    @Delete
    suspend fun deleteSubscriber(subscriber: SubscriberEntity)

    // Readings
    @Query("SELECT * FROM meter_readings ORDER BY readingDate DESC, id DESC")
    fun observeAllReadings(): Flow<List<MeterReadingEntity>>

    @Query("SELECT * FROM meter_readings WHERE subscriberId = :subscriberId ORDER BY readingDate DESC, id DESC")
    fun observeReadingsForSubscriber(subscriberId: Long): Flow<List<MeterReadingEntity>>

    @Query("SELECT * FROM meter_readings WHERE subscriberId = :subscriberId ORDER BY readingDate ASC, id ASC")
    suspend fun getReadingsForSubscriberAsc(subscriberId: Long): List<MeterReadingEntity>

    @Query("SELECT * FROM meter_readings WHERE subscriberId = :subscriberId ORDER BY readingDate DESC, id DESC LIMIT 1")
    suspend fun getLatestReadingForSubscriber(subscriberId: Long): MeterReadingEntity?

    @Query("SELECT * FROM meter_readings WHERE id = :id LIMIT 1")
    suspend fun getReadingById(id: Long): MeterReadingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReading(reading: MeterReadingEntity): Long

    @Update
    suspend fun updateReading(reading: MeterReadingEntity)

    @Update
    suspend fun updateReadings(readings: List<MeterReadingEntity>)

    @Delete
    suspend fun deleteReading(reading: MeterReadingEntity)

    // Payments
    @Query("SELECT * FROM payments ORDER BY paymentDate DESC, id DESC")
    fun observeAllPayments(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE subscriberId = :subscriberId ORDER BY paymentDate DESC, id DESC")
    fun observePaymentsForSubscriber(subscriberId: Long): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments WHERE subscriberId = :subscriberId ORDER BY paymentDate DESC, id DESC")
    suspend fun getPaymentsForSubscriber(subscriberId: Long): List<PaymentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPayment(payment: PaymentEntity): Long

    @Update
    suspend fun updatePayment(payment: PaymentEntity)

    @Delete
    suspend fun deletePayment(payment: PaymentEntity)
}

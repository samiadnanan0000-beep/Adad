package com.example.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "subscribers")
data class SubscriberEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val meterNumber: String,
    val phone: String = "",
    val address: String = "",
    val customRatePerKwh: Double? = null,
    val customFixedFee: Double? = null,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "meter_readings",
    foreignKeys = [
        ForeignKey(
            entity = SubscriberEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriberId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subscriberId"), Index("readingDate")]
)
data class MeterReadingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriberId: Long,
    val readingValue: Double,
    val previousReading: Double?,
    val consumptionKwh: Double,
    val ratePerKwh: Double,
    val fixedFee: Double,
    val totalCost: Double,
    val readingDate: Long = System.currentTimeMillis(),
    val photoPath: String? = null,
    val inputMethod: String = InputMethod.MANUAL.name,
    val notes: String = ""
)

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = SubscriberEntity::class,
            parentColumns = ["id"],
            childColumns = ["subscriberId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("subscriberId"), Index("paymentDate")]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val subscriberId: Long,
    val amount: Double,
    val paymentDate: Long = System.currentTimeMillis(),
    val method: String = PaymentMethod.CASH.name,
    val referenceNote: String = "",
    val notes: String = ""
)

enum class InputMethod(val labelAr: String) {
    CAMERA("كاميرا"),
    MANUAL("يدوي"),
    GALLERY("صورة")
}

enum class PaymentMethod(val labelAr: String) {
    CASH("نقدي"),
    TRANSFER("تحويل بنكي"),
    CARD("بطاقة")
}

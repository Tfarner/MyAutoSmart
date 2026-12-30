package com.twentyfourseven.myautosmart.data

import androidx.room.*

enum class VerificationStatus { UNVERIFIED, SINGLE_SOURCE, CROSS_VERIFIED }
enum class PinFunction { B_PLUS, IGNITION, GROUND, CAN_H, CAN_L, K_LINE, OTHER }

/** Provenance record. Every Pin / KeyBlank / Procedure MUST reference one (non-null FK). */
@Entity(tableName = "sources")
data class Source(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceName: String,
    val sourceUrl: String?,
    val verifiedBy: String?,
    val verifiedDate: String?, // ISO-8601 date
    val verificationStatus: VerificationStatus,
    @ColumnInfo(defaultValue = "1") val verificationCount: Int = 1,
)

@Entity(tableName = "vehicles")
data class Vehicle(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val make: String, val model: String, val yearFrom: Int, val yearTo: Int,
    val isDemo: Boolean = false,
)

@Entity(
    tableName = "modules",
    foreignKeys = [ForeignKey(entity = Vehicle::class, parentColumns = ["id"], childColumns = ["vehicleId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("vehicleId")],
)
data class Module(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long,
    val type: String, // ECU, BCM, IMMO, DME, CAS ...
    val partNumbers: String,
    val locationNotes: String,
)

@Entity(
    tableName = "pins",
    foreignKeys = [
        ForeignKey(entity = Module::class, parentColumns = ["id"], childColumns = ["moduleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Source::class, parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("moduleId"), Index("sourceId")],
)
data class Pin(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val moduleId: Long, val connector: String, val pinNumber: String,
    val function: PinFunction, val wireColor: String, val notes: String,
    val sourceId: Long,
    @ColumnInfo(defaultValue = "0") val verificationCount: Int = 0,
    @ColumnInfo(defaultValue = "UNVERIFIED") val verificationStatus: VerificationStatus = VerificationStatus.UNVERIFIED,
    val sourceUrls: String? = null,
)

@Entity(
    tableName = "key_blanks",
    foreignKeys = [
        ForeignKey(entity = Vehicle::class, parentColumns = ["id"], childColumns = ["vehicleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Source::class, parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("vehicleId"), Index("sourceId")],
)
data class KeyBlank(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long, val blankKeyway: String, val transponderChip: String, val remoteFreq: String,
    val sourceId: Long,
    val fccId: String? = null,
    val oemPartNumbers: String? = null,
    val immobilizerSystem: String? = null,
    @ColumnInfo(defaultValue = "0") val verificationCount: Int = 0,
    @ColumnInfo(defaultValue = "UNVERIFIED") val verificationStatus: VerificationStatus = VerificationStatus.UNVERIFIED,
    val fieldVerificationJson: String? = null,
)

@Entity(
    tableName = "procedures",
    foreignKeys = [
        ForeignKey(entity = Vehicle::class, parentColumns = ["id"], childColumns = ["vehicleId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = Source::class, parentColumns = ["id"], childColumns = ["sourceId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("vehicleId"), Index("sourceId")],
)
data class Procedure(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val vehicleId: Long, val title: String, val steps: String, val toolsRequired: String,
    val sourceId: Long,
    @ColumnInfo(defaultValue = "0") val verificationCount: Int = 0,
    @ColumnInfo(defaultValue = "UNVERIFIED") val verificationStatus: VerificationStatus = VerificationStatus.UNVERIFIED,
    val sourceUrls: String? = null,
)

/** Tracks which assets/[ReferenceDataSeeder.ASSET] payload is currently loaded. */
@Entity(tableName = "dataset_meta")
data class DatasetMeta(
    @PrimaryKey val id: Int = 1,
    val datasetVersion: Int,
    val contentHash: String,
)

data class PinWithSource(@Embedded val pin: Pin, @Relation(parentColumn = "sourceId", entityColumn = "id") val source: Source)
data class KeyBlankWithSource(@Embedded val keyBlank: KeyBlank, @Relation(parentColumn = "sourceId", entityColumn = "id") val source: Source)
data class ProcedureWithSource(@Embedded val procedure: Procedure, @Relation(parentColumn = "sourceId", entityColumn = "id") val source: Source)

/**
 * Customer/job record — Traver's own business data, local only, never uploaded.
 * Deliberately NO foreign key to Vehicle: reference data is reseeded/replaced,
 * job records must survive that. Vehicle/VIN are stored as text snapshots.
 * Money is integer cents. Photo refs are content URI strings (Photo Picker).
 */
@Entity(tableName = "jobs", indices = [Index("dateEpochDay"), Index("vin")])
data class JobRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerName: String = "",
    val phone: String = "",
    val dateEpochDay: Long = 0,
    val vin: String = "",
    val vehicle: String = "",          // e.g. "2019 Honda Accord" (decoded/scanned or typed)
    val ecuLabel: String = "",         // scanned ECU sticker text/part
    val jobType: String = "",          // e.g. AKL, spare key, lockout, module programming
    val keysProgrammed: Int = 0,
    val keyType: String = "",          // blank/transponder/remote type
    val keyCutCode: String = "",
    val radioCode: String = "",
    val paidCents: Long = 0,
    val oweCents: Long = 0,
    val paymentType: String = "",      // cash, card, Venmo, invoice...
    val address: String = "",
    val latitude: Double? = null,      // GPS at job, local only
    val longitude: Double? = null,
    val photoRefs: String = "",        // newline-separated content URIs (VIN/vehicle/ECU photos)
    val notes: String = "",
    val createdAtMs: Long = 0,
    val updatedAtMs: Long = 0,
)

/** Money helpers: parse "$1,250.50" / "1250" to cents, format back. */
object Money {
    fun parseToCents(raw: String): Long {
        val cleaned = raw.replace(Regex("[^0-9.]"), "")
        if (cleaned.isEmpty() || cleaned == ".") return 0
        val parts = cleaned.split(".")
        val dollars = parts[0].toLongOrNull() ?: 0
        val cents = (parts.getOrNull(1) ?: "").padEnd(2, '0').take(2).toLongOrNull() ?: 0
        return dollars * 100 + cents
    }
    fun format(cents: Long): String = "$%d.%02d".format(cents / 100, kotlin.math.abs(cents % 100))
    fun editText(cents: Long): String = if (cents == 0L) "" else "%d.%02d".format(cents / 100, cents % 100)
}

package com.twentyfourseven.myautosmart.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface AutoDao {
    @Insert suspend fun insertSource(s: Source): Long
    @Insert suspend fun insertVehicle(v: Vehicle): Long
    @Insert suspend fun insertModule(m: Module): Long
    @Insert suspend fun insertPin(p: Pin): Long
    @Insert suspend fun insertKeyBlank(k: KeyBlank): Long
    @Insert suspend fun insertProcedure(p: Procedure): Long
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsertDatasetMeta(meta: DatasetMeta)

    @Query("SELECT COUNT(*) FROM vehicles") suspend fun vehicleCount(): Int
    @Query("SELECT COUNT(*) FROM vehicles WHERE isDemo = 0") suspend fun realVehicleCount(): Int
    @Query("SELECT * FROM dataset_meta WHERE id = 1") suspend fun datasetMeta(): DatasetMeta?

    /** Removes scaffold demo vehicles (modules, pins, key blanks and procedures cascade). */
    @Query("DELETE FROM vehicles WHERE isDemo = 1") suspend fun deleteDemoVehicles(): Int

    @Query("DELETE FROM vehicles") suspend fun deleteAllVehicles(): Int
    @Query("DELETE FROM sources") suspend fun deleteAllSources(): Int
    @Query("DELETE FROM dataset_meta") suspend fun deleteDatasetMeta(): Int

    /** Removes sources no longer referenced by any pin, key blank or procedure (e.g. the demo source). */
    @Query("""DELETE FROM sources WHERE id NOT IN (SELECT sourceId FROM pins)
        AND id NOT IN (SELECT sourceId FROM key_blanks) AND id NOT IN (SELECT sourceId FROM procedures)""")
    suspend fun deleteOrphanSources(): Int

    @Query("SELECT * FROM sources") suspend fun allSources(): List<Source>
    @Query("SELECT * FROM pins") suspend fun allPins(): List<Pin>
    @Query("SELECT * FROM key_blanks") suspend fun allKeyBlanks(): List<KeyBlank>
    @Query("SELECT * FROM procedures") suspend fun allProcedures(): List<Procedure>
    @Query("SELECT COUNT(*) FROM pins") suspend fun pinCount(): Int
    @Query("SELECT COUNT(*) FROM key_blanks") suspend fun keyBlankCount(): Int
    @Query("SELECT COUNT(*) FROM procedures") suspend fun procedureCount(): Int
    @Query("SELECT COUNT(*) FROM modules") suspend fun moduleCount(): Int
    @Query("""SELECT COUNT(*) FROM pins p LEFT JOIN sources s ON s.id = p.sourceId WHERE s.id IS NULL""") suspend fun pinsWithoutSource(): Int
    @Query("""SELECT COUNT(*) FROM key_blanks k LEFT JOIN sources s ON s.id = k.sourceId WHERE s.id IS NULL""") suspend fun keyBlanksWithoutSource(): Int
    @Query("""SELECT COUNT(*) FROM procedures p LEFT JOIN sources s ON s.id = p.sourceId WHERE s.id IS NULL""") suspend fun proceduresWithoutSource(): Int

    @Query("""SELECT * FROM vehicles WHERE (make LIKE '%' || :q || '%' OR model LIKE '%' || :q || '%')
        AND (:year IS NULL OR (:year BETWEEN yearFrom AND yearTo)) ORDER BY make, model, yearFrom""")
    fun searchVehicles(q: String, year: Int?): Flow<List<Vehicle>>

    @Query("SELECT * FROM vehicles WHERE id = :id") fun vehicle(id: Long): Flow<Vehicle?>
    @Query("SELECT * FROM modules WHERE vehicleId = :vehicleId ORDER BY type") fun modulesFor(vehicleId: Long): Flow<List<Module>>
    @Query("SELECT * FROM modules WHERE id = :id") fun module(id: Long): Flow<Module?>
    /** All modules, for ranking against an ECU sticker scan (EcuLabel.matchScore). */
    @Query("SELECT * FROM modules ORDER BY type") fun allModules(): Flow<List<Module>>

    // Customer/job records (local only)
    @Insert suspend fun insertJob(job: JobRecord): Long
    @Update suspend fun updateJob(job: JobRecord)
    @Delete suspend fun deleteJob(job: JobRecord)
    @Query("SELECT * FROM jobs ORDER BY dateEpochDay DESC, id DESC") fun allJobs(): Flow<List<JobRecord>>
    @Query("SELECT * FROM jobs WHERE id = :id") fun job(id: Long): Flow<JobRecord?>
    @Query("SELECT COALESCE(SUM(oweCents),0) FROM jobs") fun totalOwedCents(): Flow<Long>

    @Transaction @Query("SELECT * FROM pins WHERE moduleId = :moduleId ORDER BY connector, pinNumber")
    fun pinsFor(moduleId: Long): Flow<List<PinWithSource>>
    @Transaction @Query("SELECT * FROM key_blanks WHERE vehicleId = :vehicleId")
    fun keyBlanksFor(vehicleId: Long): Flow<List<KeyBlankWithSource>>
    @Transaction @Query("SELECT * FROM procedures WHERE vehicleId = :vehicleId")
    fun proceduresFor(vehicleId: Long): Flow<List<ProcedureWithSource>>
}

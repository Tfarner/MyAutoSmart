package com.twentyfourseven.myautosmart.data

/**
 * Seeds ONE clearly fake demo vehicle so the UI can be exercised.
 * NOTHING here is real pinout / key / procedure data. Do not add real data here;
 * real data must come through a reviewed import with proper Source records.
 */
object DemoSeeder {
    const val DEMO_SOURCE_NAME = "DEMO DATA - NOT REAL"

    suspend fun seedIfEmpty(dao: AutoDao) {
        if (dao.vehicleCount() > 0) return
        val src = dao.insertSource(Source(sourceName = DEMO_SOURCE_NAME, sourceUrl = null, verifiedBy = null, verifiedDate = null, verificationStatus = VerificationStatus.UNVERIFIED, verificationCount = 0))
        val v = dao.insertVehicle(Vehicle(make = "EXAMPLE DEMO MAKE", model = "DEMO MODEL (NOT REAL)", yearFrom = 2000, yearTo = 2030, isDemo = true))
        val m = dao.insertModule(Module(vehicleId = v, type = "ECU", partNumbers = "DEMO-0000 (fake)", locationNotes = "DEMO ONLY - not a real location"))
        PinFunction.entries.forEachIndexed { i, f ->
            dao.insertPin(Pin(moduleId = m, connector = "DEMO-A", pinNumber = "${i + 1}", function = f, wireColor = "DEMO", notes = "DEMO DATA - NOT REAL. Do not use on a vehicle.", sourceId = src,
                verificationCount = 0, verificationStatus = VerificationStatus.UNVERIFIED))
        }
        dao.insertKeyBlank(KeyBlank(vehicleId = v, blankKeyway = "DEMO-BLANK", transponderChip = "DEMO-CHIP", remoteFreq = "DEMO", sourceId = src,
            verificationCount = 0, verificationStatus = VerificationStatus.UNVERIFIED))
        dao.insertProcedure(Procedure(vehicleId = v, title = "DEMO procedure (not real)", steps = "1. This is placeholder text.\n2. It is not a real procedure.", toolsRequired = "None - demo", sourceId = src,
            verificationCount = 0, verificationStatus = VerificationStatus.UNVERIFIED))
    }
}

package com.twentyfourseven.myautosmart.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VerificationTest {
    @Test fun labelsFollowCount() {
        assertEquals("Verified 3x", Verification.label(3))
        assertEquals("Verified 2x", Verification.label(2))
        assertEquals("1 source", Verification.label(1))
        assertEquals("UNVERIFIED", Verification.label(0, VerificationStatus.UNVERIFIED))
    }

    @Test fun unstatedFieldsAreDetected() {
        assertFalse(Verification.isStated("Not stated in cited sources"))
        assertFalse(Verification.isStated(""))
        assertFalse(Verification.isStated(null))
        assertTrue(Verification.isStated("HU101"))
    }

    @Test fun vehiclesGroupByMakeInEncounterOrder() {
        val grouped = groupVehiclesByMake(
            listOf(
                Vehicle(1, "Ford", "F-150", 2015, 2020),
                Vehicle(2, "Ford", "Mustang", 2015, 2020),
                Vehicle(3, "Honda", "Civic", 2016, 2020),
            )
        )
        assertEquals(listOf("Ford", "Honda"), grouped.map { it.first })
        assertEquals(2, grouped[0].second.size)
    }
}

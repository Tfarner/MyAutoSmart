package com.twentyfourseven.myautosmart.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class ExternalAppsTest {
    @Test fun verifiedPackages() {
        assertEquals("com.xhorse.assembly", ExternalApps.XHORSE_PACKAGE)
        assertEquals("com.myautosmart.app", ExternalApps.MYAUTOSMART_PACKAGE)
    }
}

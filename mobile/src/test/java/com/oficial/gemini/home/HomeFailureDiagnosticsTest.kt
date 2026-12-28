package com.oficial.gemini.home

import com.google.home.HomeException
import org.junit.Assert.*
import org.junit.Test

class HomeFailureDiagnosticsTest {
    @Test fun neverCopiesMessagesOrStackDetails() {
        val error = IllegalStateException("SECRET key device name conversation", IllegalArgumentException("SECRET"))
        val data = homeFailureMetadata(error)
        assertEquals(listOf("invalid_state", "invalid_argument"), data["exceptionCategories"])
        assertFalse(data.toString().contains("SECRET"))
        assertEquals(setOf("exceptionCategories", "sdkCodes", "sdkSubCodes"), data.keys)
    }
    @Test fun preservesNumericHomeCodeWithoutSdkMessage() {
        val data = homeFailureMetadata(HomeException(3, "SECRET device identity"))
        assertEquals(listOf(3), data["sdkCodes"])
        assertEquals(listOf("home_sdk"), data["exceptionCategories"])
        assertFalse(data.toString().contains("SECRET"))
    }
    @Test fun causeTraversalIsBoundedAndCycleSafe() {
        val a = Exception("SECRET")
        val b = Exception("SECRET", a)
        a.initCause(b)
        assertEquals(listOf("other", "other"), homeFailureMetadata(a)["exceptionCategories"])
        var chain: Throwable = Exception("SECRET")
        repeat(20) { chain = Exception("SECRET", chain) }
        assertEquals(6, (homeFailureMetadata(chain)["exceptionCategories"] as List<*>).size)
    }
    @Test fun successfulRequestHasNoExceptionMetadata() {
        assertTrue(homeFailureMetadata(null).values.all { (it as List<*>).isEmpty() })
    }
}

package com.twofold.app.data.couple

import com.twofold.app.domain.model.CoupleException
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Mapping of Firestore status codes (UNAVAILABLE -> Offline, PERMISSION_DENIED -> Rejected) needs
 * FirebaseFirestoreException, which cannot be constructed on the plain JVM; that part belongs in an
 * instrumented test.
 */
class CoupleErrorMappingTest {

    @Test
    fun coupleException_isReturnedAsIs() {
        val original = CoupleException.CodeExpired()
        assertSame(original, original.toCoupleException())
    }

    @Test
    fun coupleException_wrappedByTheTransactionRunner_isUnwrapped() {
        val original = CoupleException.CodeAlreadyUsed()
        assertSame(original, RuntimeException("transaction failed", original).toCoupleException())
    }

    @Test
    fun anythingElse_mapsToUnknown() {
        assertTrue(IllegalStateException("boom").toCoupleException() is CoupleException.Unknown)
    }
}

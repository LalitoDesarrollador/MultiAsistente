package com.oficial.gemini.presentation

import org.junit.Assert.*
import org.junit.Test

class TurnSessionTest {
    @Test fun clearedOrExpiredSessionRejectsOldSuccessAndErrorResults() {
        val session = TurnSession()
        val first = session.current
        assertTrue(session.accepts(first))
        session.invalidate()
        val second = session.current
        assertFalse(session.accepts(first))
        assertTrue(session.accepts(second))
        session.invalidate()
        assertFalse(session.accepts(first))
        assertFalse(session.accepts(second))
    }
}

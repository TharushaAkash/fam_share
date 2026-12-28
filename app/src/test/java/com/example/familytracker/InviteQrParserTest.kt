package com.example.familytracker

import com.example.familytracker.data.remote.InviteQrParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InviteQrParserTest {

    @Test
    fun extractCodeKey_normalizesManualCode() {
        assertEquals("K7P94M", InviteQrParser.extractCodeKey("  k7p-94m  "))
        assertEquals("AB23CD", InviteQrParser.extractCodeKey("AB23CD"))
    }

    @Test
    fun extractCodeKey_rejectsBlankAndShortInputs() {
        assertNull(InviteQrParser.extractCodeKey(""))
        assertNull(InviteQrParser.extractCodeKey("   "))
        assertNull(InviteQrParser.extractCodeKey("A1B"))
    }

    @Test
    fun formatDisplayCode_addsHyphenToSixCharCode() {
        assertEquals("K7P-94M", InviteQrParser.formatDisplayCode("k7p94m"))
        assertEquals("K7P-94M", InviteQrParser.formatDisplayCode("K7P-94M"))
    }
}

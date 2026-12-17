package com.mosich.player.core.locale

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocaleManagerTest {

    @Test
    fun `default language is Spanish`() {
        assertEquals("es", LocaleManager.DEFAULT_LANGUAGE)
        assertEquals("es", LocaleManager.resolveLanguage(null))
    }

    @Test
    fun `supported languages are preserved`() {
        assertEquals("es", LocaleManager.resolveLanguage("es"))
        assertEquals("en", LocaleManager.resolveLanguage("en"))
        assertEquals("ar", LocaleManager.resolveLanguage("ar"))
    }

    @Test
    fun `unsupported and empty language codes fall back to Spanish`() {
        assertEquals("es", LocaleManager.resolveLanguage("fr"))
        assertEquals("es", LocaleManager.resolveLanguage(""))
    }

    @Test
    fun `only Arabic is currently right to left`() {
        assertTrue(LocaleManager.isRtl("ar"))
        assertFalse(LocaleManager.isRtl("es"))
        assertFalse(LocaleManager.isRtl("en"))
        assertFalse(LocaleManager.isRtl("he"))
    }

    @Test
    fun `locale factory creates requested language`() {
        assertEquals("es", LocaleManager.localeFor("es").language)
        assertEquals("en", LocaleManager.localeFor("en").language)
        assertEquals("ar", LocaleManager.localeFor("ar").language)
    }
}

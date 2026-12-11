package com.stickered.app.ui.i18n

import org.junit.Assert.assertEquals
import org.junit.Test

class StringsTest {

    @Test
    fun staticAndDynamicSpanish() {
        assertEquals("Pegalo.", SpanishStrings.t("Stick it."))
        assertEquals("Agregar a WhatsApp", SpanishStrings.t("Add to WhatsApp"))
        assertEquals("Foto 2 de 5", SpanishStrings.t("Photo 2 of 5"))
        assertEquals("Se agregaron 3 stickers", SpanishStrings.t("3 stickers added"))
        assertEquals("\u2022 Se agregó 1 sticker", SpanishStrings.t("\u2022 Added 1 sticker"))
        assertEquals("3 cuadros \u00b7 2.0s", SpanishStrings.t("3 frames \u00b7 2.0s"))
        assertEquals("máx. 500 KB", SpanishStrings.t("max 500 KB"))
        assertEquals("Se agregó 1 sticker", SpanishStrings.t("Added 1 sticker"))
    }

    @Test
    fun englishIsPassthrough() {
        assertEquals("Stick it.", EnglishStrings.t("Stick it."))
        assertEquals("Photo 2 of 5", EnglishStrings.t("Photo 2 of 5"))
        assertEquals("3 stickers added", EnglishStrings.t("3 stickers added"))
    }

    @Test
    fun spanishIsTheDefault() {
        assertEquals(com.stickered.app.data.AppLanguage.ES_AR, com.stickered.app.data.AppSettings().language)
        assertEquals(SpanishStrings, stringsFor(com.stickered.app.data.AppLanguage.ES_AR))
    }
}

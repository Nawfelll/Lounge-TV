package com.nuvio.tv.ui.screens.player

import org.junit.Assert.assertEquals
import org.junit.Test

class PlayerErrorTextTest {
    @Test
    fun `the code goes under the sentence`() {
        assertEquals(
            "Cette version n’existe plus." to "HTTP 404 Not Found [ERROR_CODE_IO_BAD_HTTP_STATUS]",
            splitPlayerError("HTTP 404 Not Found [ERROR_CODE_IO_BAD_HTTP_STATUS]\n\nCette version n’existe plus.")
        )
        assertEquals(null to "Decoder failed [ERROR_CODE_DECODER_INIT_FAILED]", splitPlayerError("Decoder failed [ERROR_CODE_DECODER_INIT_FAILED]"))
        assertEquals("Cette version n’est pas disponible." to "", splitPlayerError("Cette version n’est pas disponible."))
    }
}

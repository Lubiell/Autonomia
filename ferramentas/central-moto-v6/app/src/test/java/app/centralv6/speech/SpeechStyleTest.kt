package app.centralv6.speech

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeechStyleTest {
    @Test fun modoEstradaFalaDevagarPausaEBipa() {
        val s = SpeechStyle.of(roadMode = true)
        assertTrue(s.rate < 1.0f)
        assertTrue(s.pauseMusic)
        assertTrue(s.beepBeforeListening)
    }

    @Test fun foraDoModoEstradaFicaComoAntes() {
        val s = SpeechStyle.of(roadMode = false)
        assertEquals(1.0f, s.rate)
        assertFalse(s.pauseMusic)
        assertFalse(s.beepBeforeListening)
    }
}

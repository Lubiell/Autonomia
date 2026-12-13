package app.centralv6.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoreTest {
    @Test fun logSemNumeroDeTelefone() {
        assertEquals("Ligando para …", EventLog.redactNumbers("Ligando para +55 11 91234-5678"))
        assertEquals("Ligando para …", EventLog.redactNumbers("Ligando para (11) 98888-0000"))
        assertEquals("Bateria em 15%", EventLog.redactNumbers("Bateria em 15%"))
        assertEquals("Reconhecimento de voz: erro 7", EventLog.redactNumbers("Reconhecimento de voz: erro 7"))
    }

    @Test fun normaliza() {
        assertEquals("ligar pra joao", Text.normalize("  Ligar pra JOÃO!! "))
        assertEquals("1 1 9 8", Text.spellPhoneNumber("(11) 98"))
        assertEquals("número desconhecido", Text.spellPhoneNumber(""))
    }

    @Test fun bateriaAvisaUmaVezPorLimite() {
        val p = BatteryAlertPolicy()
        assertNull(p.onLevel(50, charging = false))
        assertEquals(20, p.onLevel(20, charging = false))
        assertNull(p.onLevel(19, charging = false))
        assertEquals(10, p.onLevel(9, charging = false))
        assertNull(p.onLevel(9, charging = true))
        assertEquals(10, p.onLevel(8, charging = false)) // rearmou ao carregar
    }
}

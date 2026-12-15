package app.centralv6.calls

import app.centralv6.calls.CallEndPolicy.Decision
import app.centralv6.calls.CallEndPolicy.Prev
import org.junit.Assert.assertEquals
import org.junit.Test

class CallEndPolicyTest {
    @Test fun tocouENinguemAtendeuEChamadaPerdida() {
        assertEquals(Decision(missedCall = true, resumeMusic = false), CallEndPolicy.onIdle(Prev.RINGING, false, false, true, false))
    }

    @Test fun recusadaPeloAppNaoEPerdida() {
        assertEquals(false, CallEndPolicy.onIdle(Prev.RINGING, false, true, true, false).missedCall)
    }

    @Test fun atendidaNaoEPerdidaEMusicaVolta() {
        assertEquals(Decision(missedCall = false, resumeMusic = true), CallEndPolicy.onIdle(Prev.OFFHOOK, true, false, true, true))
    }

    @Test fun musicaSoVoltaSeEstavaTocandoEAOpcaoLigada() {
        assertEquals(false, CallEndPolicy.onIdle(Prev.OFFHOOK, true, false, false, true).resumeMusic)
        assertEquals(false, CallEndPolicy.onIdle(Prev.OFFHOOK, true, false, true, false).resumeMusic)
        assertEquals(false, CallEndPolicy.onIdle(Prev.IDLE, false, false, true, true).resumeMusic)
    }

    @Test fun recusaExpiraEmUmMinuto() {
        assertEquals(false, CallEndPolicy.rejectedRecently(nowMs = 100_000, rejectedAtMs = 0))
        assertEquals(true, CallEndPolicy.rejectedRecently(nowMs = 100_000, rejectedAtMs = 95_000))
        assertEquals(false, CallEndPolicy.rejectedRecently(nowMs = 200_000, rejectedAtMs = 95_000))
    }
}

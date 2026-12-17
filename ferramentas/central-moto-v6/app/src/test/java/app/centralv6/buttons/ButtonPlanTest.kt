package app.centralv6.buttons

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Test

class ButtonPlanTest {
    @Test fun seisBotoesTresToquesCada() {
        assertEquals(18, ButtonPlan.steps.size)
        assertEquals(Step("Telefone", Gesture.TAP), ButtonPlan.steps.first())
        assertEquals(Step("FM", Gesture.HOLD), ButtonPlan.steps.last())
    }

    @Test fun pedidoFaladoSemSimbolos() {
        assertEquals("Botão telefone: dê um toque curto.", ButtonPlan.prompt(0))
        assertEquals("Botão volume mais: dê dois toques rápidos.", ButtonPlan.prompt(4))
        assertEquals("Botão A: segure por dois segundos e solte.", ButtonPlan.prompt(11))
    }

    @Test fun teclaRecebidaViraSinal() {
        assertEquals(Signal.PLAY_PAUSE, ButtonPlan.signalForKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE))
        assertEquals(Signal.PLAY_PAUSE, ButtonPlan.signalForKey(KeyEvent.KEYCODE_HEADSETHOOK))
        assertEquals(Signal.NEXT, ButtonPlan.signalForKey(KeyEvent.KEYCODE_MEDIA_NEXT))
        assertEquals(Signal.PREVIOUS, ButtonPlan.signalForKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS))
        assertEquals(Signal.OTHER_KEY, ButtonPlan.signalForKey(KeyEvent.KEYCODE_A))
    }

    @Test fun descricaoDoResultado() {
        assertEquals("Nada chega ao celular", ButtonPlan.describe(emptyList()))
        assertEquals("Tocar/pausar ×2, Próxima música", ButtonPlan.describe(listOf(Signal.PLAY_PAUSE, Signal.PLAY_PAUSE, Signal.NEXT)))
        assertEquals("Nada chegou ao celular.", ButtonPlan.spokenResult(emptyList()))
        assertEquals("Chegou: tocar ou pausar e próxima música.", ButtonPlan.spokenResult(listOf(Signal.PLAY_PAUSE, Signal.PLAY_PAUSE, Signal.NEXT)))
    }

    @Test fun guardaELeDeVolta() {
        val r = listOf(
            StepResult(Step("Telefone", Gesture.TAP), listOf(Signal.PLAY_PAUSE)),
            StepResult(Step("Telefone", Gesture.HOLD), listOf(Signal.ASSISTANT)),
            StepResult(Step("A", Gesture.TAP), emptyList()),
            StepResult(Step("Volume +", Gesture.HOLD), listOf(Signal.VOLUME_UP, Signal.NEXT)),
        )
        assertEquals(r, ButtonPlan.decode(ButtonPlan.encode(r)))
        assertEquals(emptyList<StepResult>(), ButtonPlan.decode(null))
        // Linha estragada ou de versão futura: ignora a linha, não o resto.
        assertEquals(listOf(r[0]), ButtonPlan.decode("lixo\nTelefone|TAP|PLAY_PAUSE,NAO_EXISTE\nX|TAP|NEXT"))
    }

    @Test fun testeParadoNoMeioNaoApagaATabela() {
        val antigo = ButtonPlan.steps.map { StepResult(it, listOf(Signal.PLAY_PAUSE)) }
        val novo = listOf(StepResult(Step("Telefone", Gesture.TAP), listOf(Signal.NEXT)))
        val junto = ButtonPlan.merge(antigo, novo)
        assertEquals(18, junto.size)
        assertEquals(listOf(Signal.NEXT), junto.first().signals)
        assertEquals(listOf(Signal.PLAY_PAUSE), junto[1].signals)
        // Tabela vazia: fica só o que foi testado, na ordem dos passos.
        val dois = listOf(StepResult(Step("FM", Gesture.TAP), emptyList()), StepResult(Step("Telefone", Gesture.HOLD), listOf(Signal.ASSISTANT)))
        assertEquals(listOf(dois[1], dois[0]), ButtonPlan.merge(emptyList(), dois))
    }
}

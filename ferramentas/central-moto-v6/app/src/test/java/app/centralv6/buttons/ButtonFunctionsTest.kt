package app.centralv6.buttons

import app.centralv6.voice.Command
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ButtonFunctionsTest {
    @Test fun tocarPausarETocarOuPausarSaoOMesmoBotao() {
        assertEquals(ButtonSlot.TOGGLE, ButtonFunctions.slotFor(Signal.PLAY_PAUSE))
        assertEquals(ButtonSlot.TOGGLE, ButtonFunctions.slotFor(Signal.PLAY))
        assertEquals(ButtonSlot.TOGGLE, ButtonFunctions.slotFor(Signal.PAUSE))
        assertEquals(ButtonSlot.NEXT, ButtonFunctions.slotFor(Signal.NEXT))
        assertEquals(ButtonSlot.ASSISTANT, ButtonFunctions.slotFor(Signal.ASSISTANT))
    }

    @Test fun volumeERediscagemNaoSaoConfiguraveis() {
        assertNull(ButtonFunctions.slotFor(Signal.VOLUME_UP))
        assertNull(ButtonFunctions.slotFor(Signal.VOLUME_DOWN))
        assertNull(ButtonFunctions.slotFor(Signal.REDIAL))
        assertNull(ButtonFunctions.slotFor(Signal.OTHER_KEY))
    }

    @Test fun guardaSoOQueNaoENormal() {
        val map = mapOf(
            ButtonSlot.TOGGLE to ButtonAction.BATTERY,
            ButtonSlot.NEXT to ButtonAction.ASSISTANT,
            ButtonSlot.PREVIOUS to ButtonAction.DEFAULT,
        )
        val text = ButtonFunctions.encode(map)
        assertEquals("TOGGLE=BATTERY;NEXT=ASSISTANT", text)
        assertEquals(map - ButtonSlot.PREVIOUS, ButtonFunctions.decode(text))
    }

    @Test fun textoEstragadoOuDeVersaoFuturaEIgnorado() {
        assertEquals(emptyMap<ButtonSlot, ButtonAction>(), ButtonFunctions.decode(null))
        assertEquals(emptyMap<ButtonSlot, ButtonAction>(), ButtonFunctions.decode(""))
        assertEquals(
            mapOf(ButtonSlot.NEXT to ButtonAction.PLAYLIST),
            ButtonFunctions.decode("lixo;TOGGLE=VOAR;BOTAO_NOVO=BATTERY;NEXT=PLAYLIST;PREVIOUS=DEFAULT;A=B=C"),
        )
    }

    @Test fun toqueDuploSoEsperaQuandoTemFuncao() {
        assertFalse(ButtonFunctions.wantsDouble(emptyMap()))
        assertFalse(ButtonFunctions.wantsDouble(mapOf(ButtonSlot.TOGGLE_DOUBLE to ButtonAction.DEFAULT)))
        assertFalse(ButtonFunctions.wantsDouble(mapOf(ButtonSlot.TOGGLE to ButtonAction.ASSISTANT)))
        assertTrue(ButtonFunctions.wantsDouble(mapOf(ButtonSlot.TOGGLE_DOUBLE to ButtonAction.ASSISTANT)))
    }

    @Test fun funcaoViraComandoDoAssistente() {
        assertEquals(Command.Pause, ButtonFunctions.commandFor(ButtonAction.PLAY_PAUSE, roadModeOn = true, playing = true))
        assertEquals(Command.Play, ButtonFunctions.commandFor(ButtonAction.PLAY_PAUSE, roadModeOn = true, playing = false))
        assertEquals(Command.RoadMode(false), ButtonFunctions.commandFor(ButtonAction.ROAD_MODE, roadModeOn = true, playing = false))
        assertEquals(Command.RoadMode(true), ButtonFunctions.commandFor(ButtonAction.ROAD_MODE, roadModeOn = false, playing = false))
        assertEquals(Command.PlaySearch(null, playlist = true), ButtonFunctions.commandFor(ButtonAction.PLAYLIST, false, false))
        assertEquals(Command.Battery, ButtonFunctions.commandFor(ButtonAction.BATTERY, false, false))
        assertNull(ButtonFunctions.commandFor(ButtonAction.ASSISTANT, false, false))
        assertNull(ButtonFunctions.commandFor(ButtonAction.DEFAULT, false, false))
        assertNull(ButtonFunctions.commandFor(ButtonAction.NOTHING, false, false))
    }

    @Test fun funcoesDeMusicaNaoAbremOMicrofone() {
        assertTrue(ButtonFunctions.isMusicOnly(ButtonAction.NEXT))
        assertTrue(ButtonFunctions.isMusicOnly(ButtonAction.VOLUME_UP))
        assertFalse(ButtonFunctions.isMusicOnly(ButtonAction.BATTERY))
        assertFalse(ButtonFunctions.isMusicOnly(ButtonAction.PLAYLIST))
        assertFalse(ButtonFunctions.isMusicOnly(ButtonAction.ASSISTANT))
    }

    @Test fun telaMostraQualBotaoMandaCadaSinal() {
        val tap = Step("Telefone", Gesture.TAP)
        val double = Step("Telefone", Gesture.DOUBLE)
        val fm = Step("FM", Gesture.HOLD)
        val results = listOf(
            StepResult(tap, listOf(Signal.PLAY_PAUSE)),
            StepResult(double, listOf(Signal.PAUSE, Signal.PLAY)),
            StepResult(fm, listOf(Signal.NEXT)),
            StepResult(Step("A", Gesture.TAP), emptyList()),
        )
        assertEquals(listOf(tap), ButtonFunctions.seenBy(results, ButtonSlot.TOGGLE))
        assertEquals(listOf(double), ButtonFunctions.seenBy(results, ButtonSlot.TOGGLE_DOUBLE))
        assertEquals(listOf(fm), ButtonFunctions.seenBy(results, ButtonSlot.NEXT))
        assertEquals(emptyList<Step>(), ButtonFunctions.seenBy(results, ButtonSlot.PREVIOUS))
    }

    @Test fun textoDoNormalDizOQueAcontece() {
        assertEquals("Normal: abre o assistente", ButtonFunctions.actionLabel(ButtonSlot.ASSISTANT, ButtonAction.DEFAULT))
        assertEquals("Normal: próxima música no app de música", ButtonFunctions.actionLabel(ButtonSlot.NEXT, ButtonAction.DEFAULT))
        assertEquals("Dizer a bateria do celular", ButtonFunctions.actionLabel(ButtonSlot.NEXT, ButtonAction.BATTERY))
    }

    @Test fun cadaBotaoDoTesteViraUmSinal() {
        // O teste de verdade no V6 Plus Riders: B duplo manda um Pausar, B segurar manda dois.
        assertEquals(ButtonSlot.TOGGLE, ButtonFunctions.slotForResult(listOf(Signal.PAUSE)))
        assertEquals(ButtonSlot.TOGGLE_DOUBLE, ButtonFunctions.slotForResult(listOf(Signal.PAUSE, Signal.PAUSE)))
        assertEquals(ButtonSlot.NEXT, ButtonFunctions.slotForResult(listOf(Signal.VOLUME_DOWN, Signal.NEXT)))
        assertNull(ButtonFunctions.slotForResult(listOf(Signal.VOLUME_DOWN)))
        assertNull(ButtonFunctions.slotForResult(emptyList()))
        assertEquals("Não chega ao celular: o capacete usa só para ele.", ButtonFunctions.whyNotConfigurable(emptyList()))
        assertEquals(
            "Muda o volume: o Android faz antes do app, não dá para trocar.",
            ButtonFunctions.whyNotConfigurable(listOf(Signal.VOLUME_DOWN)),
        )
    }

    @Test fun botaoQueMandaDoisPausarEsperaOSegundo() {
        val b = listOf(
            StepResult(Step("B", Gesture.DOUBLE), listOf(Signal.PAUSE)),
            StepResult(Step("B", Gesture.HOLD), listOf(Signal.PAUSE, Signal.PAUSE)),
        )
        assertTrue(ButtonFunctions.doubleSeen(b))
        assertFalse(ButtonFunctions.doubleSeen(b.take(1)))
        assertTrue(ButtonFunctions.wantsDouble(emptyMap(), doubleSeen = true))
        assertFalse(ButtonFunctions.wantsDouble(emptyMap(), doubleSeen = false))
    }
}

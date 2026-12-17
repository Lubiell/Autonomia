package app.centralv6.buttons

import app.centralv6.voice.Command

/**
 * Sinais que dá para configurar. Tocar, Pausar e Tocar/pausar viram um só: o capacete manda um ou
 * outro conforme o estado da música, mas para quem aperta é o mesmo botão.
 */
enum class ButtonSlot(val label: String) {
    TOGGLE("Tocar/pausar"),
    TOGGLE_DOUBLE("Tocar/pausar, dois toques rápidos"),
    NEXT("Próxima música"),
    PREVIOUS("Música anterior"),
    FAST_FORWARD("Avançar música"),
    REWIND("Voltar música"),
    STOP("Parar música"),
    ASSISTANT("Assistente de voz (segurar o telefone)"),
}

/** O que fazer quando o sinal chega. [DEFAULT] = o de sempre (repassa ao app de música, ou abre o assistente). */
enum class ButtonAction(val label: String) {
    DEFAULT("Normal"),
    ASSISTANT("Abrir o assistente de voz"),
    PLAY_PAUSE("Tocar/pausar a música"),
    NEXT("Próxima música"),
    PREVIOUS("Música anterior"),
    PLAYLIST("Tocar playlist (pergunta qual)"),
    NOW_PLAYING("Dizer que música está tocando"),
    BATTERY("Dizer a bateria do celular"),
    ROAD_MODE("Ligar/desligar o modo estrada"),
    VOLUME_UP("Aumentar o volume"),
    VOLUME_DOWN("Diminuir o volume"),
    NOTHING("Não fazer nada"),
}

object ButtonFunctions {
    /** Janela do toque duplo de Tocar/pausar (só vale quando o toque duplo tem função própria). */
    const val DOUBLE_TAP_MS = 450L

    fun slotFor(signal: Signal): ButtonSlot? = when (signal) {
        Signal.PLAY_PAUSE, Signal.PLAY, Signal.PAUSE -> ButtonSlot.TOGGLE
        Signal.NEXT -> ButtonSlot.NEXT
        Signal.PREVIOUS -> ButtonSlot.PREVIOUS
        Signal.FAST_FORWARD -> ButtonSlot.FAST_FORWARD
        Signal.REWIND -> ButtonSlot.REWIND
        Signal.STOP -> ButtonSlot.STOP
        Signal.ASSISTANT -> ButtonSlot.ASSISTANT
        // Volume e rediscagem o próprio Android/capacete fazem antes de nós; outras teclas não têm uso.
        Signal.VOLUME_UP, Signal.VOLUME_DOWN, Signal.REDIAL, Signal.OTHER_KEY -> null
    }

    /** Texto do "Normal" de cada sinal. */
    fun defaultLabel(slot: ButtonSlot): String = when (slot) {
        ButtonSlot.ASSISTANT -> "Normal: abre o assistente"
        ButtonSlot.TOGGLE_DOUBLE -> "Normal: dois tocar/pausar"
        else -> "Normal: ${slot.label.lowercase()} no app de música"
    }

    fun actionLabel(slot: ButtonSlot, action: ButtonAction): String =
        if (action == ButtonAction.DEFAULT) defaultLabel(slot) else action.label

    /**
     * Espera o 2º tocar/pausar (até [DOUBLE_TAP_MS]) se o toque duplo tem função própria, ou se o teste
     * mostrou um botão que manda dois de uma vez ([doubleSeen]): senão um aperto rodaria a função duas vezes.
     */
    fun wantsDouble(map: Map<ButtonSlot, ButtonAction>, doubleSeen: Boolean = false): Boolean =
        doubleSeen || (map[ButtonSlot.TOGGLE_DOUBLE] ?: ButtonAction.DEFAULT) != ButtonAction.DEFAULT

    /** O mesmo sinal de novo dentro deste tempo, depois de rodar uma função que fala ou abre o microfone, é o mesmo aperto. */
    const val REPEAT_MS = 1_200L

    /**
     * Comando do assistente que faz a função (null = não é comando: abrir o assistente, o normal ou nada).
     * [roadModeOn] e [playing] são o estado na hora do aperto (para alternar).
     */
    fun commandFor(action: ButtonAction, roadModeOn: Boolean, playing: Boolean): Command? = when (action) {
        ButtonAction.PLAY_PAUSE -> if (playing) Command.Pause else Command.Play
        ButtonAction.NEXT -> Command.Next
        ButtonAction.PREVIOUS -> Command.Previous
        ButtonAction.PLAYLIST -> Command.PlaySearch(null, playlist = true)
        ButtonAction.NOW_PLAYING -> Command.NowPlaying
        ButtonAction.BATTERY -> Command.Battery
        ButtonAction.ROAD_MODE -> Command.RoadMode(!roadModeOn)
        ButtonAction.VOLUME_UP -> Command.VolumeUp
        ButtonAction.VOLUME_DOWN -> Command.VolumeDown
        ButtonAction.DEFAULT, ButtonAction.ASSISTANT, ButtonAction.NOTHING -> null
    }

    /** Funções que só mexem na música: rodam na hora, sem falar e sem abrir o microfone. */
    fun isMusicOnly(action: ButtonAction) = action in setOf(
        ButtonAction.PLAY_PAUSE, ButtonAction.NEXT, ButtonAction.PREVIOUS, ButtonAction.VOLUME_UP, ButtonAction.VOLUME_DOWN,
    )

    /**
     * O sinal configurável que um botão/gesto do teste manda: o celular não sabe qual botão foi
     * apertado, só o sinal. Dois ou mais tocar/pausar no mesmo aperto = [ButtonSlot.TOGGLE_DOUBLE].
     * null = nada que o app consiga usar (não chega, ou é volume, que o Android trata antes).
     */
    fun slotForResult(signals: List<Signal>): ButtonSlot? {
        if (signals.count { slotFor(it) == ButtonSlot.TOGGLE } >= 2) return ButtonSlot.TOGGLE_DOUBLE
        return signals.firstNotNullOfOrNull { slotFor(it) }
    }

    /** Por que um botão/gesto do teste não dá para configurar (quando [slotForResult] é null). */
    fun whyNotConfigurable(signals: List<Signal>): String = when {
        signals.isEmpty() -> "Não chega ao celular: o capacete usa só para ele."
        signals.all { it == Signal.VOLUME_UP || it == Signal.VOLUME_DOWN } -> "Muda o volume: o Android faz antes do app, não dá para trocar."
        signals.all { it == Signal.REDIAL } -> "Liga para o último número: não dá para trocar."
        else -> "O app não consegue usar este sinal."
    }

    /** Quais botões/gestos do teste mandam esse sinal (dividem a mesma função). */
    fun seenBy(results: List<StepResult>, slot: ButtonSlot): List<Step> =
        results.filter { slotForResult(it.signals) == slot }.map { it.step }

    /** O teste viu algum aperto que manda dois tocar/pausar: os dois têm que virar um aperto só. */
    fun doubleSeen(results: List<StepResult>): Boolean = results.any { slotForResult(it.signals) == ButtonSlot.TOGGLE_DOUBLE }

    /** Guarda só o que não é o normal: "TOGGLE=BATTERY;NEXT=ASSISTANT". */
    fun encode(map: Map<ButtonSlot, ButtonAction>): String =
        ButtonSlot.entries.mapNotNull { s -> map[s]?.takeIf { it != ButtonAction.DEFAULT }?.let { "${s.name}=${it.name}" } }
            .joinToString(";")

    /** Ignora pedaços estragados ou de versões futuras. */
    fun decode(text: String?): Map<ButtonSlot, ButtonAction> {
        if (text.isNullOrBlank()) return emptyMap()
        return text.split(";").mapNotNull { part ->
            val (s, a) = part.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
            val slot = ButtonSlot.entries.firstOrNull { it.name == s.trim() } ?: return@mapNotNull null
            val action = ButtonAction.entries.firstOrNull { it.name == a.trim() } ?: return@mapNotNull null
            (slot to action).takeIf { action != ButtonAction.DEFAULT }
        }.toMap()
    }
}

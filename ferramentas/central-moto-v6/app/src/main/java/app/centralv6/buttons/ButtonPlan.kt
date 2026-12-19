package app.centralv6.buttons

import android.view.KeyEvent

/** O que um aperto de botão do capacete faz chegar ao celular (pelos perfis Bluetooth padrão). */
enum class Signal(val label: String, val spoken: String) {
    PLAY_PAUSE("Tocar/pausar", "tocar ou pausar"),
    PLAY("Tocar", "tocar"),
    PAUSE("Pausar", "pausar"),
    NEXT("Próxima música", "próxima música"),
    PREVIOUS("Música anterior", "música anterior"),
    STOP("Parar música", "parar música"),
    FAST_FORWARD("Avançar música", "avançar música"),
    REWIND("Voltar música", "voltar música"),
    VOLUME_UP("Volume +", "volume mais"),
    VOLUME_DOWN("Volume −", "volume menos"),
    ASSISTANT("Assistente de voz", "assistente de voz"),
    REDIAL("Ligou para o último número", "ligação para o último número"),
    OTHER_KEY("Outra tecla de mídia", "outra tecla"),
}

enum class Gesture(val label: String, val instruction: String) {
    TAP("toque curto", "dê um toque curto"),
    DOUBLE("toque duplo", "dê dois toques rápidos"),
    HOLD("segurar 2 s", "segure por dois segundos e solte"),
}

data class Step(val button: String, val gesture: Gesture)

/** Resultado de um passo: os sinais que chegaram (vazio = nada chegou ao celular). */
data class StepResult(val step: Step, val signals: List<Signal>)

/**
 * Teste dos botões do V6 Plus: a ordem dos passos, como ler a tecla recebida, o texto do
 * resultado e como guardar. Sem Android (fora as constantes de tecla), para dar para testar.
 */
object ButtonPlan {
    /**
     * Botões do painel do V6 Plus Riders, na ordem em que estão no aparelho: coluna da esquerda
     * (B, telefone, C), do meio (volume −, botão do meio, volume +) e da direita (E, moto, D).
     */
    val buttons = listOf("B", "Telefone", "C", "Volume −", "Meio", "Volume +", "E", "Moto", "D")

    val steps: List<Step> = buttons.flatMap { b -> Gesture.entries.map { Step(b, it) } }

    /** B, C, D e E são do intercomunicador (parear e conectar com outro capacete), não de música. */
    private val intercomButtons = setOf("B", "C", "D", "E")

    fun isIntercom(button: String) = button in intercomButtons

    /**
     * O que chega por um botão do intercomunicador não é tecla: é o intercom mexendo no som do celular
     * (baixa o volume, pausa a música) ao conectar ou desconectar. null = não é desses botões.
     */
    fun intercomNote(button: String): String? = if (!isIntercom(button)) null else
        "$button é botão do intercomunicador (conecta com o capacete $button). O que chega é o intercom mexendo no som " +
            "do celular, não um botão de música."

    private val spokenButton = mapOf(
        "Volume +" to "volume mais", "Volume −" to "volume menos", "Telefone" to "telefone",
        "Meio" to "do meio, entre o menos e o mais", "Moto" to "da moto",
    )

    fun prompt(index: Int): String {
        val s = steps[index]
        return "Botão ${spokenButton[s.button] ?: s.button}: ${s.gesture.instruction}."
    }

    fun signalForKey(keyCode: Int): Signal = when (keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> Signal.PLAY_PAUSE
        KeyEvent.KEYCODE_MEDIA_PLAY -> Signal.PLAY
        KeyEvent.KEYCODE_MEDIA_PAUSE -> Signal.PAUSE
        KeyEvent.KEYCODE_MEDIA_NEXT -> Signal.NEXT
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> Signal.PREVIOUS
        KeyEvent.KEYCODE_MEDIA_STOP -> Signal.STOP
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> Signal.FAST_FORWARD
        KeyEvent.KEYCODE_MEDIA_REWIND -> Signal.REWIND
        KeyEvent.KEYCODE_VOLUME_UP -> Signal.VOLUME_UP
        KeyEvent.KEYCODE_VOLUME_DOWN -> Signal.VOLUME_DOWN
        else -> Signal.OTHER_KEY
    }

    /** "Tocar/pausar ×2, Próxima música" ou "Nada chega ao celular". */
    fun describe(signals: List<Signal>): String {
        if (signals.isEmpty()) return "Nada chega ao celular"
        return signals.groupingBy { it }.eachCount().entries.joinToString(", ") { (s, n) -> if (n > 1) "${s.label} ×$n" else s.label }
    }

    /** O que falar depois de cada passo. */
    fun spokenResult(signals: List<Signal>): String =
        if (signals.isEmpty()) "Nada chegou ao celular."
        else "Chegou: " + signals.distinct().joinToString(" e ") { it.spoken } + "."

    /** Junta um teste novo (talvez parcial) à tabela guardada: o passo refeito vale; os outros ficam; na ordem dos passos. */
    fun merge(old: List<StepResult>, new: List<StepResult>): List<StepResult> {
        val byStep = old.associateBy { it.step } + new.associateBy { it.step }
        return steps.mapNotNull { byStep[it] }
    }

    /** Uma linha por passo: "Telefone|TAP|PLAY_PAUSE,PLAY_PAUSE". */
    fun encode(results: List<StepResult>): String =
        results.joinToString("\n") { r -> "${r.step.button}|${r.step.gesture.name}|${r.signals.joinToString(",") { it.name }}" }

    fun decode(text: String?): List<StepResult> = text.orEmpty().lines().mapNotNull { line ->
        val parts = line.split('|')
        if (parts.size != 3) return@mapNotNull null
        val gesture = Gesture.entries.firstOrNull { it.name == parts[1] } ?: return@mapNotNull null
        if (parts[0] !in buttons) return@mapNotNull null
        val signals = parts[2].split(',').filter { it.isNotEmpty() }.mapNotNull { n -> Signal.entries.firstOrNull { it.name == n } }
        StepResult(Step(parts[0], gesture), signals)
    }
}

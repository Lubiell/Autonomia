package app.centralv6.speech

/**
 * Como o assistente fala. No Modo estrada (vento e barulho do motor): voz mais lenta,
 * música pausada (em vez de só abaixada) enquanto ele fala e um bipe antes de ouvir.
 */
data class SpeechStyle(val rate: Float, val pauseMusic: Boolean, val beepBeforeListening: Boolean) {
    companion object {
        fun of(roadMode: Boolean) =
            if (roadMode) SpeechStyle(rate = 0.85f, pauseMusic = true, beepBeforeListening = true)
            else SpeechStyle(rate = 1.0f, pauseMusic = false, beepBeforeListening = false)
    }
}

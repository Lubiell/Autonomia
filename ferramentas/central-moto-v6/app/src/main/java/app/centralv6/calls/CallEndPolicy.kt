package app.centralv6.calls

/** Decisões ao fim de uma ligação, sem Android, para dar para testar. */
object CallEndPolicy {
    enum class Prev { IDLE, RINGING, OFFHOOK }

    data class Decision(val missedCall: Boolean, val resumeMusic: Boolean)

    /** Recusa feita pelo app vale por [windowMs]; depois disso não esconde chamada perdida. */
    fun rejectedRecently(nowMs: Long, rejectedAtMs: Long, windowMs: Long = 60_000): Boolean =
        rejectedAtMs > 0 && nowMs - rejectedAtMs in 0..windowMs

    fun onIdle(prev: Prev, answered: Boolean, rejectedByUser: Boolean, resumeMusicAfterCall: Boolean, musicWasPlaying: Boolean) =
        Decision(
            missedCall = prev == Prev.RINGING && !answered && !rejectedByUser,
            resumeMusic = prev != Prev.IDLE && resumeMusicAfterCall && musicWasPlaying,
        )
}

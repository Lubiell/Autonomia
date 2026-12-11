package app.centralv6.core

/**
 * Decide quando avisar bateria fraca do celular: uma vez por limite cruzado,
 * só descarregando, e rearma quando o celular volta a carregar.
 */
class BatteryAlertPolicy(private val thresholds: List<Int> = listOf(20, 10, 5)) {
    private val announced = mutableSetOf<Int>()

    /** Devolve o limite cruzado agora (para anunciar) ou null. */
    fun onLevel(percent: Int, charging: Boolean): Int? {
        if (charging) {
            announced.clear()
            return null
        }
        val crossed = thresholds.filter { percent <= it && it !in announced }
        if (crossed.isEmpty()) return null
        announced.addAll(crossed)
        return crossed.min()
    }
}

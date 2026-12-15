package app.centralv6.update

/**
 * Regras da atualização automática, sem Android, para dar para testar.
 * As versões vêm das "releases" públicas do repositório, com tag central-v6-<versionCode>
 * e o APK no arquivo central-v6.apk. O CI só publica APK assinado com a chave fixa.
 */
object UpdatePolicy {
    const val REPO = "Lubiell/Autonomia"
    const val TAG_PREFIX = "central-v6-"
    const val ASSET = "central-v6.apk"
    const val RELEASES_URL = "https://api.github.com/repos/$REPO/releases?per_page=100"
    const val DOWNLOAD_PREFIX = "https://github.com/$REPO/releases/download/$TAG_PREFIX"
    /** Ao abrir o app, no máximo uma consulta a cada 6 h (o agendamento roda a cada 12 h). */
    const val MIN_INTERVAL_MS = 6 * 60 * 60 * 1000L

    data class Asset(val name: String, val url: String)
    data class RawRelease(val tag: String, val draft: Boolean, val prerelease: Boolean, val assets: List<Asset>)
    data class Release(val versionCode: Int, val apkUrl: String)

    private val tagRe = Regex("^" + Regex.escape(TAG_PREFIX) + "(\\d+)$")

    private val testSourceRe = Regex("""^http://10\.0\.2\.2(:\d{1,5})?$""")

    /** Endereço de teste aceito só se for o computador do emulador (10.0.2.2). */
    fun isTestSource(url: String): Boolean = testSourceRe.matches(url)

    fun versionFromTag(tag: String): Int? = tagRe.find(tag)?.groupValues?.get(1)?.toIntOrNull()

    /**
     * A versão mais nova que a instalada, ou null. Só aceita APK baixado do próprio repositório
     * ([downloadPrefix]); rascunho e pré-versão ficam de fora.
     */
    fun newest(releases: List<RawRelease>, currentCode: Int, downloadPrefix: String = DOWNLOAD_PREFIX): Release? =
        releases.asSequence()
            .filter { !it.draft && !it.prerelease }
            .mapNotNull { r ->
                val code = versionFromTag(r.tag) ?: return@mapNotNull null
                val url = r.assets.firstOrNull { it.name == ASSET }?.url ?: return@mapNotNull null
                if (code > currentCode && url.startsWith(downloadPrefix)) Release(code, url) else null
            }
            .maxByOrNull { it.versionCode }

    /** Consulta agora? Nunca com o Modo viagem ligado; pedido pela tela ([force]) ignora o intervalo. */
    fun shouldCheck(nowMs: Long, lastCheckMs: Long, riding: Boolean, autoUpdate: Boolean, force: Boolean): Boolean = when {
        riding -> false
        force -> true
        !autoUpdate -> false
        lastCheckMs <= 0L || nowMs < lastCheckMs -> true // relógio voltou: consulta
        else -> nowMs - lastCheckMs >= MIN_INTERVAL_MS
    }
}

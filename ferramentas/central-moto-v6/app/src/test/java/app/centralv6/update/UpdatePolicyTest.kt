package app.centralv6.update

import app.centralv6.update.UpdatePolicy.Asset
import app.centralv6.update.UpdatePolicy.RawRelease
import app.centralv6.update.UpdatePolicy.Release
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UpdatePolicyTest {
    private fun rel(code: Int, draft: Boolean = false, pre: Boolean = false, asset: String = "central-v6.apk", url: String? = null) =
        RawRelease("central-v6-$code", draft, pre, listOf(Asset(asset, url ?: "${UpdatePolicy.DOWNLOAD_PREFIX}$code/$asset")))

    @Test fun pegaAMaisNovaQueAInstalada() {
        val r = UpdatePolicy.newest(listOf(rel(140), rel(152), rel(149)), currentCode = 145)
        assertEquals(Release(152, "${UpdatePolicy.DOWNLOAD_PREFIX}152/central-v6.apk"), r)
    }

    @Test fun nadaNovo() {
        assertNull(UpdatePolicy.newest(listOf(rel(140), rel(145)), currentCode = 145))
        assertNull(UpdatePolicy.newest(emptyList(), currentCode = 1))
    }

    @Test fun ignoraRascunhoPreVersaoOutrosAppsESemApk() {
        val outras = listOf(
            rel(200, draft = true),
            rel(201, pre = true),
            rel(202, asset = "outro.apk"),
            RawRelease("v1.0", false, false, listOf(Asset("central-v6.apk", "${UpdatePolicy.DOWNLOAD_PREFIX}x/central-v6.apk"))),
            RawRelease("central-v6-abc", false, false, emptyList()),
        )
        assertNull(UpdatePolicy.newest(outras, currentCode = 1))
    }

    @Test fun soBaixaDoProprioRepositorio() {
        assertNull(UpdatePolicy.newest(listOf(rel(300, url = "https://exemplo.com/central-v6.apk")), currentCode = 1))
        assertNull(UpdatePolicy.newest(listOf(rel(300, url = "http://github.com/Lubiell/Autonomia/releases/download/central-v6-300/central-v6.apk")), currentCode = 1))
    }

    @Test fun versaoDaTag() {
        assertEquals(152, UpdatePolicy.versionFromTag("central-v6-152"))
        assertNull(UpdatePolicy.versionFromTag("central-v6-152-beta"))
        assertNull(UpdatePolicy.versionFromTag("v152"))
    }

    @Test fun quandoConsultar() {
        val h = 60 * 60 * 1000L
        assertEquals(true, UpdatePolicy.shouldCheck(10 * h, 0, riding = false, autoUpdate = true, force = false))
        assertEquals(false, UpdatePolicy.shouldCheck(10 * h, 9 * h, riding = false, autoUpdate = true, force = false))
        assertEquals(true, UpdatePolicy.shouldCheck(16 * h, 9 * h, riding = false, autoUpdate = true, force = false))
        assertEquals(true, UpdatePolicy.shouldCheck(10 * h, 9 * h, riding = false, autoUpdate = true, force = true))
        // Nunca rodando, nem pedindo pela tela.
        assertEquals(false, UpdatePolicy.shouldCheck(16 * h, 0, riding = true, autoUpdate = true, force = true))
        // Desligado nas configurações: só pela tela.
        assertEquals(false, UpdatePolicy.shouldCheck(16 * h, 0, riding = false, autoUpdate = false, force = false))
        assertEquals(true, UpdatePolicy.shouldCheck(16 * h, 0, riding = false, autoUpdate = false, force = true))
        // Relógio voltou.
        assertEquals(true, UpdatePolicy.shouldCheck(5 * h, 9 * h, riding = false, autoUpdate = true, force = false))
    }

    @Test fun enderecoDeTesteSoDoEmulador() {
        assertEquals(true, UpdatePolicy.isTestSource("http://10.0.2.2:8765"))
        assertEquals(true, UpdatePolicy.isTestSource("http://10.0.2.2"))
        assertEquals(false, UpdatePolicy.isTestSource("http://10.0.2.2.exemplo.com"))
        assertEquals(false, UpdatePolicy.isTestSource("http://10.0.2.2:8765@exemplo.com"))
        assertEquals(false, UpdatePolicy.isTestSource("https://exemplo.com"))
        assertEquals(false, UpdatePolicy.isTestSource("http://192.168.0.10:8765"))
    }
}

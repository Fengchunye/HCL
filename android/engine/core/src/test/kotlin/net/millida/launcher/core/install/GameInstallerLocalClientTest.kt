package net.millida.launcher.core.install

import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import net.millida.launcher.core.GameLayout
import net.millida.launcher.core.http.Downloader
import net.millida.launcher.core.mojang.HostProfile
import net.millida.launcher.core.mojang.VersionResolver
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class GameInstallerLocalClientTest {
    @Test
    fun importedProfileWithoutClientDownloadUsesItsLocalJar() = runBlocking {
        withLayout { layout ->
            writeImportedProfile(layout, withJar = true)
            val installer = installer(layout)

            val version = installer.install("imported-forge")

            assertEquals("imported-forge", version.id)
            assertEquals("imported-forge", version.jarVersionId)
        }
    }

    @Test
    fun importedProfileWithoutLocalJarStillFails() = runBlocking {
        withLayout { layout ->
            writeImportedProfile(layout, withJar = false)
            val installer = installer(layout)

            assertFailsWith<IOException> { installer.install("imported-forge") }
        }
    }

    private fun installer(layout: GameLayout): GameInstaller =
        GameInstaller(
            layout,
            Downloader(),
            VersionResolver(layout, Downloader(), HostProfile.WINDOWS_X64),
        )

    private fun writeImportedProfile(layout: GameLayout, withJar: Boolean) {
        // A fresh cache keeps the resolver offline while it checks the local JSON.
        layout.ensure()
        layout.caches.resolve("version_manifest_v2.json").writeText(
            """{"latest":{"release":"","snapshot":""},"versions":[]}""",
        )
        val id = "imported-forge"
        layout.versionDir(id).mkdirs()
        layout.versionJson(id).writeText(
            """{"id":"$id","mainClass":"net.minecraft.launchwrapper.Launch","libraries":[]}""",
        )
        if (withJar) {
            layout.versionJar(id).writeBytes(byteArrayOf(1, 2, 3))
        }
    }

    private suspend fun withLayout(block: suspend (GameLayout) -> Unit) {
        val root = Files.createTempDirectory("hcl-local-client").toFile()
        try {
            block(GameLayout(root))
        } finally {
            root.deleteRecursively()
        }
    }
}

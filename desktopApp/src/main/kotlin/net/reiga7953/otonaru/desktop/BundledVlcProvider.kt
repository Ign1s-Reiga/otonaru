package net.reiga7953.otonaru.desktop

import uk.co.caprica.vlcj.factory.discovery.provider.DiscoveryDirectoryProvider
import uk.co.caprica.vlcj.factory.discovery.provider.DiscoveryProviderPriority
import java.io.File

/**
 * 配布物に同梱した libvlc（Windows / macOS）を、インストール済みの VLC より先に vlcj に見つけさせる。
 * 置き場所は fetch-vlc.sh が作る appResources/<os>/vlc（Windows は直下、macOS は lib/ に本体）。
 */
class BundledVlcProvider : DiscoveryDirectoryProvider {
    private val dir = System.getProperty("compose.application.resources.dir")?.let { File(it, "vlc") }

    override fun priority() = DiscoveryProviderPriority.CONFIG_FILE + 1

    override fun directories(): Array<String> {
        val vlc = dir ?: return emptyArray()
        return arrayOf(File(vlc, "lib").takeIf { it.isDirectory }?.absolutePath ?: vlc.absolutePath)
    }

    override fun supported() = dir?.isDirectory == true
}

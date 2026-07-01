package com.miofeather.neoplay.api

import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.api.ServerReplayPluginManager.registerPlugin
import com.miofeather.neoplay.chunk.ChunkRecorder
import com.miofeather.neoplay.player.PlayerRecorder
import java.util.ServiceConfigurationError
import java.util.ServiceLoader

/**
 * Plugin manager that manages any plugins for Neoplay.
 *
 * Integrations may either call [registerPlugin] during their own
 * mod initialization, or expose a [ServerReplayPlugin] provider through
 * `META-INF/services/com.miofeather.neoplay.api.ServerReplayPlugin`.
 */
object ServerReplayPluginManager {
    internal val plugins = ArrayList<ServerReplayPlugin>()

    /**
     * This registers a [ServerReplayPlugin].
     *
     * Call this from your NeoForge mod initialization path if you
     * do not want to use Java's standard service provider discovery.
     *
     * @param plugin The plugin to register.
     */
    fun registerPlugin(plugin: ServerReplayPlugin) {
        if (this.plugins.none { it === plugin || it.javaClass == plugin.javaClass }) {
            this.plugins.add(plugin)
        }
    }

    internal fun startReplay(recorder: PlayerRecorder) {
        for (plugin in this.plugins) {
            plugin.onPlayerReplayStart(recorder)
        }
    }

    internal fun startReplay(recorder: ChunkRecorder) {
        for (plugin in this.plugins) {
            plugin.onChunkReplayStart(recorder)
        }
    }

    internal fun loadPlugins() {
        try {
            val loader = ServiceLoader.load(ServerReplayPlugin::class.java)
            var count = 0
            for (plugin in loader) {
                this.registerPlugin(plugin)
                count++
            }
            ServerReplay.logger.debug("Loaded $count external Neoplay plugin(s) from service providers")
        } catch (error: ServiceConfigurationError) {
            ServerReplay.logger.error("Failed to load Neoplay plugin service provider", error)
        }
    }
}

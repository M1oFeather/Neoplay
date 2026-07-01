package com.miofeather.neoplay.viewer

import net.minecraft.server.level.ServerPlayer
import java.nio.file.Path
import java.util.*

object ReplayViewers {
    private val viewers = LinkedHashMap<UUID, ReplayViewer>()

    @JvmStatic
    fun start(path: Path, player: ServerPlayer): ReplayViewer {
        val viewer = ReplayViewer(path, player.connection)
        try {
            viewer.start()
            this.viewers[player.uuid] = viewer
            return viewer
        } catch (throwable: Throwable) {
            viewer.close()
            throw throwable
        }
    }

    @JvmStatic
    fun remove(uuid: UUID): ReplayViewer? {
        return this.viewers.remove(uuid)
    }

    @JvmStatic
    fun viewers(): Collection<ReplayViewer> {
        return ArrayList(this.viewers.values)
    }
}

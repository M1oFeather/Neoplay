package com.miofeather.neoplay.http

import com.miofeather.neoplay.ServerReplay
import net.minecraft.server.MinecraftServer

object DownloadReplaysHttpInjector {
    fun createUrl(server: MinecraftServer, path: String): String {
        return ReplayHttpServer.createUrl(server, "/replay/download/$path")
    }
}

package com.miofeather.neoplay.http

import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.viewer.ReplayViewer

object DownloadPacksHttpInjector {
    fun createUrl(viewer: ReplayViewer, hash: String): String {
        val identity = System.identityHashCode(viewer)
        return ReplayHttpServer.createUrl(viewer.server, "/replay/packs/${identity}/$hash")
    }
}

package com.miofeather.neoplay.util

import com.miofeather.neoplay.ServerReplay
import java.io.IOException
import java.nio.file.Path
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.exists
import kotlin.io.path.name

object ReplayFileUtils {
    fun deleteCaches(location: Path) {
        val caches = location.parent.resolve(location.name + ".cache")
        try {
            if (caches.exists()) {
                @OptIn(ExperimentalPathApi::class)
                caches.deleteRecursively()
            }
        } catch (e: IOException) {
            ServerReplay.logger.warn("无法删除回放缓存 {}：{}", caches, e.message)
        }
    }
}

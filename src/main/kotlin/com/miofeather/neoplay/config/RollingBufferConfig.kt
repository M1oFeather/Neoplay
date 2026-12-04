package com.miofeather.neoplay.config

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RollingBufferConfig(
    @SerialName("seconds") val seconds: Int = 600,
    @SerialName("checkpoint_seconds") val checkpointSeconds: Int = 60,
    @SerialName("max_bytes_per_recorder") val maxBytesPerRecorder: Long = 64L * 1024 * 1024,
    @SerialName("min_free_disk_bytes") val minFreeDiskBytes: Long = 256L * 1024 * 1024,
    @SerialName("max_bytes_total") val maxBytesTotal: Long = 256L * 1024 * 1024,
) {
    fun validate() {
        require(minFreeDiskBytes >= 0)
        require(seconds in 1..3600 && checkpointSeconds in 1..seconds)
        require(maxBytesPerRecorder in 1024L..(1024L*1024*1024))
        require(maxBytesTotal >= maxBytesPerRecorder && maxBytesTotal <= 2L*1024*1024*1024)
    }
}

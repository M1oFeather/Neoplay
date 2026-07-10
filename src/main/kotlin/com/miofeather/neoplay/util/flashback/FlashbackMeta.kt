package com.miofeather.neoplay.util.flashback

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.config.serialization.UUIDSerializer
import net.minecraft.SharedConstants
import java.util.LinkedHashMap
import java.util.UUID

@Serializable
@OptIn(ExperimentalSerializationApi::class)
data class FlashbackMeta(
    @Serializable(UUIDSerializer::class)
    val uuid: UUID = UUID.randomUUID(),
    @EncodeDefault(Mode.ALWAYS)
    val name: String = "Unnamed",
    @EncodeDefault(Mode.ALWAYS)
    val version: String = SharedConstants.getCurrentVersion().name,
    @SerialName("world_name")
    @EncodeDefault(Mode.ALWAYS)
    val worldName: String = ServerReplay.config.worldName,
    @SerialName("data_version")
    @EncodeDefault(Mode.ALWAYS)
    val dataVersion: Int = SharedConstants.getCurrentVersion().dataVersion.version,
    @SerialName("protocol_version")
    @EncodeDefault(Mode.ALWAYS)
    val protocolVersion: Int = SharedConstants.getProtocolVersion(),
    @SerialName("total_ticks")
    @EncodeDefault(Mode.ALWAYS)
    val totalTicks: Int = 0,
    val markers: Map<String, FlashbackMarker> = mapOf(),
    @EncodeDefault(Mode.ALWAYS)
    val chunks: Map<String, ChunkMeta> = mapOf()
) {
    fun completeChunk(totalTicks: Int, chunkName: String): FlashbackMeta {
        val duration = totalTicks - this.totalTicks
        val copy = LinkedHashMap(this.chunks)
        copy[chunkName] = ChunkMeta(duration)
        return this.copy(totalTicks = totalTicks, chunks = copy)
    }

    @Serializable
    class ChunkMeta(
        val duration: Int,
        @Suppress("unused")
        @SerialName("forcePlayerSnapshot")
        @EncodeDefault(Mode.ALWAYS)
        val forcePlayerSnapshot: Boolean = false
    )
}

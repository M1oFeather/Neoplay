package com.miofeather.neoplay.writer

import com.miofeather.neoplay.recorder.ReplayRecorder
import com.miofeather.neoplay.util.DateTimeUtils
import com.miofeather.neoplay.writer.flashback.FlashbackWriter
import com.miofeather.neoplay.writer.replay_mod.ReplayModWriter
import net.minecraft.network.ProtocolInfo
import net.minecraft.network.protocol.Packet
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.level.ChunkPos
import java.nio.file.Path
import java.util.Collections
import java.util.IdentityHashMap
import java.util.concurrent.CompletableFuture
import kotlin.io.path.name
import kotlin.io.path.notExists

class CompositeReplayWriter(
    override val recorder: ReplayRecorder,
    private val writers: List<ReplayWriter>
) : ReplayWriter {
    init {
        require(this.writers.isNotEmpty()) { "Composite replay writer requires at least one delegate" }
    }

    private val packetTargets: MutableMap<Packet<*>, List<ReplayWriter>> =
        Collections.synchronizedMap(IdentityHashMap<Packet<*>, List<ReplayWriter>>())

    override val path: Path = this.writers.first().path

    override val recoveryPaths: Collection<Path>
        get() = this.writers.flatMap { it.recoveryPaths }

    override val closed: Boolean
        get() = this.writers.all { it.closed }

    override val markers: Int
        get() = this.writers.maxOf { it.markers }

    override val cacheChunksOnUnload: Boolean
        get() = this.writers.any { it.cacheChunksOnUnload }

    override val requiresLocalPlayerSpawn: Boolean
        get() = this.writers.any { it.requiresLocalPlayerSpawn }

    override val serverViewable: Boolean
        get() = this.writers.any { it.serverViewable }

    override fun tick() {
        for (writer in this.writers) {
            writer.tick()
        }
    }

    override fun prePacketRecord(packet: Packet<*>): Boolean {
        var hasPreset = false
        val candidates = synchronized(this.packetTargets) {
            hasPreset = this.packetTargets.containsKey(packet)
            this.packetTargets[packet] ?: this.writers
        }

        val targets = candidates.filter { !it.prePacketRecord(packet) }
        synchronized(this.packetTargets) {
            if (targets.isEmpty()) {
                this.packetTargets.remove(packet)
            } else if (hasPreset || targets.size != this.writers.size) {
                this.packetTargets[packet] = targets
            } else {
                this.packetTargets.remove(packet)
            }
        }
        return targets.isEmpty()
    }

    override fun writePacket(
        packet: Packet<*>,
        protocol: ProtocolInfo<*>,
        timestamp: Long,
        offThread: Boolean
    ): CompletableFuture<Int?> {
        val targets = this.targetsFor(packet)
        val futures = targets.map { it.writePacket(packet, protocol, timestamp, offThread) }
        return combinePacketSizes(futures)
    }

    override fun postPacketRecord(packet: Packet<*>) {
        val targets = synchronized(this.packetTargets) {
            this.packetTargets.remove(packet) ?: this.writers
        }
        for (writer in targets) {
            writer.postPacketRecord(packet)
        }
    }

    override fun writePlayer(player: ServerPlayer, packets: Collection<Packet<*>>) {
        for (writer in this.writers) {
            writer.writeLocalPlayerSpawn(player)
        }
        for (packet in packets) {
            val targets = this.writers.filter { it.shouldRecordPlayerPacket(packet) }
            if (targets.isEmpty()) {
                continue
            }
            synchronized(this.packetTargets) {
                this.packetTargets[packet] = targets
            }
            this.recorder.record(packet)
        }
    }

    override fun writeCachedChunk(pos: ChunkPos): Boolean {
        var wrote = false
        for (writer in this.writers) {
            wrote = writer.writeCachedChunk(pos) || wrote
        }
        return wrote
    }

    override fun writeMarker(marker: com.miofeather.neoplay.util.ReplayMarker) {
        for (writer in this.writers) {
            writer.writeMarker(marker)
        }
    }

    override fun getRawRecordingSize(): Long {
        return this.writers.sumOf { it.getRawRecordingSize() }
    }

    override fun getCompressedRecordingSize(): Long {
        return this.writers.sumOf { it.getCompressedRecordingSize() }
    }

    override fun getOutputPath(): Path {
        return (this.writers.firstOrNull { it.serverViewable } ?: this.writers.first()).getOutputPath()
    }

    override fun close(duration: Long, save: Boolean): CompletableFuture<Long> {
        return combineCloseSizes(this.writers.map { it.close(duration, save) })
    }

    private fun targetsFor(packet: Packet<*>): List<ReplayWriter> {
        return synchronized(this.packetTargets) {
            this.packetTargets[packet] ?: this.writers
        }
    }

    companion object {
        fun dated(recordings: Path, fileNamePrefix: String = ""): (ReplayRecorder) -> CompositeReplayWriter {
            val base = nextCompositeBase(recordings, fileNamePrefix)
            val replayModPath = base.resolveSibling("${base.name}-replay_mod")
            val flashbackPath = base.resolveSibling("${base.name}-flashback")
            return {
                CompositeReplayWriter(
                    it,
                    listOf(
                        ReplayModWriter(it, replayModPath),
                        FlashbackWriter(it, flashbackPath)
                    )
                )
            }
        }

        private fun nextCompositeBase(recordings: Path, fileNamePrefix: String): Path {
            val date = "$fileNamePrefix${DateTimeUtils.getFormattedDate()}-both"
            for (i in 0..100) {
                val name = if (i == 0) date else "$date ($i)"
                val base = recordings.resolve(name)
                if (isCompositeBaseAvailable(base)) {
                    return base
                }
            }
            throw IllegalStateException("Cannot find next available path for dual replay recording")
        }

        private fun isCompositeBaseAvailable(base: Path): Boolean {
            val replayMod = base.resolveSibling("${base.name}-replay_mod")
            val flashback = base.resolveSibling("${base.name}-flashback")
            return listOf(
                replayMod,
                replayMod.resolveSibling("${replayMod.name}.mcpr"),
                flashback,
                flashback.resolveSibling("${flashback.name}.zip")
            ).all { it.notExists() }
        }

        private fun combinePacketSizes(futures: Collection<CompletableFuture<Int?>>): CompletableFuture<Int?> {
            if (futures.isEmpty()) {
                return CompletableFuture.completedFuture(null)
            }
            return CompletableFuture.allOf(*futures.toTypedArray()).thenApply {
                var saved: Int? = null
                for (future in futures) {
                    val value = future.getNow(null) ?: continue
                    saved = (saved ?: 0) + value
                }
                saved
            }
        }

        private fun combineCloseSizes(futures: Collection<CompletableFuture<Long>>): CompletableFuture<Long> {
            if (futures.isEmpty()) {
                return CompletableFuture.completedFuture(0L)
            }
            return CompletableFuture.allOf(*futures.toTypedArray()).thenApply {
                var saved = 0L
                for (future in futures) {
                    saved += future.getNow(0L)
                }
                saved
            }
        }
    }
}

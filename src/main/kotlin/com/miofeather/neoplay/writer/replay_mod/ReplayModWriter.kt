package com.miofeather.neoplay.writer.replay_mod

import com.google.common.hash.Hashing
import com.replaymod.replaystudio.data.Marker
import com.replaymod.replaystudio.io.ReplayOutputStream
import com.replaymod.replaystudio.lib.viaversion.api.protocol.packet.State
import com.replaymod.replaystudio.lib.viaversion.api.protocol.version.ProtocolVersion
import com.replaymod.replaystudio.protocol.PacketTypeRegistry
import com.replaymod.replaystudio.replay.ReplayMetaData
import io.netty.buffer.Unpooled
import io.netty.handler.codec.EncoderException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToStream
import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.config.ReplayConfig
import com.miofeather.neoplay.recorder.ReplayRecorder
import com.miofeather.neoplay.util.DateTimeUtils
import com.miofeather.neoplay.util.FileUtils
import com.miofeather.neoplay.util.ReplayFileUtils
import com.miofeather.neoplay.util.ReplayMarker
import com.miofeather.neoplay.util.SizedZipReplayFile
import com.miofeather.neoplay.util.getDebugName
import com.miofeather.neoplay.util.toByteArray
import com.miofeather.neoplay.writer.ReplayWriter
import com.miofeather.neoplay.writer.ReplayWriter.Companion.closeWithFeedback
import com.miofeather.neoplay.writer.ReplayWriter.Companion.encodePacket
import net.minecraft.DetectedVersion
import net.minecraft.SharedConstants
import net.minecraft.network.ConnectionProtocol
import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.ProtocolInfo
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket
import net.minecraft.world.entity.EntityType
import java.io.IOException
import java.net.URI
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.Executors
import kotlin.io.path.*
import com.github.steveice10.netty.buffer.Unpooled as ReplayUnpooled
import com.replaymod.replaystudio.protocol.Packet as ReplayPacket

class ReplayModWriter(
    override val recorder: ReplayRecorder,
    override val path: Path
): ReplayWriter {
    private val executor = Executors.newSingleThreadExecutor()

    private val replay: SizedZipReplayFile = SizedZipReplayFile(out = this.path.toFile())
    private val output: ReplayOutputStream = this.replay.writePacketData()
    private val meta: ReplayMetaData = this.createNewMeta()

    private val packs = HashMap<Int, String>()
    private var packId = 0
    private var outputClosed = false

    override var markers: Int = 0
        private set

    override val closed: Boolean
        get() = this.executor.isShutdown

    init {
        this.saveMeta()
    }

    override fun prePacketRecord(packet: Packet<*>): Boolean {
        when (packet) {
            is ClientboundAddEntityPacket -> {
                if (packet.type == EntityType.PLAYER) {
                    val uuids = this.meta.players.toMutableSet()
                    uuids.add(packet.uuid.toString())
                    this.meta.players = uuids.toTypedArray()
                    this.saveMeta()
                }
            }
            is ClientboundResourcePackPushPacket -> {
                return this.downloadAndRecordResourcePack(packet)
            }
        }
        return false
    }

    override fun writePacket(
        packet: Packet<*>,
        protocol: ProtocolInfo<*>,
        timestamp: Long,
        offThread: Boolean
    ): CompletableFuture<Int?> {
        return CompletableFuture.supplyAsync({
            this.writePacketSync(packet, protocol, timestamp, offThread)
        }, this.executor)
    }

    override fun writeMarker(marker: ReplayMarker) {
        this.markers++
        val instance = Marker()
        instance.time = marker.timestamp.toInt()
        instance.name = marker.name
        marker.position?.let {
            instance.x = it.x
            instance.y = it.y
            instance.z = it.z
        }
        marker.rotation?.let {
            instance.pitch = it.x
            instance.yaw = it.y
        }
        this.executor.execute {
            val markers = this.replay.markers.or(::HashSet)
            markers.add(instance)
            this.replay.writeMarkers(markers)
        }
    }

    override fun getRawRecordingSize(): Long {
        return this.replay.getRawFileSize()
    }

    override fun getCompressedRecordingSize(): Long {
        return this.replay.getCompressedFileSize(this.executor)
    }

    override fun getOutputPath(): Path {
        return this.path.parent.resolve(this.path.name + ".mcpr")
    }

    override fun close(duration: Long, save: Boolean): CompletableFuture<Long> {
        if (save) {
            this.meta.duration = duration.toInt()
            this.saveMeta()
        }
        val future = CompletableFuture.supplyAsync({
            fun write() {
                this.closeOutput()
                this.replay.saveTo(this.getOutputPath().toFile())
            }
            fun close() {
                this.closeOutput()
                this.replay.close()
                ReplayFileUtils.deleteCaches(this.path)
            }
            this.closeWithFeedback(save, ::write, ::close)
        }, this.executor)

        this.executor.shutdown()
        return future
    }

    private fun closeOutput() {
        if (!this.outputClosed) {
            this.output.close()
            this.outputClosed = true
        }
    }

    private fun writePacketSync(
        packet: Packet<*>,
        protocol: ProtocolInfo<*>,
        timestamp: Long,
        offThread: Boolean
    ): Int? {
        val saved = try {
            this.encodePacket(packet, protocol)
        } catch (e: EncoderException) {
            val name = packet.getDebugName()
            if (!offThread) {
                ServerReplay.logger.error("Failed to encode packet $name, skipping", e)
                return null
            }
            ServerReplay.logger.error(
                "Failed to encode packet $name during ${protocol.id()} likely due to being off-thread, skipping", e
            )
            return null
        }
        val bytes = saved.buf.readableBytes()

        try {
            this.output.write(timestamp, saved)
        } catch (e: IOException) {
            ServerReplay.logger.error("Failed to write packet", e)
        }
        return bytes
    }

    private fun encodePacket(packet: Packet<*>, protocol: ProtocolInfo<*>): ReplayPacket {
        val version = ProtocolVersion.getProtocol(SharedConstants.getProtocolVersion())
        val registry = PacketTypeRegistry.get(version, this.protocolAsState(protocol))

        val friendly = FriendlyByteBuf(Unpooled.buffer())
        try {
            encodePacket(packet, protocol, friendly)
            val id = friendly.readVarInt()
            return ReplayPacket(registry, id, ReplayUnpooled.wrappedBuffer(friendly.toByteArray()))
        } finally {
            friendly.release()
        }
    }

    private fun protocolAsState(protocol: ProtocolInfo<*>): State {
        return when (protocol.id()) {
            ConnectionProtocol.PLAY -> State.PLAY
            ConnectionProtocol.CONFIGURATION -> State.CONFIGURATION
            ConnectionProtocol.LOGIN -> State.LOGIN
            else -> throw IllegalStateException("Expected connection protocol to be 'PLAY', 'CONFIGURATION' or 'LOGIN'")
        }
    }

    private fun downloadAndRecordResourcePack(packet: ClientboundResourcePackPushPacket): Boolean {
        if (!ServerReplay.config.includeResourcePacks || packet.url.startsWith("replay://")) {
            return false
        }
        @Suppress("DEPRECATION")
        val pathHash = Hashing.sha1().hashString(packet.url, StandardCharsets.UTF_8).toString()
        val path = ReplayConfig.root.resolve("packs").resolve(pathHash)

        val requestId = this.packId++
        if (!path.exists() || !this.writeResourcePack(path.readBytes(), packet.hash, requestId)) {
            CompletableFuture.runAsync {
                path.parent.createDirectories()
                val bytes = URI(packet.url).toURL().openStream().readAllBytes()
                path.writeBytes(bytes)
                if (!this.writeResourcePack(bytes, packet.hash, requestId)) {
                    ServerReplay.logger.error("Resource pack hashes do not match! Pack '${packet.url}' will not be loaded...")
                }
            }.exceptionally {
                ServerReplay.logger.error("Failed to download resource pack", it)
                null
            }
        }
        this.executor.execute {
            this.packs[requestId] = packet.url
        }
        this.recorder.record(ClientboundResourcePackPushPacket(
            packet.id,
            "replay://${requestId}",
            "",
            packet.required,
            packet.prompt
        ))
        return true
    }

    private fun writeResourcePack(bytes: ByteArray, expectedHash: String, id: Int): Boolean {
        @Suppress("DEPRECATION")
        val packHash = Hashing.sha1().hashBytes(bytes).toString()
        if (expectedHash == "" || expectedHash == packHash) {
            this.executor.execute {
                try {
                    val index = this.replay.resourcePackIndex ?: HashMap()
                    val write = !index.containsValue(packHash)
                    index[id] = packHash
                    this.replay.writeResourcePackIndex(index)
                    if (write) {
                        this.replay.writeResourcePack(packHash).use {
                            it.write(bytes)
                        }
                    }
                } catch (e: IOException) {
                    ServerReplay.logger.warn("Failed to write resource pack", e)
                }
            }
            return true
        }
        return false
    }

    private fun createNewMeta(): ReplayMetaData {
        val meta = ReplayMetaData()
        meta.isSingleplayer = false
        meta.serverName = ServerReplay.config.worldName
        meta.customServerName = ServerReplay.config.serverName
        meta.generator = "Neoplay v${ServerReplay.version}"
        meta.date = System.currentTimeMillis()
        meta.mcVersion = DetectedVersion.BUILT_IN.name
        return meta
    }

    @OptIn(ExperimentalSerializationApi::class)
    private fun saveMeta() {
        val version = ProtocolVersion.getProtocol(SharedConstants.getProtocolVersion())
        val registry = PacketTypeRegistry.get(version, State.LOGIN)

        this.executor.execute {
            this.replay.writeMetaData(registry, this.meta)

            this.replay.write(ReplayWriter.ENTRY_SERVER_REPLAY_META).use {
                val json = HashMap<String, JsonElement>()
                this.recorder.addMetadata(json)
                json["location"] = JsonPrimitive(this.path.pathString)
                Json.encodeToStream(json, it)
            }

            this.replay.write(ENTRY_SERVER_REPLAY_PACKS).use {
                Json.encodeToStream(this.packs, it)
            }
        }
    }

    companion object {
        private const val ENTRY_SERVER_REPLAY_PACKS = "server_replay_packs.json"

        fun dated(recordings: Path, fileNamePrefix: String = ""): (ReplayRecorder) -> ReplayModWriter {
            val date = fileNamePrefix + DateTimeUtils.getFormattedDate()
            return { ReplayModWriter(it, FileUtils.findNextAvailable(recordings.resolve(date))) }
        }
    }
}

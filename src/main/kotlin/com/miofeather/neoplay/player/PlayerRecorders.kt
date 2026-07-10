package com.miofeather.neoplay.player

import com.mojang.authlib.GameProfile
import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.util.processor.RecorderRecoverer
import com.miofeather.neoplay.rejoin.RejoinedReplayPlayer
import net.minecraft.server.MinecraftServer
import net.minecraft.server.level.ServerPlayer
import java.nio.file.Path
import java.util.*
import java.util.concurrent.CompletableFuture

/**
 * This object manages all [PlayerRecorder]s.
 */
object PlayerRecorders {
    private val players = LinkedHashMap<UUID, PlayerRecorder>()
    private val closing = HashMap<UUID, PlayerRecorder>()

    /**
     * This creates a [PlayerRecorder] for a given [player].
     *
     * @param player The player you want to record.
     * @return The created recorder.
     * @see create
     */
    @JvmStatic
    fun create(player: ServerPlayer): PlayerRecorder {
        if (player is RejoinedReplayPlayer) {
            throw IllegalArgumentException("Cannot create a replay for a rejoining player")
        }
        return this.create(player.server, player.gameProfile)
    }

    /**
     * This creates a [PlayerRecorder] for a given [profile].
     *
     * @param server The [MinecraftServer] instance.
     * @param profile The profile of the player you are going to record.
     * @return The created recorder.
     * @see create
     */
    @JvmStatic
    fun create(server: MinecraftServer, profile: GameProfile): PlayerRecorder {
        return this.create(
            server,
            profile,
            ServerReplay.config.getPlayerRecordingLocation(profile),
            ""
        )
    }

    internal fun create(
        server: MinecraftServer,
        profile: GameProfile,
        recordings: Path,
        fileNamePrefix: String
    ): PlayerRecorder {
        if (this.players.containsKey(profile.id)) {
            throw IllegalArgumentException("Player already has a recorder")
        }

        val recorder = PlayerRecorder(
            server,
            profile,
            recordings,
            fileNamePrefix
        )
        this.players[profile.id] = recorder
        RecorderRecoverer.add(recorder)
        return recorder
    }

    /**
     * Checks whether a player has a recorder.
     *
     * @param player The player to check.
     * @return Whether the player has a recorder.
     */
    @JvmStatic
    fun has(player: ServerPlayer): Boolean {
        return this.players.containsKey(player.uuid)
    }

    /**
     * Gets a player recorder if one is present.
     *
     * @param player The player to get the recorder for.
     * @return The [PlayerRecorder], null if it is not present.
     */
    @JvmStatic
    fun get(player: ServerPlayer): PlayerRecorder? {
        return this.getByUUID(player.uuid)
    }

    /**
     * Gets a player recorder if one is present using the
     * player's UUID.
     *
     * @param uuid The uuid of the player to get the recorder for.
     * @return The [PlayerRecorder], null if it is not present.
     */
    @JvmStatic
    fun getByUUID(uuid: UUID): PlayerRecorder? {
        return this.players[uuid]
    }

    /**
     * Gets a collection of all the currently recording player recorders.
     *
     * @return A collection of all the player recorders.
     */
    @JvmStatic
    fun recorders(): Collection<PlayerRecorder> {
        return ArrayList(this.players.values)
    }

    /**
     * Gets a collection of all the currently closing player recorders.
     *
     * @return A collection of all the closing player recorders.
     */
    @JvmStatic
    fun closing(): Collection<PlayerRecorder> {
        return ArrayList(this.closing.values)
    }

    internal fun close(server: MinecraftServer, recorder: PlayerRecorder, future: CompletableFuture<Long>) {
        val uuid = recorder.recordingPlayerUUID
        this.players.remove(uuid)
        this.closing[uuid] = recorder
        future.thenRunAsync({
            this.closing.remove(uuid)
            RecorderRecoverer.remove(recorder)
        }, server)
    }
}

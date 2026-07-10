package com.miofeather.neoplay.compat.cmagic

import com.mojang.authlib.GameProfile
import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.config.ReplayConfig
import com.miofeather.neoplay.player.PlayerRecorders
import com.miofeather.neoplay.util.DateTimeUtils
import com.miofeather.neoplay.util.FileUtils
import net.minecraft.server.level.ServerPlayer
import net.neoforged.bus.api.Event
import net.neoforged.bus.api.EventPriority
import net.neoforged.fml.ModList
import net.neoforged.neoforge.common.NeoForge
import java.nio.file.Path
import java.util.UUID
import java.util.function.Consumer

object CMagicCompat {
    private const val MOD_ID = "cmagic"
    private const val PERFORM_STATE = "PERFORM"
    private const val IDLE_STATE = "IDLE"
    private const val EVENT_CLASS = "com.pltaube.cmagic.event.OperaEvent\$PerformStateChangeEvent"
    private const val MAJOS_CLASS = "com.pltaube.cmagic.opera.majo.Majos"
    private const val OPERATORS_CLASS = "com.pltaube.cmagic.opera.operator.Operators"

    private val activeRecordings = LinkedHashSet<UUID>()
    private var activeSession: String? = null
    private var registered = false
    private var available = false

    fun register() {
        if (registered) {
            return
        }
        registered = true

        if (!isLoaded()) {
            ServerReplay.logger.info("CMagic compatibility is available but cmagic is not loaded")
            return
        }

        try {
            @Suppress("UNCHECKED_CAST")
            val eventClass = loadClass(EVENT_CLASS).asSubclass(Event::class.java) as Class<Event>
            NeoForge.EVENT_BUS.addListener(
                EventPriority.LOWEST,
                false,
                eventClass,
                Consumer<Event> { this.onPerformStateChanged(it) }
            )
            available = true
            ServerReplay.logger.info("Registered CMagic compatibility listener")
        } catch (exception: Throwable) {
            ServerReplay.logger.warn("Failed to register CMagic compatibility listener", exception)
        }
    }

    fun isLoaded(): Boolean {
        return ModList.get().isLoaded(MOD_ID)
    }

    fun isAvailable(): Boolean {
        return available
    }

    fun activeSession(): String? {
        this.pruneInactiveRecordings()
        return this.activeSession
    }

    fun activeRecordingCount(): Int {
        this.pruneInactiveRecordings()
        return this.activeRecordings.size
    }

    fun setEnabled(enabled: Boolean) {
        ServerReplay.config.cmagicCompat.enabled = enabled
        ReplayConfig.write(ServerReplay.config)
        if (!enabled) {
            this.stopActiveRecordings()
        }
    }

    fun getRecordingPath(session: String, role: String, name: String): Path {
        return ServerReplay.config.cmagicCompat.recordingPath
            .resolve(session)
            .resolve(role)
            .resolve(name)
    }

    private fun onPerformStateChanged(event: Event) {
        if (!ServerReplay.config.cmagicCompat.enabled) {
            return
        }

        val oldState = this.enumName(event, "getOldOperaState")
        val newState = this.enumName(event, "getOperaState")
        when {
            oldState != PERFORM_STATE && newState == PERFORM_STATE -> this.startRecordings()
            oldState == PERFORM_STATE && newState == IDLE_STATE -> this.stopActiveRecordings()
        }
    }

    private fun startRecordings() {
        this.pruneInactiveRecordings()
        if (this.activeRecordings.isNotEmpty()) {
            ServerReplay.logger.warn("CMagic opening detected, but CMagic recordings are already active")
            return
        }

        val session = DateTimeUtils.getFormattedDate()
        val targets = this.collectTargets()
        var started = 0
        var skipped = 0

        for (target in targets) {
            val player = target.player
            if (PlayerRecorders.has(player)) {
                skipped++
                continue
            }

            val profile = player.gameProfile
            val path = this.getRecordingPath(session, target.role, this.playerDirectoryName(profile))
            val prefix = FileUtils.sanitizePathSegment(ServerReplay.config.cmagicCompat.filePrefix, "cmagic-")
            val recorder = PlayerRecorders.create(player.server, profile, path, prefix)
            if (recorder.start()) {
                this.activeRecordings.add(profile.id)
                started++
            } else {
                skipped++
            }
        }

        this.activeSession = if (started > 0) session else null
        ServerReplay.logger.info(
            "CMagic opening started $started Neoplay recordings in session $session" +
                if (skipped > 0) " ($skipped skipped)" else ""
        )
    }

    fun stopActiveRecordings(): Int {
        val uuids = this.activeRecordings.toList()
        var stopped = 0
        for (uuid in uuids) {
            val recorder = PlayerRecorders.getByUUID(uuid) ?: continue
            recorder.stop(true)
            stopped++
        }
        this.activeRecordings.clear()
        this.activeSession = null
        if (stopped > 0) {
            ServerReplay.logger.info("CMagic closing stopped $stopped Neoplay recordings")
        }
        return stopped
    }

    private fun pruneInactiveRecordings() {
        val iterator = this.activeRecordings.iterator()
        while (iterator.hasNext()) {
            if (PlayerRecorders.getByUUID(iterator.next()) == null) {
                iterator.remove()
            }
        }
        if (this.activeRecordings.isEmpty()) {
            this.activeSession = null
        }
    }

    private fun collectTargets(): List<Target> {
        val targets = LinkedHashMap<UUID, Target>()
        for (target in this.collectRoleTargets(MAJOS_CLASS, "getMajoPlayersExist", "majo")) {
            targets[target.player.uuid] = target
        }
        for (target in this.collectRoleTargets(OPERATORS_CLASS, "getOperatorPlayersExist", "operator")) {
            targets.putIfAbsent(target.player.uuid, target)
        }
        return targets.values.toList()
    }

    private fun collectRoleTargets(className: String, methodName: String, role: String): List<Target> {
        return try {
            val method = loadClass(className).getMethod(methodName)
            val result = method.invoke(null)
            if (result !is Iterable<*>) {
                return emptyList()
            }
            result.filterIsInstance<ServerPlayer>().map { Target(it, role) }
        } catch (exception: Throwable) {
            ServerReplay.logger.warn("Failed to collect CMagic $role players", exception)
            emptyList()
        }
    }

    private fun playerDirectoryName(profile: GameProfile): String {
        val name = FileUtils.sanitizePathSegment(profile.name, "player")
        return "${name}_${profile.id}"
    }

    private fun enumName(instance: Any, methodName: String): String? {
        return try {
            val value = instance.javaClass.getMethod(methodName).invoke(instance)
            (value as? Enum<*>)?.name
        } catch (exception: Throwable) {
            ServerReplay.logger.warn("Failed to read CMagic opera state from event", exception)
            null
        }
    }

    private fun loadClass(name: String): Class<*> {
        return Class.forName(name, false, Thread.currentThread().contextClassLoader)
    }

    private data class Target(
        val player: ServerPlayer,
        val role: String
    )
}

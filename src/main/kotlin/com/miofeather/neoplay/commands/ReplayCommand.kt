package com.miofeather.neoplay.commands

import com.google.common.collect.Iterables
import com.mojang.brigadier.CommandDispatcher
import com.mojang.brigadier.arguments.BoolArgumentType
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.brigadier.suggestion.SuggestionProvider
import com.miofeather.neoplay.ServerReplay
import com.miofeather.neoplay.chunk.ChunkArea
import com.miofeather.neoplay.chunk.ChunkRecorder
import com.miofeather.neoplay.chunk.ChunkRecorders
import com.miofeather.neoplay.compat.cmagic.CMagicCompat
import com.miofeather.neoplay.config.ReplayConfig
import com.miofeather.neoplay.http.DownloadReplaysHttpInjector
import com.miofeather.neoplay.http.ReplayHttpServer
import com.miofeather.neoplay.player.PlayerRecorders
import com.miofeather.neoplay.recorder.ReplayRecorder
import com.miofeather.neoplay.util.FileUtils.streamDirectoryEntriesOrEmpty
import com.miofeather.neoplay.viewer.ReplayViewers
import com.miofeather.neoplay.writer.ReplayWriterType
import net.minecraft.ChatFormatting
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.DimensionArgument
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerLevel
import net.minecraft.world.level.ChunkPos
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlin.io.path.*
import kotlin.math.floor

object ReplayCommand {
    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("replay").requires {
                it.hasPermission(4)
            }.then(
                ReplayClipCommand.build()
            ).then(
                ReplayClipCommand.archive()
            ).then(
                Commands.literal("enable").executes(this::onEnable)
            ).then(
                Commands.literal("disable").executes(this::onDisable)
            ).then(
                Commands.literal("start").then(
                    Commands.literal("players").then(
                        Commands.argument("players", EntityArgument.players()).executes(this::onStartPlayer)
                    )
                ).then(
                    Commands.literal("chunks").then(
                        Commands.literal("from").then(
                            Commands.argument("fromX", IntegerArgumentType.integer()).suggests(this.suggestChunkX()).then(
                                Commands.argument("fromZ", IntegerArgumentType.integer()).suggests(this.suggestChunkZ()).then(
                                    Commands.literal("to").then(
                                        Commands.argument("toX", IntegerArgumentType.integer()).suggests(this.suggestChunkX()).then(
                                            Commands.argument("toZ", IntegerArgumentType.integer()).suggests(this.suggestChunkZ()).then(
                                                Commands.literal("in").then(
                                                    Commands.argument("dimension", DimensionArgument.dimension()).then(
                                                        Commands.literal("named").then(
                                                            Commands.argument("name", StringArgumentType.greedyString()).executes(this::onStartChunks)
                                                        )
                                                    ).executes { this.onStartChunks(it, name = null) }
                                                )
                                            ).executes { this.onStartChunks(it, it.source.level, null) }
                                        )
                                    )
                                )
                            )
                        )
                    ).then(
                        Commands.literal("around").then(
                            Commands.argument("x", IntegerArgumentType.integer()).suggests(this.suggestChunkX()).then(
                                Commands.argument("z", IntegerArgumentType.integer()).suggests(this.suggestChunkZ()).then(
                                    Commands.literal("radius").then(
                                        Commands.argument("radius", IntegerArgumentType.integer(1)).then(
                                            Commands.literal("in").then(
                                                Commands.argument("dimension", DimensionArgument.dimension()).then(
                                                    Commands.literal("named").then(
                                                        Commands.argument("name", StringArgumentType.greedyString()).executes(this::onStartChunksAround)
                                                    )
                                                ).executes { this.onStartChunksAround(it, name = null) }
                                            )
                                        ).executes { this.onStartChunksAround(it, it.source.level, null) }
                                    )
                                )
                            )
                        )
                    )
                )
            ).then(
                Commands.literal("stop").then(
                    Commands.literal("players").then(
                        Commands.argument("players", EntityArgument.players()).then(
                            Commands.argument("save", BoolArgumentType.bool()).executes(this::onStopPlayers)
                        ).executes { this.onStopPlayers(it, true) }
                    )
                ).then(
                    Commands.literal("chunks").then(
                        Commands.literal("from").then(
                            Commands.argument("fromX", IntegerArgumentType.integer()).suggests(this.suggestExistingFromChunkX()).then(
                                Commands.argument("fromZ", IntegerArgumentType.integer()).suggests(this.suggestExistingFromChunkZ()).then(
                                    Commands.literal("to").then(
                                        Commands.argument("toX", IntegerArgumentType.integer()).suggests(this.suggestExistingToChunkX()).then(
                                            Commands.argument("toZ", IntegerArgumentType.integer()).suggests(this.suggestExistingToChunkZ()).then(
                                                Commands.literal("in").then(
                                                    Commands.argument("dimension", DimensionArgument.dimension()).then(
                                                        Commands.argument("save", BoolArgumentType.bool()).executes(this::onStopChunks)
                                                    ).executes { this.onStopChunks(it, save = true) }
                                                )
                                            ).executes { this.onStopChunks(it, it.source.level, true) }
                                        )
                                    )
                                )
                            )
                        )
                    ).then(
                        Commands.literal("named").then(
                            Commands.argument("name", StringArgumentType.string()).suggests(this.suggestExistingName()).then(
                                Commands.argument("save", BoolArgumentType.bool()).executes(this::onStopChunksNamed)
                            ).executes { this.onStopChunksNamed(it, true) }
                        )
                    ).then(
                        Commands.literal("all").then(
                            Commands.argument("save", BoolArgumentType.bool()).executes { this.onStopAll(it, ChunkRecorders.recorders()) }
                        ).executes { this.onStopAll(it, ChunkRecorders.recorders(), true) }
                    )
                ).then(
                    Commands.literal("all").then(
                        Commands.argument("save", BoolArgumentType.bool()).executes { this.onStopAll(it, Iterables.concat(ChunkRecorders.recorders(), PlayerRecorders.recorders())) }
                    ).executes { this.onStopAll(it, Iterables.concat(ChunkRecorders.recorders(), PlayerRecorders.recorders()), true) }
                )
            ).then(
                Commands.literal("reload").executes(this::onReload)
            ).then(
                Commands.literal("status").executes(this::status)
            ).then(
                this.encodingCommand("encoding")
            ).then(
                this.encodingCommand("mode")
            ).then(
                this.cmagicCommand()
            ).then(
                Commands.literal("view").then(
                    Commands.literal("players").then(
                        Commands.argument("name", StringArgumentType.string()).suggests(this.suggestSavedPlayerName()).then(
                            Commands.argument("replay", StringArgumentType.string()).suggests(this.suggestSavedPlayerReplayName()).executes {
                                this.viewReplay(it, true)
                            }
                        )
                    )
                ).then(
                    Commands.literal("chunks").then(
                        Commands.argument("area", StringArgumentType.string()).suggests(this.suggestSavedChunkArea()).then(
                            Commands.argument("replay", StringArgumentType.string()).suggests(this.suggestSavedChunkReplayName()).executes {
                                this.viewReplay(it, false)
                            }
                        )
                    )
                ).then(
                    Commands.literal("cmagic").then(
                        Commands.argument("session", StringArgumentType.string()).suggests(this.suggestSavedCMagicSession()).then(
                            Commands.argument("role", StringArgumentType.string()).suggests(this.suggestSavedCMagicRole()).then(
                                Commands.argument("name", StringArgumentType.string()).suggests(this.suggestSavedCMagicName()).then(
                                    Commands.argument("replay", StringArgumentType.string()).suggests(this.suggestSavedCMagicViewReplayName()).executes(this::viewCMagicReplay)
                                )
                            )
                        )
                    )
                )
            ).then(
                Commands.literal("download").then(
                    Commands.literal("players").then(
                        Commands.argument("name", StringArgumentType.string()).suggests(this.suggestSavedPlayerName()).then(
                            Commands.argument("replay", StringArgumentType.string()).suggests(this.suggestSavedPlayerDownloadName()).executes {
                                this.downloadReplay(it, true)
                            }
                        )
                    )
                ).then(
                    Commands.literal("chunks").then(
                        Commands.argument("area", StringArgumentType.string()).suggests(this.suggestSavedChunkArea()).then(
                            Commands.argument("replay", StringArgumentType.string()).suggests(this.suggestSavedChunkDownloadName()).executes {
                                this.downloadReplay(it, false)
                            }
                        )
                    )
                ).then(
                    Commands.literal("cmagic").then(
                        Commands.argument("session", StringArgumentType.string()).suggests(this.suggestSavedCMagicSession()).then(
                            Commands.argument("role", StringArgumentType.string()).suggests(this.suggestSavedCMagicRole()).then(
                                Commands.argument("name", StringArgumentType.string()).suggests(this.suggestSavedCMagicName()).then(
                                    Commands.argument("replay", StringArgumentType.string()).suggests(this.suggestSavedCMagicDownloadName()).executes(this::downloadCMagicReplay)
                                )
                            )
                        )
                    )
                )
            ).then(
                Commands.literal("marker").then(
                    Commands.literal("add").then(
                        Commands.literal("players").then(
                            Commands.argument("players", EntityArgument.players()).then(
                                Commands.argument("marker", StringArgumentType.string()).executes(this::addPlayerMarker)
                            ).executes { this.addPlayerMarker(it, null) }
                        )
                    ).then(
                        Commands.literal("chunks").then(
                            Commands.literal("named").then(
                                Commands.argument("name", StringArgumentType.string()).suggests(this.suggestExistingName()).then(
                                    Commands.argument("marker", StringArgumentType.string()).executes(this::addChunkMarker)
                                ).executes { this.addChunkMarker(it, null) }
                            )
                        )
                    )
                )
            )
        )
    }

    private fun cmagicCommand(): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal("cmagic").executes(this::cmagicStatus).then(
            Commands.literal("status").executes(this::cmagicStatus)
        ).then(
            Commands.literal("enable").executes(this::enableCMagicCompat)
        ).then(
            Commands.literal("disable").executes(this::disableCMagicCompat)
        )
    }

    private fun encodingCommand(name: String): LiteralArgumentBuilder<CommandSourceStack> {
        return Commands.literal(name).executes(this::showEncoding).then(
            Commands.literal("replay").executes { this.changeDefaultEncoding(it, ReplayWriterType.ReplayMod) }
        ).then(
            Commands.literal("replay_mod").executes { this.changeDefaultEncoding(it, ReplayWriterType.ReplayMod) }
        ).then(
            Commands.literal("rolling_replay_mod").executes { this.changeDefaultEncoding(it, ReplayWriterType.RollingReplayMod) }
        ).then(
            Commands.literal("flashback").executes { this.changeDefaultEncoding(it, ReplayWriterType.Flashback) }
        ).then(
            Commands.literal("both").executes { this.changeDefaultEncoding(it, ReplayWriterType.Both) }
        )
    }

    private fun onEnable(context: CommandContext<CommandSourceStack>): Int {
        if (ServerReplay.config.enabled) {
            context.source.sendFailure(Component.literal("Neoplay 已经启用。"))
            return 0
        }
        ServerReplay.config.enabled = true
        context.source.sendSuccess({ Component.literal("Neoplay 已启用。") }, true)

        ServerReplay.config.startPlayers(context.source.server)
        ServerReplay.config.startChunks(context.source.server)

        return 1
    }

    private fun onDisable(context: CommandContext<CommandSourceStack>): Int {
        if (!ServerReplay.config.enabled) {
            context.source.sendFailure(Component.literal("Neoplay 已经禁用。"))
            return 0
        }
        ServerReplay.config.enabled = false
        for (recorders in PlayerRecorders.recorders()) {
            recorders.stop()
        }
        for (recorders in ChunkRecorders.recorders()) {
            recorders.stop()
        }
        context.source.sendSuccess({ Component.literal("Neoplay 已禁用，并已停止全部录制。") }, true)
        return 1
    }

    private fun onStartPlayer(context: CommandContext<CommandSourceStack>): Int {
        val players = EntityArgument.getPlayers(context, "players")
        var i = 0
        for (player in players) {
            if (!PlayerRecorders.has(player) && PlayerRecorders.create(player).start()) {
                i++
            }
        }
        if (i > 0) {
            context.source.sendSuccess({ Component.literal("已成功开始 $i 个录制。") }, true)
        } else {
            context.source.sendFailure(Component.literal("没有成功开始任何录制。"))
        }
        return i
    }

    private fun onStartChunks(
        context: CommandContext<CommandSourceStack>,
        level: ServerLevel = DimensionArgument.getDimension(context, "dimension"),
        name: String? = StringArgumentType.getString(context, "name")
    ): Int {
        val fromX = IntegerArgumentType.getInteger(context, "fromX")
        val fromZ = IntegerArgumentType.getInteger(context, "fromZ")
        val toX = IntegerArgumentType.getInteger(context, "toX")
        val toZ = IntegerArgumentType.getInteger(context, "toZ")

        val area = ChunkArea(level, ChunkPos(fromX, fromZ), ChunkPos(toX, toZ))
        return this.startChunks(context, area, name)
    }

    private fun onStartChunksAround(
        context: CommandContext<CommandSourceStack>,
        level: ServerLevel = DimensionArgument.getDimension(context, "dimension"),
        name: String? = StringArgumentType.getString(context, "name")
    ): Int {
        val x = IntegerArgumentType.getInteger(context, "x")
        val z = IntegerArgumentType.getInteger(context, "z")
        val radius = IntegerArgumentType.getInteger(context, "radius")

        val area = ChunkArea.of(level, x, z, radius)
        return this.startChunks(context, area, name)
    }

    private fun startChunks(
        context: CommandContext<CommandSourceStack>,
        area: ChunkArea,
        name: String?
    ): Int {
        val id = if (name != null) name else ChunkRecorders.generateName(area)
        if (!ChunkRecorders.isAvailable(area, id)) {
            context.source.sendFailure(Component.literal("无法开始区块录制：该录制已经存在。"))
            return 0
        }
        val recorder = ChunkRecorders.create(area, id)
        recorder.start()
        context.source.sendSuccess({ Component.literal("已成功开始区块录制：${recorder.getName()}") }, true)
        return 1
    }

    private fun onStopPlayers(
        context: CommandContext<CommandSourceStack>,
        save: Boolean = BoolArgumentType.getBool(context, "save")
    ): Int {
        val players = EntityArgument.getPlayers(context, "players")
        var i = 0
        for (player in players) {
            val recorder = PlayerRecorders.get(player)
            if (recorder != null) {
                recorder.stop(save)
                i++
            }
        }
        if (i > 0) {
            context.source.sendSuccess({ Component.literal("已成功停止 $i 个录制。") }, true)
        } else {
            context.source.sendFailure(Component.literal("没有成功停止任何录制。"))
        }
        return i
    }

    private fun onStopChunks(
        context: CommandContext<CommandSourceStack>,
        level: ServerLevel = DimensionArgument.getDimension(context, "dimension"),
        save: Boolean = BoolArgumentType.getBool(context, "save")
    ): Int {
        val fromX = IntegerArgumentType.getInteger(context, "fromX")
        val fromZ = IntegerArgumentType.getInteger(context, "fromZ")
        val toX = IntegerArgumentType.getInteger(context, "toX")
        val toZ = IntegerArgumentType.getInteger(context, "toZ")

        val area = ChunkArea(level, ChunkPos(fromX, fromZ), ChunkPos(toX, toZ))
        return this.stopChunkRecorder(context, ChunkRecorders.get(area), save)
    }

    private fun onStopChunksNamed(
        context: CommandContext<CommandSourceStack>,
        save: Boolean = BoolArgumentType.getBool(context, "save")
    ): Int {
        val name = StringArgumentType.getString(context, "name")
        return this.stopChunkRecorder(context, ChunkRecorders.get(name), save)
    }

    private fun stopChunkRecorder(
        context: CommandContext<CommandSourceStack>,
        recorder: ChunkRecorder?,
        save: Boolean
    ): Int {
        if (recorder == null) {
            context.source.sendFailure(Component.literal("没有找到该区域对应的录制。"))
            return 0
        }
        recorder.stop(save)
        context.source.sendSuccess({ Component.literal("已成功停止录制。") }, true)
        return 1
    }

    private fun onStopAll(
        context: CommandContext<CommandSourceStack>,
        recorders: Iterable<ReplayRecorder>,
        save: Boolean = BoolArgumentType.getBool(context, "save"),
    ): Int {
        for (recorder in recorders) {
            recorder.stop(save)
        }
        context.source.sendSuccess({ Component.literal("已成功停止全部录制。") }, true)
        return 1
    }

    private fun onReload(context: CommandContext<CommandSourceStack>): Int {
        ServerReplay.reload()
        context.source.sendSuccess({ Component.literal("已成功重新加载配置。") }, true)
        return 1
    }

    private fun status(context: CommandContext<CommandSourceStack>): Int {
        val builder = StringBuilder("Neoplay 当前")
            .append(if (ServerReplay.config.enabled) "已启用" else "已禁用")
            .append("\n")

        val players = this.getStatusFuture("玩家", PlayerRecorders.recorders())
        val chunks = this.getStatusFuture("区块", ChunkRecorders.recorders())
        val closing = listOf(PlayerRecorders.closing(), ChunkRecorders.closing()).flatten()

        CompletableFuture.runAsync {
            for (player in players) {
                builder.append("${player.join()}\n")
            }
            for (chunk in chunks) {
                builder.append("${chunk.join()}\n")
            }
            if (closing.isNotEmpty()) {
                builder.append("正在保存：\n")
                for (saving in closing) {
                    builder.append("${saving.getName()}\n")
                }
            }

            context.source.server.execute {
                context.source.sendSuccess(
                    { Component.literal(builder.removeSuffix("\n").toString()) },
                    true
                )
            }
        }

        context.source.sendSuccess({
            var message = "正在生成录制状态..."
            val accumulator = { time: Long, recorder: ReplayRecorder -> time + recorder.getTotalRecordingTime() }
            var time = PlayerRecorders.recorders().fold(0L, accumulator)
            time += ChunkRecorders.recorders().fold(0L, accumulator)
            if (ServerReplay.config.includeCompressedReplaySizeInStatus && TimeUnit.MILLISECONDS.toMinutes(time) > 30) {
                message += "\n正在计算回放压缩大小，可能需要一些时间。"
            }
            Component.literal(message)
        }, true)
        return 1
    }

    private fun showEncoding(context: CommandContext<CommandSourceStack>): Int {
        context.source.sendSuccess({
            Component.literal("当前默认录制模式：${this.encodingName(ServerReplay.config.defaultEncoding)}")
        }, false)
        return 1
    }

    private fun changeDefaultEncoding(
        context: CommandContext<CommandSourceStack>,
        type: ReplayWriterType
    ): Int {
        ServerReplay.config.defaultEncoding = type
        ReplayConfig.write(ServerReplay.config)
        context.source.sendSuccess({
            Component.literal("默认录制模式已切换为 ${this.encodingName(type)}，该设置已写入配置文件，重启后仍会保留。")
        }, true)
        if (!type.serverViewable) {
            context.source.sendSuccess({
                Component.literal("Flashback 回放会保存为 .zip；当前 /replay view 仍只支持 Replay Mod .mcpr。")
            }, false)
        } else if (type == ReplayWriterType.Both) {
            context.source.sendSuccess({
                Component.literal("双格式录制会同时保存 .mcpr 和 .zip；/replay view 会打开 .mcpr，Flashback 文件请用 /replay download 下载。")
            }, false)
        }
        return 1
    }

    private fun encodingName(type: ReplayWriterType): String {
        return when (type) {
            ReplayWriterType.ReplayMod -> "Replay Mod (.mcpr)"
            ReplayWriterType.RollingReplayMod -> "Rolling buffer (.mcpr clips; unsaved history discarded)"
            ReplayWriterType.Flashback -> "Flashback (.zip)"
            ReplayWriterType.Both -> "Replay Mod + Flashback (.mcpr + .zip)"
        }
    }

    private fun cmagicStatus(context: CommandContext<CommandSourceStack>): Int {
        val config = ServerReplay.config.cmagicCompat
        val session = CMagicCompat.activeSession() ?: "无"
        context.source.sendSuccess({
            Component.literal("CMagic 兼容：")
                .append(if (config.enabled) "已启用" else "已禁用")
                .append("\ncmagic Mod：")
                .append(if (CMagicCompat.isLoaded()) "已加载" else "未加载")
                .append("\n事件监听：")
                .append(if (CMagicCompat.isAvailable()) "已注册" else "未注册")
                .append("\n当前会话：$session")
                .append("\n自动录制数量：${CMagicCompat.activeRecordingCount()}")
                .append("\n录制目录：${config.recordingPath}")
        }, false)
        return 1
    }

    private fun enableCMagicCompat(context: CommandContext<CommandSourceStack>): Int {
        CMagicCompat.setEnabled(true)
        context.source.sendSuccess({
            Component.literal("已启用 CMagic 开演/闭幕自动录制。该设置已写入配置文件，重启后仍会保留。")
        }, true)
        if (!CMagicCompat.isLoaded()) {
            context.source.sendSuccess({
                Component.literal("当前未检测到 cmagic Mod；安装并重启后兼容监听才会生效。")
            }, false)
        }
        return 1
    }

    private fun disableCMagicCompat(context: CommandContext<CommandSourceStack>): Int {
        val stopped = CMagicCompat.stopActiveRecordings()
        CMagicCompat.setEnabled(false)
        context.source.sendSuccess({
            Component.literal("已禁用 CMagic 开演/闭幕自动录制。")
                .append(if (stopped > 0) "已停止 $stopped 个 CMagic 自动录制。" else "")
        }, true)
        return 1
    }

    private fun viewReplay(
        context: CommandContext<CommandSourceStack>,
        isPlayer: Boolean
    ): Int {
        val player = context.source.playerOrException
        val path = if (isPlayer) {
            val name = StringArgumentType.getString(context, "name")
            ServerReplay.config.playerRecordingPath.resolve(name)
        } else {
            val area = StringArgumentType.getString(context, "area")
            ServerReplay.config.chunkRecordingPath.resolve(area)
        }

        val replayName = StringArgumentType.getString(context, "replay")
        val replayPath = path.resolve("${replayName}.mcpr")

        if (replayPath.exists()) {
            return try {
                ReplayViewers.start(replayPath, player)
                1
            } catch (e: Exception) {
                ServerReplay.logger.error("Failed to start replay viewer for ${player.scoreboardName} at ${replayPath}", e)
                context.source.sendFailure(Component.literal("无法开始查看回放，请查看服务器日志。"))
                0
            }
        }

        context.source.sendFailure(Component.literal("无法查看回放：文件 $replayName 不存在。"))
        return 0
    }

    private fun viewCMagicReplay(context: CommandContext<CommandSourceStack>): Int {
        val player = context.source.playerOrException
        val replayName = StringArgumentType.getString(context, "replay")
        val replayPath = this.getCMagicReplayDirectory(context).resolve("${replayName}.mcpr")

        if (replayPath.exists()) {
            return try {
                ReplayViewers.start(replayPath, player)
                1
            } catch (e: Exception) {
                ServerReplay.logger.error("Failed to start CMagic replay viewer for ${player.scoreboardName} at ${replayPath}", e)
                context.source.sendFailure(Component.literal("无法开始查看 CMagic 回放，请查看服务器日志。"))
                0
            }
        }

        context.source.sendFailure(Component.literal("无法查看 CMagic 回放：文件 $replayName 不存在。"))
        return 0
    }

    private fun downloadReplay(
        context: CommandContext<CommandSourceStack>,
        isPlayer: Boolean
    ): Int {
        if (!ServerReplay.config.allowDownloadingReplays) {
            context.source.sendFailure(
                Component.literal("回放下载已禁用，请先在配置中启用。")
            )
            return 0
        }
        if (!ReplayHttpServer.isRunning()) {
            context.source.sendFailure(Component.literal("回放下载服务未运行，请检查 replay_http_port 配置和服务器日志。"))
            return 0
        }

        val rootPath = if (isPlayer) {
            val name = StringArgumentType.getString(context, "name")
            ServerReplay.config.playerRecordingPath.resolve(name)
        } else {
            val area = StringArgumentType.getString(context, "area")
            ServerReplay.config.chunkRecordingPath.resolve(area)
        }

        val root = if (isPlayer) {
            val name = StringArgumentType.getString(context, "name")
            "player/${URLEncoder.encode(name, StandardCharsets.UTF_8)}"
        } else {
            val area = StringArgumentType.getString(context, "area")
            "chunk/${URLEncoder.encode(area, StandardCharsets.UTF_8)}"
        }

        val name = StringArgumentType.getString(context, "replay")
        val replay = this.findSavedReplayFile(rootPath, name)
        if (replay == null) {
            context.source.sendFailure(Component.literal("无法下载回放：文件 $name 不存在。"))
            return 0
        }
        val path = "$root/${URLEncoder.encode(replay.name, StandardCharsets.UTF_8)}"

        val url = DownloadReplaysHttpInjector.createUrl(context.source.server, path)
        val here = Component.literal("[点击这里]")
            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
            .withStyle { it.withClickEvent(ClickEvent(ClickEvent.Action.OPEN_URL, url)) }
        val message = Component.literal("可以通过").append(here).append("下载回放。")
        context.source.sendSystemMessage(message)
        return 1
    }

    private fun downloadCMagicReplay(context: CommandContext<CommandSourceStack>): Int {
        if (!ServerReplay.config.allowDownloadingReplays) {
            context.source.sendFailure(Component.literal("回放下载已禁用，请先在配置中启用。"))
            return 0
        }
        if (!ReplayHttpServer.isRunning()) {
            context.source.sendFailure(Component.literal("回放下载服务未运行，请检查 replay_http_port 配置和服务器日志。"))
            return 0
        }

        val name = StringArgumentType.getString(context, "replay")
        val replay = this.findSavedReplayFile(this.getCMagicReplayDirectory(context), name)
        if (replay == null) {
            context.source.sendFailure(Component.literal("无法下载 CMagic 回放：文件 $name 不存在。"))
            return 0
        }

        val session = StringArgumentType.getString(context, "session")
        val role = StringArgumentType.getString(context, "role")
        val player = StringArgumentType.getString(context, "name")
        val path = listOf("cmagic", session, role, player, replay.name)
            .joinToString("/") { URLEncoder.encode(it, StandardCharsets.UTF_8) }

        val url = DownloadReplaysHttpInjector.createUrl(context.source.server, path)
        val here = Component.literal("[点击这里]")
            .withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD)
            .withStyle { it.withClickEvent(ClickEvent(ClickEvent.Action.OPEN_URL, url)) }
        context.source.sendSystemMessage(Component.literal("可以通过").append(here).append("下载 CMagic 自动录制回放。"))
        return 1
    }

    private fun addPlayerMarker(
        context: CommandContext<CommandSourceStack>,
        name: String? = StringArgumentType.getString(context, "marker")
    ): Int {
        val players = EntityArgument.getPlayers(context, "players")
        val recorders = players.mapNotNull(PlayerRecorders::get)
        return this.addMarker(context, name, recorders)
    }

    private fun addChunkMarker(
        context: CommandContext<CommandSourceStack>,
        name: String? = StringArgumentType.getString(context, "marker")
    ): Int {
        val area = StringArgumentType.getString(context, "name")
        return this.addMarker(context, name, listOfNotNull(ChunkRecorders.get(area)))
    }

    private fun addMarker(
        context: CommandContext<CommandSourceStack>,
        name: String?,
        recorders: Collection<ReplayRecorder>
    ): Int {
        for (recorder in recorders) {
            recorder.addMarker(name)
        }
        if (recorders.isNotEmpty()) {
            context.source.sendSuccess({ Component.literal("已成功为 ${recorders.size} 个录制添加标记。") }, true)
        } else {
            context.source.sendFailure(Component.literal("没有成功为任何录制添加标记。"))
        }
        return 1
    }

    private fun getStatusFuture(
        type: String,
        recorders: Collection<ReplayRecorder>
    ): List<CompletableFuture<String>> {
        if (recorders.isNotEmpty()) {
            val futures = ArrayList<CompletableFuture<String>>()
            futures.add(CompletableFuture.completedFuture("正在录制$type："))
            for (recorder in recorders) {
                futures.add(recorder.getStatusWithSize())
            }
            return futures
        }
        return listOf(CompletableFuture.completedFuture("当前没有录制$type"))
    }

    private fun suggestChunkX(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val x = floor(c.source.position.x / 16.0).toInt()
            SharedSuggestionProvider.suggest(listOf(x.toString()), b)
        }
    }

    private fun suggestChunkZ(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val z = floor(c.source.position.z / 16.0).toInt()
            SharedSuggestionProvider.suggest(listOf(z.toString()), b)
        }
    }

    private fun suggestExistingFromChunkX(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            SharedSuggestionProvider.suggest(ChunkRecorders.recorders().map { it.chunks.from.x.toString() }, b)
        }
    }

    private fun suggestExistingFromChunkZ(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            SharedSuggestionProvider.suggest(ChunkRecorders.recorders().map { it.chunks.from.z.toString() }, b)
        }
    }

    private fun suggestExistingToChunkX(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            SharedSuggestionProvider.suggest(ChunkRecorders.recorders().map { it.chunks.to.x.toString() }, b)
        }
    }

    private fun suggestExistingToChunkZ(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            SharedSuggestionProvider.suggest(ChunkRecorders.recorders().map { it.chunks.to.z.toString() }, b)
        }
    }

    private fun suggestExistingName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            SharedSuggestionProvider.suggest(ChunkRecorders.recorders().map { "\"${it.getName()}\"" }, b)
        }
    }

    private fun suggestSavedChunkArea(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            val names = ServerReplay.config.chunkRecordingPath.streamDirectoryEntriesOrEmpty()
                .filter { it.isDirectory() }
                .map { "\"${it.name}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedPlayerName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            val names = ServerReplay.config.playerRecordingPath.streamDirectoryEntriesOrEmpty()
                .filter { it.isDirectory() }
                .map { "\"${it.name}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedPlayerReplayName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val name = StringArgumentType.getString(c, "name")
            val playerPath = ServerReplay.config.playerRecordingPath.resolve(name)
            val names = playerPath.streamDirectoryEntriesOrEmpty()
                .filter { !it.isDirectory() && it.extension == "mcpr" }
                .map { "\"${it.nameWithoutExtension}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedChunkReplayName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val areaName = StringArgumentType.getString(c, "area")
            val chunkPath = ServerReplay.config.chunkRecordingPath.resolve(areaName)
            val names = chunkPath.streamDirectoryEntriesOrEmpty()
                .filter { !it.isDirectory() && it.extension == "mcpr" }
                .map { "\"${it.nameWithoutExtension}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedPlayerDownloadName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val name = StringArgumentType.getString(c, "name")
            val playerPath = ServerReplay.config.playerRecordingPath.resolve(name)
            SharedSuggestionProvider.suggest(this.suggestDownloadReplayNames(playerPath), b)
        }
    }

    private fun suggestSavedChunkDownloadName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val areaName = StringArgumentType.getString(c, "area")
            val chunkPath = ServerReplay.config.chunkRecordingPath.resolve(areaName)
            SharedSuggestionProvider.suggest(this.suggestDownloadReplayNames(chunkPath), b)
        }
    }

    private fun suggestSavedCMagicSession(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { _, b ->
            val names = ServerReplay.config.cmagicCompat.recordingPath.streamDirectoryEntriesOrEmpty()
                .filter { it.isDirectory() }
                .map { "\"${it.name}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedCMagicRole(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val session = StringArgumentType.getString(c, "session")
            val names = ServerReplay.config.cmagicCompat.recordingPath.resolve(session).streamDirectoryEntriesOrEmpty()
                .filter { it.isDirectory() }
                .map { "\"${it.name}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedCMagicName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val session = StringArgumentType.getString(c, "session")
            val role = StringArgumentType.getString(c, "role")
            val names = ServerReplay.config.cmagicCompat.recordingPath.resolve(session).resolve(role).streamDirectoryEntriesOrEmpty()
                .filter { it.isDirectory() }
                .map { "\"${it.name}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedCMagicViewReplayName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            val names = this.getCMagicReplayDirectory(c).streamDirectoryEntriesOrEmpty()
                .filter { !it.isDirectory() && it.extension == "mcpr" }
                .map { "\"${it.nameWithoutExtension}\"" }
            SharedSuggestionProvider.suggest(names, b)
        }
    }

    private fun suggestSavedCMagicDownloadName(): SuggestionProvider<CommandSourceStack> {
        return SuggestionProvider<CommandSourceStack> { c, b ->
            SharedSuggestionProvider.suggest(this.suggestDownloadReplayNames(this.getCMagicReplayDirectory(c)), b)
        }
    }

    private fun suggestDownloadReplayNames(path: Path): List<String> {
        return path.streamDirectoryEntriesOrEmpty()
            .filter { !it.isDirectory() && it.extension in DOWNLOADABLE_REPLAY_EXTENSIONS }
            .map { "\"${it.nameWithoutExtension}\"" }
            .distinct()
            .toList()
    }

    private fun findSavedReplayFile(path: Path, replay: String): Path? {
        for (extension in DOWNLOADABLE_REPLAY_EXTENSIONS) {
            val candidate = path.resolve("${replay}.${extension}")
            if (candidate.isRegularFile()) {
                return candidate
            }
        }
        return null
    }

    private fun getCMagicReplayDirectory(context: CommandContext<CommandSourceStack>): Path {
        val session = StringArgumentType.getString(context, "session")
        val role = StringArgumentType.getString(context, "role")
        val name = StringArgumentType.getString(context, "name")
        return CMagicCompat.getRecordingPath(session, role, name)
    }

    private val DOWNLOADABLE_REPLAY_EXTENSIONS = listOf("mcpr", "zip")
}

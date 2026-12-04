package com.miofeather.neoplay.commands

import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.LiteralArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.miofeather.neoplay.chunk.ChunkArea
import com.miofeather.neoplay.chunk.ChunkRecorders
import com.miofeather.neoplay.player.PlayerRecorders
import com.miofeather.neoplay.recorder.ReplayRecorder
import com.miofeather.neoplay.writer.ReplayWriterType
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.arguments.EntityArgument
import net.minecraft.network.chat.ClickEvent
import net.minecraft.network.chat.Component
import kotlin.io.path.fileSize
import kotlin.io.path.nameWithoutExtension

object ReplayClipCommand {
    fun build(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("clip")
        .then(Commands.literal("players").then(Commands.argument("players", EntityArgument.players())
            .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600)).executes { ctx ->
                val players = EntityArgument.getPlayers(ctx, "players")
                if (players.size != 1) { ctx.source.sendFailure(Component.literal("Save one player's clip at a time.")); 0 }
                else save(ctx, PlayerRecorders.get(players.first()))
            })))
        .then(Commands.literal("chunks").then(Commands.argument("name", StringArgumentType.string())
            .then(Commands.argument("seconds", IntegerArgumentType.integer(1, 3600)).executes { ctx ->
                save(ctx, ChunkRecorders.get(StringArgumentType.getString(ctx, "name")))
            })))

    fun archive(): LiteralArgumentBuilder<CommandSourceStack> = Commands.literal("archive")
        .then(Commands.argument("name", StringArgumentType.word())
            .then(Commands.argument("x", IntegerArgumentType.integer())
                .then(Commands.argument("z", IntegerArgumentType.integer())
                    .then(Commands.argument("radius", IntegerArgumentType.integer(1, 32)).executes { ctx ->
                        val name = StringArgumentType.getString(ctx, "name")
                        if (!name.matches(Regex("[A-Za-z0-9_-]{1,64}"))) { ctx.source.sendFailure(Component.literal("Invalid recorder name.")); return@executes 0 }
                        val area = ChunkArea.of(ctx.source.level, IntegerArgumentType.getInteger(ctx,"x"), IntegerArgumentType.getInteger(ctx,"z"), IntegerArgumentType.getInteger(ctx,"radius"))
                        if (!ChunkRecorders.isAvailable(area, name)) { ctx.source.sendFailure(Component.literal("Recorder/area already exists.")); return@executes 0 }
                        val recorder = ChunkRecorders.create(area, name, ReplayWriterType.ReplayMod)
                        if (!recorder.start()) { ctx.source.sendFailure(Component.literal("Could not initialize archive; see server log.")); 0 }
                        else { ctx.source.sendSuccess({ Component.literal("Full event archive started: $name") }, true); 1 }
                    }))))

    private fun save(ctx: CommandContext<CommandSourceStack>, recorder: ReplayRecorder?): Int {
        if (recorder == null) { ctx.source.sendFailure(Component.literal("No active recorder found.")); return 0 }
        val seconds = IntegerArgumentType.getInteger(ctx, "seconds")
        ctx.source.sendSuccess({ Component.literal("Saving the last ${seconds}s; recording continues...") }, false)
        recorder.saveClip(seconds).whenComplete { path, error -> ctx.source.server.execute {
            if (error != null) ctx.source.sendFailure(Component.literal("Clip not saved: ${error.cause?.message ?: error.message}"))
            else {
                val command = recorder.getViewingCommand().replace(recorder.location.nameWithoutExtension, path.nameWithoutExtension)
                ctx.source.sendSuccess({ Component.literal("Clip saved (${path.fileSize()} bytes): ")
                    .append(Component.literal(path.fileName.toString()).withStyle { it.withClickEvent(ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, command)) }) }, false)
            }
        } }
        return 1
    }
}

package com.miofeather.neoplay.mixin.compat.carpet;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
public class ChunkMapMixin {
    private static final String CARPET_FAKE_PLAYER_CLASS = "carpet.patches.EntityPlayerMPFake";

    @ModifyExpressionValue(
        method = "isChunkTracked",
        at = @At(
            value = "INVOKE",
            target = "Lnet/minecraft/server/network/PlayerChunkSender;isPending(J)Z"
        )
    )
    private boolean isChunkPending(boolean original, ServerPlayer player) {
        return original && !isCarpetFakePlayer(player);
    }

    private static boolean isCarpetFakePlayer(ServerPlayer player) {
        for (Class<?> type = player.getClass(); type != null; type = type.getSuperclass()) {
            if (CARPET_FAKE_PLAYER_CLASS.equals(type.getName())) {
                return true;
            }
        }
        return false;
    }
}

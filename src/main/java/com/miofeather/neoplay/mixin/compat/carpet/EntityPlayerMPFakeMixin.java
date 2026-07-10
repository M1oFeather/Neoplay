package com.miofeather.neoplay.mixin.compat.carpet;

import com.mojang.authlib.GameProfile;
import com.miofeather.neoplay.ServerReplay;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "carpet.patches.EntityPlayerMPFake", remap = false)
public class EntityPlayerMPFakeMixin extends ServerPlayer {
	public EntityPlayerMPFakeMixin(MinecraftServer minecraftServer, ServerLevel serverLevel, GameProfile gameProfile, ClientInformation clientInformation) {
		super(minecraftServer, serverLevel, gameProfile, clientInformation);
	}

	@Override
	public int requestedViewDistance() {
		if (ServerReplay.getConfig().getFixCarpetBotViewDistance()) {
			return this.server.getPlayerList().getViewDistance();
		}
		return super.requestedViewDistance();
	}
}

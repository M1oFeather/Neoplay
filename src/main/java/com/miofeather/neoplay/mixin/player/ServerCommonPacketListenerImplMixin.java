package com.miofeather.neoplay.mixin.player;

import com.mojang.authlib.GameProfile;
import com.miofeather.neoplay.ducks.ReplayViewable;
import com.miofeather.neoplay.player.PlayerRecorder;
import com.miofeather.neoplay.player.PlayerRecorders;
import com.miofeather.neoplay.viewer.ReplayViewer;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketSendListener;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// We want to apply our #send mixin *LAST*, any
// other mods which modify the packs should come first
@Mixin(value = ServerCommonPacketListenerImpl.class, priority = 5000)
public abstract class ServerCommonPacketListenerImplMixin {
	@Shadow protected abstract GameProfile playerProfile();

	@Inject(
		method = "send(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketSendListener;)V",
		at = @At("HEAD")
	)
	private void onPacket(Packet<?> packet, PacketSendListener listener, CallbackInfo ci) {
        // Replay playback packets are not live gameplay and must never feed a recorder.
        if (this instanceof ReplayViewable viewable && viewable.replay$getViewingReplay() != null) return;
		PlayerRecorder recorder = PlayerRecorders.getByUUID(this.playerProfile().getId());
		if (recorder != null) {
			recorder.record(packet);
		}
	}

	@Inject(
		method = "onDisconnect",
		at = @At("TAIL")
	)
	private void onDisconnect(DisconnectionDetails disconnectionDetails, CallbackInfo ci) {
		PlayerRecorder recorder = PlayerRecorders.getByUUID(this.playerProfile().getId());
		if (recorder != null) {
			recorder.stop();
		}

		if (this instanceof ReplayViewable viewable) {
			ReplayViewer viewer = viewable.replay$getViewingReplay();
			if (viewer != null) {
				viewer.close();
			}
		}
	}
}

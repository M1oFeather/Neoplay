package com.miofeather.neoplay.mixin.compat.syncmatica;

import com.miofeather.neoplay.api.network.RecordablePayload;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(targets = "ch.endte.syncmatica.network.SyncmaticaPacket$Payload", remap = false)
@SuppressWarnings("AddedMixinMembersNamePattern")
public class SyncmaticaPacketPayloadMixin implements RecordablePayload {
    @Override
    public boolean shouldRecord() {
        return false;
    }

    @Override
    public void record(@NotNull FriendlyByteBuf buf) {

    }
}

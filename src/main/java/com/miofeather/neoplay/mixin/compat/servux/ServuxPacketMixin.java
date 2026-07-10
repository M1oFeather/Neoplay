package com.miofeather.neoplay.mixin.compat.servux;

import com.miofeather.neoplay.api.network.RecordablePayload;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(
    targets = {
        "fi.dy.masa.servux.network.packet.ServuxEntitiesPacket",
        "fi.dy.masa.servux.network.packet.ServuxLitematicaPacket",
        "fi.dy.masa.servux.network.packet.ServuxStructuresPacket",
        "fi.dy.masa.servux.network.packet.ServuxTweaksPacket"
    },
    remap = false
)
@SuppressWarnings("AddedMixinMembersNamePattern")
public class ServuxPacketMixin implements RecordablePayload {
    @Override
    public boolean shouldRecord() {
        return false;
    }

    @Override
    public void record(@NotNull FriendlyByteBuf buf) {

    }
}

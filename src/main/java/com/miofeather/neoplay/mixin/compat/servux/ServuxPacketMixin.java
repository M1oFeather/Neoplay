package com.miofeather.neoplay.mixin.compat.servux;

import fi.dy.masa.servux.network.packet.ServuxEntitiesPacket;
import fi.dy.masa.servux.network.packet.ServuxLitematicaPacket;
import fi.dy.masa.servux.network.packet.ServuxStructuresPacket;
import fi.dy.masa.servux.network.packet.ServuxTweaksPacket;
import com.miofeather.neoplay.api.network.RecordablePayload;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.NotNull;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(
    value = {
        ServuxEntitiesPacket.class,
        ServuxLitematicaPacket.class,
        ServuxStructuresPacket.class,
        ServuxTweaksPacket.class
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

package com.miofeather.neoplay.compat.polymer

import net.minecraft.network.protocol.Packet
import net.minecraft.server.network.ServerCommonPacketListenerImpl

object PolymerPacketPatcher {
    fun replace(listener: ServerCommonPacketListenerImpl, packet: Packet<*>): Packet<*> {
        return packet
    }
}

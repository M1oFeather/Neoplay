package com.miofeather.neoplay.viewer

import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket
import net.minecraft.network.protocol.common.ClientboundPingPacket
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class ReplayViewerPacketsTest {
    @Test fun `recorded keepalive cannot disconnect the live viewer with an old id`() {
        val packet=ClientboundKeepAlivePacket(1234567L)
        assertFalse(ReplayViewerPackets.shouldReplay(packet))
        assertTrue(ReplayViewerPackets.clientboundBypass(packet),"Live keepalive still bypasses playback filter")
    }
    @Test fun `recorded ping is not sent to the real connection`() {
        assertFalse(ReplayViewerPackets.shouldReplay(ClientboundPingPacket(42)))
    }
}

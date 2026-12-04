package com.miofeather.neoplay.viewer

import com.replaymod.replaystudio.lib.viaversion.api.protocol.packet.State
import com.replaymod.replaystudio.lib.viaversion.api.protocol.version.ProtocolVersion
import com.replaymod.replaystudio.protocol.PacketType
import com.replaymod.replaystudio.protocol.PacketTypeRegistry
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import java.io.*

class RawReplayInputStreamTest {
    private val login = PacketTypeRegistry.get(ProtocolVersion.getProtocol(767),State.LOGIN)
    private fun stream(vararg frames: Pair<Int,ByteArray>): ByteArray = ByteArrayOutputStream().also { bytes ->
        val d=DataOutputStream(bytes);frames.forEach{(time,b)->d.writeInt(time);d.writeInt(b.size);d.write(b)}
    }.toByteArray()
    @Test fun `non compound custom registry is opaque and does not corrupt protocol transitions`() {
        val config=login.withState(State.CONFIGURATION);val play=login.withState(State.PLAY)
        val bytes=stream(0 to byteArrayOf(login.getId(PacketType.LoginSuccess).toByte()),
            0 to byteArrayOf(config.getId(PacketType.ConfigRegistries).toByte(),8,1,2,3),
            0 to byteArrayOf(config.getId(PacketType.ConfigFinish).toByte()),
            10 to byteArrayOf(play.getId(PacketType.UpdateTime).toByte(),0))
        RawReplayInputStream(ByteArrayInputStream(bytes),login).use { s ->
            val states=mutableListOf<State>();var p=s.readPacket()
            while(p!=null){states.add(p.packet.registry.state);p.release();p=s.readPacket()}
            assertEquals(listOf(State.LOGIN,State.CONFIGURATION,State.CONFIGURATION,State.PLAY),states)
        }
    }
    @Test fun `invalid lengths and truncated payloads fail cleanly`() {
        val invalid=ByteArrayOutputStream().also{DataOutputStream(it).apply{writeInt(0);writeInt(Int.MAX_VALUE)}}.toByteArray()
        assertThrows(IOException::class.java){RawReplayInputStream(ByteArrayInputStream(invalid),login).use{it.readPacket()}}
        assertThrows(EOFException::class.java){RawReplayInputStream(ByteArrayInputStream(byteArrayOf(0)),login).use{it.readPacket()}}
    }
}

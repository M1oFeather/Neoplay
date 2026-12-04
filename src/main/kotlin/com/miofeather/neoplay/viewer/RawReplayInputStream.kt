package com.miofeather.neoplay.viewer

import com.replaymod.replaystudio.PacketData
import com.replaymod.replaystudio.lib.viaversion.api.protocol.packet.State
import com.replaymod.replaystudio.protocol.Packet
import com.replaymod.replaystudio.protocol.PacketType
import com.replaymod.replaystudio.protocol.PacketTypeRegistry
import java.io.DataInputStream
import java.io.EOFException
import java.io.InputStream
import java.io.IOException
import com.github.steveice10.netty.buffer.Unpooled

/** Same-version replay viewing needs raw packets, not ReplayStudio's vanilla-only registry parsing. */
class RawReplayInputStream(input: InputStream, private var registry: PacketTypeRegistry) : AutoCloseable {
    private val input = DataInputStream(input)
    fun readPacket(): PacketData? {
        val first = input.read()
        if (first < 0) return null
        val time = (first shl 24) or (input.readUnsignedByte() shl 16) or (input.readUnsignedByte() shl 8) or input.readUnsignedByte()
        val length = input.readInt()
        if (time < 0 || length !in 1..(32 * 1024 * 1024)) throw IOException("Invalid replay packet header")
        val bytes = ByteArray(length); input.readFully(bytes)
        var id = 0; var offset = 0
        do {
            if (offset >= bytes.size || offset >= 5) throw IOException("Invalid replay packet id")
            val value = bytes[offset++].toInt() and 255
            id = id or ((value and 127) shl (7 * (offset - 1)))
        } while (value and 128 != 0)
        val payload = bytes.copyOfRange(offset, bytes.size)
        val packet = Packet(registry, id, Unpooled.wrappedBuffer(payload))
        registry = when (packet.type) {
            PacketType.LoginSuccess, PacketType.Reconfigure -> registry.withState(State.CONFIGURATION)
            PacketType.ConfigFinish -> registry.withState(State.PLAY)
            else -> registry
        }
        return PacketData(time.toLong(), packet)
    }
    override fun close() = input.close()
}

package com.miofeather.neoplay.api.network

import net.minecraft.network.FriendlyByteBuf
import net.minecraft.network.protocol.common.custom.CustomPacketPayload

/**
 * Interface for [CustomPacketPayload]s to indicate whether
 * they should be recorded with Neoplay or not.
 */
interface RecordablePayload {
    /**
     * Whether this payload should be recorded
     * by Neoplay.
     *
     * @return Whether the payload should be recorded.
     */
    fun shouldRecord(): Boolean

    /**
     * Writes the custom payload data manually.
     *
     * @param buf The byte buf to write to.
     */
    fun record(buf: FriendlyByteBuf)
}

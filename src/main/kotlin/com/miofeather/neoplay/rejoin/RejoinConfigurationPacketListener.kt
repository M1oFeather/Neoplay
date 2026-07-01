package com.miofeather.neoplay.rejoin

import com.miofeather.neoplay.ServerReplay
import net.minecraft.network.Connection
import net.minecraft.network.PacketSendListener
import net.minecraft.network.protocol.Packet
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket
import net.minecraft.network.protocol.common.ClientboundServerLinksPacket
import net.minecraft.network.protocol.common.custom.BrandPayload
import net.minecraft.network.protocol.configuration.ClientboundUpdateEnabledFeaturesPacket
import net.minecraft.server.network.CommonListenerCookie
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl
import net.minecraft.server.network.config.JoinWorldTask
import net.minecraft.server.network.config.SynchronizeRegistriesTask
import net.minecraft.world.flag.FeatureFlags

class RejoinConfigurationPacketListener(
    private val replay: RejoinedReplayPlayer,
    connection: Connection,
    cookies: CommonListenerCookie
): ServerConfigurationPacketListenerImpl(replay.server, connection, cookies) {
    override fun startConfiguration() {
        val server = this.replay.server
        this.send(ClientboundCustomPayloadPacket(BrandPayload(server.serverModName)))

        val serverLinks = server.serverLinks()
        if (!serverLinks.isEmpty) {
            this.send(ClientboundServerLinksPacket(serverLinks.untrust()))
        }

        this.send(ClientboundUpdateEnabledFeaturesPacket(FeatureFlags.REGISTRY.toNames(server.worldData.enabledFeatures())))

        val knownPacks = server.resourceManager.listPacks()
            .flatMap { it.location().knownPackInfo().stream() }
            .toList()
        val registries = server.registries()
        val synchronizeRegistries = SynchronizeRegistriesTask(knownPacks, registries)
        synchronizeRegistries.start(this::send)
        synchronizeRegistries.handleResponse(listOf(), this::send)

        JoinWorldTask().start(this::send)
    }

    override fun send(packet: Packet<*>, packetSendListener: PacketSendListener?) {
        try {
            this.replay.recorder.record(packet)
        } catch (e: Exception) {
            ServerReplay.logger.error(
                "Failed to record rejoin configuration packet {} for {}",
                packet,
                this.replay.original.scoreboardName,
                e
            )
        }
    }
}

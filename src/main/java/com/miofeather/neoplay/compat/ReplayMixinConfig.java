package com.miofeather.neoplay.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReplayMixinConfig implements IMixinConfigPlugin {
	private static final String MIXIN_COMPAT = "com.miofeather.neoplay.mixin.compat.";
	private static final String MIXIN_CARPET = MIXIN_COMPAT + "carpet.";
	private static final String MIXIN_C2ME = MIXIN_COMPAT + "c2me.";
	private static final String MIXIN_SERVUX = MIXIN_COMPAT + "servux.";
	private static final String MIXIN_SYNCMATICA = MIXIN_COMPAT + "syncmatica.";
	private static final String MIXIN_VMP = MIXIN_COMPAT + "vmp.";
	private static final Set<String> C2ME_REPLACED_MIXINS = Set.of(
		"com.miofeather.neoplay.mixin.chunk.ChunkHolderMixin",
		"com.miofeather.neoplay.mixin.chunk.ChunkMapMixin"
	);
	private static final String C2ME_CHUNK_SYSTEM = "com.ishland.c2me.rewrites.chunksystem.common.TheChunkSystem";
	private static final String CARPET_FAKE_PLAYER = "carpet.patches.EntityPlayerMPFake";
	private static final String CARPET_FAKE_HANDLER = "carpet.patches.NetHandlerPlayServerFake";
	private static final String VMP_TRACKING = "com.ishland.vmp.common.playerwatching.NearbyEntityTracking";
	private static final String SYNCMATICA_PAYLOAD = "ch.endte.syncmatica.network.SyncmaticaPacket$Payload";
	private static final List<String> SERVUX_PAYLOADS = List.of(
		"fi.dy.masa.servux.network.packet.ServuxEntitiesPacket",
		"fi.dy.masa.servux.network.packet.ServuxLitematicaPacket",
		"fi.dy.masa.servux.network.packet.ServuxStructuresPacket",
		"fi.dy.masa.servux.network.packet.ServuxTweaksPacket"
	);
	private static final Map<String, List<String>> COMPAT_REQUIREMENTS = Map.of(
		MIXIN_CARPET + "ChunkMapMixin", List.of(CARPET_FAKE_PLAYER),
		MIXIN_CARPET + "EntityPlayerMPFakeMixin", List.of(CARPET_FAKE_PLAYER),
		MIXIN_CARPET + "NetHandlerPlayServerFakeMixin", List.of(CARPET_FAKE_HANDLER),
		MIXIN_SERVUX + "ServuxPacketMixin", SERVUX_PAYLOADS,
		MIXIN_SYNCMATICA + "SyncmaticaPacketPayloadMixin", List.of(SYNCMATICA_PAYLOAD),
		MIXIN_VMP + "NearbyEntityTrackingMixin", List.of(VMP_TRACKING)
	);

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.startsWith(MIXIN_COMPAT)) {
			return this.shouldApplyCompatMixin(mixinClassName);
		}
		if (this.isClassPresent(C2ME_CHUNK_SYSTEM) && C2ME_REPLACED_MIXINS.contains(mixinClassName)) {
			return false;
		}
		return true;
	}

	private boolean shouldApplyCompatMixin(String mixinClassName) {
		if (mixinClassName.startsWith(MIXIN_C2ME)) {
			return this.isClassPresent(C2ME_CHUNK_SYSTEM);
		}
		List<String> requiredClasses = COMPAT_REQUIREMENTS.get(mixinClassName);
		if (requiredClasses != null) {
			for (String requiredClass : requiredClasses) {
				if (!this.isClassPresent(requiredClass)) {
					return false;
				}
			}
			return true;
		}
		return false;
	}

	private boolean isClassPresent(String className) {
		String resource = className.replace('.', '/') + ".class";
		ClassLoader loader = Thread.currentThread().getContextClassLoader();
		return loader != null && loader.getResource(resource) != null;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

}

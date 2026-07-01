package com.miofeather.neoplay.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

public class ReplayMixinConfig implements IMixinConfigPlugin {
	private static final String MIXIN_COMPAT = "com.miofeather.neoplay.mixin.compat.";
	private static final String MIXIN_C2ME = MIXIN_COMPAT + "c2me.";
	private static final Set<String> C2ME_REPLACED_MIXINS = Set.of(
		"com.miofeather.neoplay.mixin.chunk.ChunkHolderMixin",
		"com.miofeather.neoplay.mixin.chunk.ChunkMapMixin"
	);
	private static final String C2ME_CHUNK_SYSTEM = "com.ishland.c2me.rewrites.chunksystem.common.TheChunkSystem";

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

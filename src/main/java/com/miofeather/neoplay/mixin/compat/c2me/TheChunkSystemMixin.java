package com.miofeather.neoplay.mixin.compat.c2me;

import com.miofeather.neoplay.ServerReplay;
import com.miofeather.neoplay.chunk.ChunkRecordable;
import com.miofeather.neoplay.chunk.ChunkRecorder;
import com.miofeather.neoplay.chunk.ChunkRecorders;
import com.miofeather.neoplay.mixin.rejoin.ChunkMapAccessor;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.FullChunkStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.lang.reflect.Method;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

@Mixin(targets = "com.ishland.c2me.rewrites.chunksystem.common.TheChunkSystem", remap = false)
public abstract class TheChunkSystemMixin {
	@Unique private static final Set<String> replay$warnedReflectionFailures = ConcurrentHashMap.newKeySet();

	@Shadow @Final private ChunkMap tacs;

	@Inject(
		method = "onItemUpgrade",
		at = @At("HEAD"),
		remap = false
	)
	private void onLoadChunk(
		@Coerce Object holder,
		@Coerce Object statusReached,
		CallbackInfo ci
	) {
		ChunkPos pos = replay$getChunkPos(holder);
		ChunkRecordable recordable = replay$getRecordable(holder);
		if (pos == null || recordable == null) {
			return;
		}

		ServerLevel level = ((ChunkMapAccessor) this.tacs).getLevel();
		level.getServer().execute(() -> {
			for (ChunkRecorder recorder : ChunkRecorders.containing(level.dimension(), pos)) {
				recordable.addRecorder(recorder);
			}
		});
	}

	@Inject(
		method = "onItemDowngrade",
		at = @At("HEAD"),
		remap = false
	)
	private void onUnloadChunk(
		@Coerce Object holder,
		@Coerce Object statusReached,
		CallbackInfo ci
	) {
		if (replay$getChunkStatus(statusReached) != FullChunkStatus.INACCESSIBLE) {
			return;
		}

		ChunkRecordable recordable = replay$getRecordable(holder);
		if (recordable == null) {
			return;
		}

		ServerLevel level = ((ChunkMapAccessor) this.tacs).getLevel();
		level.getServer().execute(recordable::removeAllRecorders);
	}

	@Unique
	private static ChunkPos replay$getChunkPos(Object holder) {
		Object key = replay$invoke(holder, "getKey");
		return key instanceof ChunkPos pos ? pos : null;
	}

	@Unique
	private static ChunkRecordable replay$getRecordable(Object holder) {
		Object userData = replay$invoke(holder, "getUserData");
		if (userData instanceof AtomicReference<?> reference) {
			userData = reference.get();
		}
		if (userData instanceof Optional<?> optional) {
			userData = optional.orElse(null);
		}
		return userData instanceof ChunkRecordable recordable ? recordable : null;
	}

	@Unique
	private static FullChunkStatus replay$getChunkStatus(Object status) {
		Object chunkStatus = replay$invoke(status, "toChunkLevelType");
		return chunkStatus instanceof FullChunkStatus fullChunkStatus ? fullChunkStatus : null;
	}

	@Unique
	private static Object replay$invoke(Object target, String methodName) {
		if (target == null) {
			return null;
		}
		try {
			Method method = target.getClass().getMethod(methodName);
			return method.invoke(target);
		} catch (ReflectiveOperationException | RuntimeException exception) {
			String key = target.getClass().getName() + "#" + methodName;
			if (replay$warnedReflectionFailures.add(key)) {
				ServerReplay.logger.warn("Failed to read C2ME chunk system value {}", key, exception);
			}
			return null;
		}
	}
}

package com.miofeather.neoplay.util

import net.minecraft.world.phys.Vec2
import net.minecraft.world.phys.Vec3

data class ReplayMarker(
    val name: String?,
    val position: Vec3?,
    val rotation: Vec2?,
    val timestamp: Long,
    val color: Int = 0xFF0000
)

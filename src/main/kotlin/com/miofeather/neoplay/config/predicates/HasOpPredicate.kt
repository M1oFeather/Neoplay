package com.miofeather.neoplay.config.predicates

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
@SerialName("has_op")
class HasOpPredicate(
    private val level: Int
): ReplayPlayerPredicate() {
    override fun shouldRecord(context: ReplayPlayerContext): Boolean {
        return context.permissions >= this.level
    }
}
package com.miofeather.neoplay.writer.rolling

/** Encoded immutable packets, independent of Minecraft. All operations share the pool lock. */
class RollingPacketBuffer(
    val windowMillis: Long,
    val maxBytes: Long,
    private val pool: Pool,
) : AutoCloseable {
    data class Frame(val time: Long, val bytes: ByteArray, val transient: Boolean = false)
    data class Clip(val start: Long, val end: Long, val bootstrap: List<Frame>, val frames: List<Frame>) {
        val duration: Long get() = end - start
        val bytes: Long get() = (bootstrap.asSequence() + frames.asSequence()).sumOf { it.bytes.size.toLong() + 64 }
    }
    private class Segment(val time: Long) {
        val bootstrap = ArrayList<Frame>()
        val frames = ArrayList<Frame>()
        var size = 0L
    }
    class Pool(val maxBytes: Long) {
        internal val buffers = LinkedHashSet<RollingPacketBuffer>()
        fun bytes(): Long = synchronized(this) { buffers.sumOf { it.size } }
        internal fun enforce() {
            while (buffers.sumOf { it.size } > maxBytes) {
                val victim = buffers.filter { it.segments.size > 1 }.minByOrNull { it.segments.first().time }
                    ?: throw IllegalStateException("Rolling replay memory budget exhausted; reduce recorders or area")
                victim.removeFirst()
            }
        }
    }
    private val segments = java.util.ArrayDeque<Segment>()
    private var pending: Segment? = null
    private var closed = false
    private var lastTime = 0L
    private var size = 0L
    init {
        require(windowMillis > 0 && maxBytes > 0 && pool.maxBytes > 0)
        synchronized(pool) { pool.buffers.add(this) }
    }
    fun beginCheckpoint(time: Long) = synchronized(pool) {
        check(!closed) { "Replay buffer is closed" }
        check(pending == null)
        pending = Segment(maxOf(time, lastTime))
    }
    fun append(time: Long, bytes: ByteArray, transient: Boolean = false) = synchronized(pool) {
        if (closed) return@synchronized
        lastTime = maxOf(time, lastTime)
        val checkpoint = pending
        val segment = checkpoint ?: segments.peekLast() ?: error("No replay checkpoint")
        val frame = Frame(lastTime, bytes.copyOf(), transient)
        if (checkpoint != null) segment.bootstrap.add(frame) else segment.frames.add(frame)
        val cost = bytes.size.toLong() + 64
        segment.size += cost; size += cost
        while (size > maxBytes && segments.size > 1) removeFirst()
        pool.enforce()
        check(size <= maxBytes) { "Rolling replay checkpoint/current segment exceeds per-recorder budget" }
        prune(lastTime)
    }
    fun commitCheckpoint() = synchronized(pool) {
        val next = pending ?: error("No pending checkpoint")
        check(next.bootstrap.isNotEmpty()) { "Empty replay checkpoint" }
        segments.addLast(next); pending = null
        prune(lastTime)
    }
    fun clip(now: Long, duration: Long): Clip = synchronized(pool) {
        check(!closed) { "Replay buffer is closed" }
        require(duration in 1..windowMillis)
        check(pending == null) { "Checkpoint in progress; try again next tick" }
        check(segments.isNotEmpty()) { "No complete replay checkpoint yet" }
        val end = maxOf(lastTime, now)
        val start = maxOf(segments.first().time, end - duration)
        val base = segments.lastOrNull { it.time <= start } ?: segments.first()
        val frames = segments.asSequence().filter { it.time >= base.time }.flatMap { it.frames.asSequence() }
            .filter { it.time <= end && (it.time >= start || !it.transient) }.toList()
        Clip(start, end, base.bootstrap.toList(), frames)
    }
    fun bytes(): Long = synchronized(pool) { size }
    private fun prune(now: Long) {
        val cutoff = now - windowMillis
        // Preserve the last checkpoint at/before the cutoff, including its state-building delta.
        while (segments.size > 1 && segments.elementAt(1).time <= cutoff) removeFirst()
    }
    private fun removeFirst() { size -= segments.removeFirst().size }
    override fun close() = synchronized(pool) {
        closed = true; segments.clear(); pending = null; size = 0; pool.buffers.remove(this); Unit
    }
}

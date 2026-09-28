package com.anandgaur.healthfitnessai.feature.anomaly

import kotlin.random.Random

/**
 * Bounded-memory sampler using Algorithm R (reservoir sampling).
 *
 * Purpose: health histories can span years of daily records. Rather than holding an
 * unbounded list in memory while streaming through a long history (e.g. when recomputing
 * personal norms or auditing trends), this keeps a fixed-size uniformly-random sample of
 * at most [capacity] items, seen so far, using O(capacity) memory regardless of how many
 * items are streamed through [add].
 *
 * Thread-safe: all mutating/reading operations are synchronized on this instance so the
 * sampler can be fed from a background collection coroutine while read from the UI/View
 * layer.
 */
class ReservoirSampler<T>(private val capacity: Int) {

    init {
        require(capacity > 0) { "capacity must be positive" }
    }

    private val reservoir = ArrayList<T>(capacity)
    private var seenCount: Long = 0
    private val random = Random.Default
    private val lock = Any()

    /** Offers a new item from the stream. May or may not be retained, per Algorithm R. */
    fun add(item: T) {
        synchronized(lock) {
            seenCount += 1
            if (reservoir.size < capacity) {
                reservoir.add(item)
            } else {
                // Replace an existing element with decreasing probability as more items stream in.
                val j = random.nextLong(seenCount)
                if (j < capacity) {
                    reservoir[j.toInt()] = item
                }
            }
        }
    }

    /** Returns a snapshot copy of the current sample (unordered, size <= capacity). */
    fun sample(): List<T> = synchronized(lock) { reservoir.toList() }

    /** Number of items currently retained in the reservoir (not the total items seen). */
    fun size(): Int = synchronized(lock) { reservoir.size }

    /** Resets the sampler, discarding all retained items and the seen-count. */
    fun clear() {
        synchronized(lock) {
            reservoir.clear()
            seenCount = 0
        }
    }
}

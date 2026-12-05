package store

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Collects lines from fast producers and hands them over in one batch per [intervalMs],
 * so a busy stream costs one list copy and one state change per interval instead of per line.
 */
class LineBatcher(
    private val scope: CoroutineScope,
    private val intervalMs: Long = 100,
    private val flush: (List<String>) -> Unit,
) {
    private val queue = ConcurrentLinkedQueue<String>()
    private val scheduled = AtomicBoolean(false)

    fun add(line: String) {
        queue.add(line)
        if (intervalMs <= 0) {
            drain()
            return
        }
        if (scheduled.compareAndSet(false, true)) {
            scope.launch {
                delay(intervalMs)
                scheduled.set(false)
                drain()
            }
        }
    }

    fun drain() {
        val batch = ArrayList<String>()
        while (true) batch.add(queue.poll() ?: break)
        if (batch.isNotEmpty()) flush(batch)
    }
}

/** Appends [added] to this list and keeps only the newest [max] entries, copying once. */
fun List<String>.appendCapped(added: List<String>, max: Int): List<String> {
    val total = size + added.size
    val skip = (total - max).coerceAtLeast(0)
    val out = ArrayList<String>(total - skip)
    if (skip < size) out.addAll(subList(skip, size))
    out.addAll(if (skip > size) added.subList(skip - size, added.size) else added)
    return out
}

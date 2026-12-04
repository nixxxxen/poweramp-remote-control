package dev.powerampremote.phone

/** Latest local target survives intermediate snapshots when two opposing commands are in flight. */
internal class ControlTarget<T>(initial: T) {
    private data class Request<T>(val value: T, var waitForChange: Boolean)
    private var confirmed = initial
    private var request: Request<T>? = null
    val value: T
        get() {
            val active = request
            return if (active == null) confirmed else active.value
        }
    val pending get() = request != null

    fun request(next: T) {
        request = Request(next, pending && next == confirmed)
    }

    fun confirm(next: T) {
        val active = request
        if (active != null) {
            if (next != active.value) active.waitForChange = false
            else if (!active.waitForChange) request = null
        }
        confirmed = next
    }

    fun clear() {
        request = null
    }
}

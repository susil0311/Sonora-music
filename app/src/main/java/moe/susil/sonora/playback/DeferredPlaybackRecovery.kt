package moe.susil.sonora.playback

/**
 * Main-thread-confined guard for delayed playback repairs. A seek, item
 * transition or newer error invalidates an outstanding repair even if the
 * listener returns to the same media item before the I/O completes.
 */
internal class DeferredPlaybackRecovery<P : Any, I : Any, E : Any> {
    internal data class Ticket<P : Any, I : Any, E : Any>(
        val generation: Long,
        val player: P,
        val item: I,
        val error: E?,
    )

    private var generation = 0L

    fun invalidate() {
        generation++
    }

    fun capture(player: P, item: I, error: E?): Ticket<P, I, E> =
        Ticket(generation, player, item, error)

    fun allows(ticket: Ticket<P, I, E>, player: P?, item: I?, error: E?): Boolean =
        ticket.generation == generation &&
            ticket.player === player &&
            ticket.item == item &&
            ticket.error === error
}

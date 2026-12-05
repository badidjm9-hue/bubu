package dz.kherja.app.mesh.core

/**
 * Bounded LRU of message_id with expiry. A message id is remembered until its envelope's expires_at_utc (so a replay
 * after eviction-by-expiry is rejected by [MeshValidator] anyway) or until pushed out by capacity.
 */
class DedupCache(private val capacity: Int = 2048) {
    private val map = object : LinkedHashMap<String, Long>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean = size > capacity
    }

    @Synchronized fun contains(messageId: String, now: Long): Boolean {
        val exp = map[messageId] ?: return false
        if (now >= exp) { map.remove(messageId); return false }
        return true
    }

    /** true when [messageId] was new (and is now remembered); false for a duplicate. */
    @Synchronized fun markIfNew(messageId: String, expiresAt: Long, now: Long): Boolean {
        if (contains(messageId, now)) return false
        map[messageId] = expiresAt
        return true
    }

    @Synchronized fun purgeExpired(now: Long) { map.entries.removeAll { now >= it.value } }
    @Synchronized fun size(): Int = map.size
}

/** Sliding-window limiter: at most [maxPerWindow] events per peer per [windowMs] (default 10/min, contract §3 / Stitch m02). */
class PeerRateLimiter(private val maxPerWindow: Int = 10, private val windowMs: Long = 60_000L, private val maxPeers: Int = 256) {
    private val hits = object : LinkedHashMap<String, ArrayDeque<Long>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ArrayDeque<Long>>?): Boolean = size > maxPeers
    }

    @Synchronized fun tryAcquire(peer: String, now: Long): Boolean {
        val q = hits.getOrPut(peer) { ArrayDeque() }
        while (q.isNotEmpty() && now - q.first() >= windowMs) q.removeFirst()
        if (q.size >= maxPerWindow) return false
        q.addLast(now)
        return true
    }
}

/** What a peer told us in its GATT HELLO frame. [deviceTag] = [MeshCrypto.deviceTag] of its install id. */
data class MeshPeer(val ephemeralId: String, val deviceTag: String?)

/** An envelope this device holds (its own or one carried for others) plus where it came from. */
data class HeldEnvelope(val envelope: MeshEnvelope, val receivedFromPeer: String?)

/**
 * Relay rules (pure; [MeshRelayEngine] applies them):
 *  - forward only while hop_count < max_hops (max_hops ≤ 5), and the copy sent carries hop_count + 1;
 *  - never forward an expired envelope;
 *  - never send a message back to the peer it came from, nor to its origin device (deviceTag match);
 *  - forward each message at most once per peer (no re-broadcast loops);
 *  - outbound and inbound are each rate limited to 10 envelopes/min/peer.
 */
object RelayPolicy {
    fun canForward(h: HeldEnvelope, to: MeshPeer, alreadySentTo: Set<String>, now: Long): Boolean {
        val e = h.envelope
        if (now >= e.expiresAtUtc) return false
        if (e.hopCount >= e.maxHops) return false
        if (e.maxHops > MeshEnvelope.MAX_HOPS_LIMIT) return false
        if (h.receivedFromPeer != null && h.receivedFromPeer == to.ephemeralId) return false
        if (to.deviceTag != null && to.deviceTag == MeshCrypto.deviceTag(e.originDeviceId)) return false
        if (to.ephemeralId in alreadySentTo) return false
        return true
    }
}

/**
 * Stateful relay core: dedup + inbound/outbound rate limits + at-most-once-per-peer forwarding. No Android types.
 * [relayForOthers] = the user's consent: when false the engine still accepts messages addressed to this user
 * ([isForMe]) but never stores/forwards anyone else's.
 */
class MeshRelayEngine(
    private val ownDeviceId: String,
    private val dedup: DedupCache = DedupCache(),
    private val inbound: PeerRateLimiter = PeerRateLimiter(),
    private val outbound: PeerRateLimiter = PeerRateLimiter(),
) {
    sealed class Ingest {
        /** [store] = keep it to carry/forward/upload; [forMe] = this user should act on it. */
        data class Accepted(val envelope: MeshEnvelope, val store: Boolean, val forMe: Boolean) : Ingest()
        data object Duplicate : Ingest()
        data object RateLimited : Ingest()
        data object OwnMessage : Ingest()
        data object NotRelaying : Ingest()
        data class Rejected(val result: MeshValidator.Result) : Ingest()
    }

    private val sent = HashMap<String, MutableSet<String>>() // message_id -> peers it went to

    /** Registers ids that are already stored locally (after a restart) so they are not re-ingested. */
    fun remember(e: MeshEnvelope, now: Long) { dedup.markIfNew(e.messageId, e.expiresAtUtc, now) }

    @Synchronized
    fun ingest(e: MeshEnvelope, fromPeer: String, now: Long, relayForOthers: Boolean, isForMe: (MeshEnvelope) -> Boolean): Ingest {
        if (!inbound.tryAcquire(fromPeer, now)) return Ingest.RateLimited
        if (dedup.contains(e.messageId, now)) return Ingest.Duplicate
        val v = MeshValidator.validate(e, now)
        if (v != MeshValidator.Result.Ok) return Ingest.Rejected(v)
        if (e.originDeviceId == ownDeviceId) { dedup.markIfNew(e.messageId, e.expiresAtUtc, now); return Ingest.OwnMessage }
        val mine = isForMe(e)
        if (!mine && !relayForOthers) return Ingest.NotRelaying
        dedup.markIfNew(e.messageId, e.expiresAtUtc, now)
        return Ingest.Accepted(e, store = true, forMe = mine)
    }

    /** Envelopes to send to [peer] now, each already carrying hop_count + 1. Marks them as sent to that peer. */
    @Synchronized
    fun outgoingFor(peer: MeshPeer, candidates: List<HeldEnvelope>, now: Long): List<MeshEnvelope> {
        val out = ArrayList<MeshEnvelope>()
        for (h in candidates.sortedWith(compareBy({ priority(it.envelope.messageType) }, { it.envelope.createdAtUtc }))) {
            val already = sent[h.envelope.messageId] ?: emptySet()
            if (!RelayPolicy.canForward(h, peer, already, now)) continue
            if (!outbound.tryAcquire(peer.ephemeralId, now)) break
            sent.getOrPut(h.envelope.messageId) { HashSet() }.add(peer.ephemeralId)
            out += h.envelope.copy(hopCount = h.envelope.hopCount + 1)
        }
        return out
    }

    @Synchronized fun peersSentTo(messageId: String): Set<String> = sent[messageId]?.toSet() ?: emptySet()

    @Synchronized fun purge(now: Long, liveIds: Set<String>) {
        dedup.purgeExpired(now)
        sent.keys.retainAll(liveIds)
    }

    private fun priority(t: MeshMessageType) = when (t) {
        MeshMessageType.SOS_ALERT -> 0
        MeshMessageType.DRIVER_ACK, MeshMessageType.BOOKING_CONFIRM, MeshMessageType.CANCEL -> 1
        else -> 2
    }
}

package dz.kherja.app.data.repository

import dz.kherja.app.data.model.LocationUpdateRequest

/**
 * Location fixes taken while the connection is down (JVM-testable, in memory: it does NOT survive a process kill).
 * The server keeps ONE current position per driver (POST /drivers/location overwrites it and ignores `recorded_at`), so on reconnect
 * only the newest point is worth sending; older ones are dropped by design. Bounded so a long outage cannot grow memory.
 */
class LocationBuffer(private val capacity: Int = 50) {
    private val points = ArrayDeque<LocationUpdateRequest>()
    @Synchronized fun add(p: LocationUpdateRequest) { points.addLast(p); while (points.size > capacity) points.removeFirst() }
    @Synchronized fun size() = points.size
    @Synchronized fun newest(): LocationUpdateRequest? = points.lastOrNull()
    @Synchronized fun clear() = points.clear()
}

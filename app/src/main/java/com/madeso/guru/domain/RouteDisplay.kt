package com.madeso.guru.domain

/** What a route row shows in one of its info slots. Persisted by [name], so never rename constants. */
enum class RouteRowField(val label: String) {
    NONE("Nothing"),
    DISTANCE("Distance"),
    LAST_EDITED("Last edited"),
    TIMES_FOLLOWED("Times followed"),
    LAST_FOLLOWED("Last followed"),
    FASTEST("Fastest time"),
}

/** Which fields the three info slots of a route row show, and whether it shows the route on a map. */
data class RouteRowSettings(
    val bottomLeft: RouteRowField = RouteRowField.LAST_EDITED,
    val topRight: RouteRowField = RouteRowField.DISTANCE,
    val bottomRight: RouteRowField = RouteRowField.NONE,
    val map: RowMap = RowMap.NONE,
    /** Draw routes in the list and on the Routes map in the tracked path's color instead of the route color. */
    val trackColor: Boolean = false,
)

/** How often a route was followed: finished activities with it as their route. */
data class RouteFollowStats(
    val count: Int = 0,
    /** Start of the newest such activity, epoch millis. */
    val lastStart: Long? = null,
    /** The shortest active duration among them. */
    val fastestMs: Long? = null,
)

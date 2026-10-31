package com.madeso.guru.domain

enum class ActivityType(val label: String, val showsSpeed: Boolean) {
    RUN("Run", showsSpeed = false),
    WALK("Walk", showsSpeed = false),
    HIKE("Hike", showsSpeed = false),
    CYCLE("Cycle", showsSpeed = true),
    OTHER("Other", showsSpeed = true),
}

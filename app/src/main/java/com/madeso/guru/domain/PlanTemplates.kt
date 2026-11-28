package com.madeso.guru.domain

/** A section of a template interval: the section type's name and its length in seconds. */
data class TemplateSection(val type: String, val seconds: Int)

/** An event of a template week, done [timesPerWeek] times on any days. */
data class TemplateEvent(val title: String?, val timesPerWeek: Int, val sections: List<TemplateSection>)

data class PlanTemplate(val name: String, val description: String, val weeks: List<List<TemplateEvent>>)

/** Ready-made plans offered as examples. */
object PlanTemplates {
    const val WARM_UP = "Warm-up"
    const val RUN = "Run"
    const val WALK = "Walk"
    const val COOL_DOWN = "Cool-down"

    private fun session(vararg parts: Pair<String, Int>) =
        listOf(TemplateSection(WARM_UP, 300)) + parts.map { TemplateSection(it.first, it.second) } + TemplateSection(COOL_DOWN, 300)

    private fun repeat(times: Int, vararg parts: Pair<String, Int>) = (1..times).flatMap { parts.toList() }.toTypedArray()

    private fun threeTimes(vararg parts: Pair<String, Int>) = listOf(TemplateEvent(null, 3, session(*parts)))

    /** Nine weeks from walking to running 30 minutes, three sessions a week, in the style of "Couch to 5K". */
    val BEGINNER_5K = PlanTemplate(
        name = "Beginner 5K",
        description = "Nine weeks from walking to running 30 minutes, three sessions a week. Each session starts " +
            "with a 5 minute warm-up walk and ends with a 5 minute cool-down.",
        weeks = listOf(
            threeTimes(*repeat(8, RUN to 60, WALK to 90)),
            threeTimes(*repeat(6, RUN to 90, WALK to 120)),
            threeTimes(*repeat(2, RUN to 90, WALK to 90, RUN to 180, WALK to 180)),
            threeTimes(RUN to 180, WALK to 90, RUN to 300, WALK to 150, RUN to 180, WALK to 90, RUN to 300),
            listOf(
                TemplateEvent("Run 1", 1, session(*repeat(3, RUN to 300, WALK to 180))),
                TemplateEvent("Run 2", 1, session(RUN to 480, WALK to 300, RUN to 480)),
                TemplateEvent("Run 3", 1, session(RUN to 1200)),
            ),
            listOf(
                TemplateEvent("Run 1", 1, session(RUN to 300, WALK to 180, RUN to 480, WALK to 180, RUN to 300)),
                TemplateEvent("Run 2", 1, session(RUN to 600, WALK to 180, RUN to 600)),
                TemplateEvent("Run 3", 1, session(RUN to 1500)),
            ),
            threeTimes(RUN to 1500),
            threeTimes(RUN to 1680),
            threeTimes(RUN to 1800),
        ),
    )

    val ALL = listOf(BEGINNER_5K)
}

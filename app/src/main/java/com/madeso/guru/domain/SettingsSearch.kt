package com.madeso.guru.domain

/** One searchable place, e.g. a setting: its [title], where it lives ([path]) and extra words to find it by. */
data class SearchEntry<T>(val title: String, val path: String, val keywords: List<String> = emptyList(), val value: T)

object SettingsSearch {
    /**
     * Entries matching every word of [query] (case-insensitive, anywhere in the title, path or keywords), best
     * first: a title starting with the query, then a title containing every word, then the rest. Ties keep
     * their order. A blank query matches nothing.
     */
    fun <T> search(query: String, entries: List<SearchEntry<T>>): List<SearchEntry<T>> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val words = q.split(' ')
        return entries
            .mapNotNull { entry ->
                val title = normalize(entry.title)
                val all = listOf(title, normalize(entry.path)) + entry.keywords.map(::normalize)
                if (!words.all { w -> all.any { it.contains(w) } }) return@mapNotNull null
                val rank = when {
                    title.startsWith(q) -> 0
                    words.all { title.contains(it) } -> 1
                    else -> 2
                }
                rank to entry
            }
            .sortedBy { it.first }
            .map { it.second }
    }

    private fun normalize(text: String) = text.lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()
}

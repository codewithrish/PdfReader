package com.codewithrish.pdfreader.core.pdf

fun parsePages(text: String, pageCount: Int, allowDuplicates: Boolean = false): List<Int> {
    if (text.isBlank()) return (0 until pageCount).toList()
    val result = ArrayList<Int>()
    for (part in text.split(',')) {
        val segment = part.trim().split('-')
        val start = segment.first().trim().toIntOrNull()
        val end = segment.last().trim().toIntOrNull()
        require(segment.size <= 2 && start != null && end != null && start in 1..pageCount && end in 1..pageCount) {
            "Use page numbers from 1 to $pageCount, such as 1, 3-5."
        }
        val range = if (start <= end) start..end else start downTo end
        require(result.size + range.count() <= 20_000) { "The page selection is too large." }
        range.forEach { result.add(it - 1) }
    }
    return if (allowDuplicates) result else result.distinct()
}

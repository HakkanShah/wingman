package com.hakkanshah.wingman.core.report

/** What goes with a mail to the developer. The screen that shows it and the file that is attached are made from the same lines. */
class Report private constructor(val sections: List<Section>) {
    class Section(val title: String, val lines: List<String>)

    fun text(): String = buildString {
        append("Wingman report\n").append(PROMISE).append('\n')
        for (s in sections) { append('\n').append(s.title.uppercase()).append('\n'); s.lines.forEach { append(it).append('\n') } }
    }

    companion object {
        const val PROMISE = "About the app and the phone only. No chats, names, memories or API keys."

        /** [secrets] are this phone's own keys. Nothing here should hold one, and if something ever does, it stops here. */
        fun of(sections: List<Section>, secrets: List<String> = emptyList()) =
            Report(sections.filter { it.lines.isNotEmpty() }.map { s -> Section(s.title, s.lines.map { Scrub.clean(it, secrets) }) })
    }
}

/** Takes out what could be private, whatever way it got into a line. */
object Scrub {
    private val mail = Regex("""[\w.+-]+@[\w-]+\.[\w.-]+""")
    private val web = Regex("""\bhttps?://\S+""", RegexOption.IGNORE_CASE)
    private val key = Regex("""\b(?:sk|gsk|pk|rk|ghp|xai|key|bearer)[-_ ][\w-]{12,}|\bAIza[\w-]{12,}|\b(?=\w*\d)(?=\w*[A-Za-z])\w{28,}""", RegexOption.IGNORE_CASE)
    /** Not a date, which looks much the same. */
    private val phone = Regex("""(?<![\d.-])(?!\d{4}-\d\d-\d\d)\+?\d(?:[ -]?\d){8,}""")

    fun clean(line: String, secrets: List<String> = emptyList()): String {
        var s = line
        for (secret in secrets) if (secret.length >= 4) s = s.replace(secret, "[key]")
        return s.replace(web, "[address]").replace(mail, "[mail]").replace(key, "[key]").replace(phone, "[number]")
    }
}

/** An error by its kind and place. Its message is left out: Android and some libraries quote what they were working on in it. */
object Trace {
    fun of(e: Throwable, frames: Int = 14): String {
        val out = mutableListOf<String>()
        var at: Throwable? = e
        var depth = 0
        while (at != null && depth < 4) {
            out += (if (depth == 0) "" else "caused by ") + at.javaClass.name
            at.stackTrace.take(if (depth == 0) frames else 6).forEach { out += "  ${it.className}.${it.methodName}:${it.lineNumber}" }
            at = at.cause.takeIf { it !== at }
            depth++
        }
        return out.joinToString("\n")
    }

    /** The same in one line. */
    fun brief(e: Throwable): String {
        val mine = e.stackTrace.firstOrNull { it.className.startsWith("com.hakkanshah.") } ?: e.stackTrace.firstOrNull()
        return e.javaClass.simpleName + mine?.let { " at ${it.className.substringAfterLast('.')}.${it.methodName}:${it.lineNumber}" }.orEmpty()
    }
}

/** The last things that happened, oldest first. What repeats is counted and not listed again. */
class History(private val limit: Int = 200) {
    data class Entry(val at: Long, val text: String, val times: Int = 1)

    private val entries = ArrayDeque<Entry>()

    @Synchronized fun add(at: Long, text: String) {
        val last = entries.lastOrNull()
        if (last?.text == text) entries[entries.lastIndex] = last.copy(at = at, times = last.times + 1)
        else { entries += Entry(at, text); while (entries.size > limit) entries.removeFirst() }
    }

    @Synchronized fun all(): List<Entry> = entries.toList()
    @Synchronized fun clear() = entries.clear()

    fun save(): String = all().joinToString("\n") { "${it.at}\t${it.times}\t${it.text.replace("\t", " ").replace("\n", "\t")}" }

    /** What was saved comes before what has happened since. A line that makes no sense is skipped. */
    @Synchronized fun load(saved: String) {
        val old = saved.lines().mapNotNull { l ->
            val p = l.split('\t', limit = 3)
            if (p.size == 3) Entry(p[0].toLongOrNull() ?: return@mapNotNull null, p[2].replace('\t', '\n'), p[1].toIntOrNull() ?: return@mapNotNull null) else null
        }
        val since = entries.toList()
        entries.clear(); entries += (old + since).takeLast(limit)
    }
}

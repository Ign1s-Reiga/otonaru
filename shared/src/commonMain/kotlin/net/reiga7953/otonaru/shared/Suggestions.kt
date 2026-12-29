package net.reiga7953.otonaru.shared

import kotlinx.serialization.Serializable

/**
 * 検索欄・フィルター欄に出す候補（タグ・サークル・声優）。選ぶと欄の中身を [text] に置き換える。
 * [label] は画面の言語でのタグ名（サークル・声優は名前のまま）、[count] はその作品数。
 * 種類ごとの一覧（[Library.names]）では、[text] はその名前だけの検索条件。
 */
data class Suggestion(val kind: SuggestionKind, val label: String, val count: Int, val text: String)

enum class SuggestionKind(internal val namespace: String) { TAG("tag"), CIRCLE("circle"), VA("va") }

/** /api/tags/・/api/circles/・/api/vas/ の 1 件。id は種類で型が違う（声優は UUID）ので読まない。 */
@Serializable
internal data class NamedEntry(val name: String, val count: Int = 0, val i18n: Map<String, TagName> = emptyMap())

/** サイトの一覧（全件）から、入力中の語に合う候補を探す。 */
internal class SuggestionIndex(entries: Map<SuggestionKind, List<NamedEntry>>) {
    private class Candidate(val kind: SuggestionKind, val entry: NamedEntry, val keys: List<String>) {
        fun toSuggestion(language: Language, before: String = "", exclude: Boolean = false, after: String = "") = Suggestion(
            kind,
            label = if (kind == SuggestionKind.TAG) entry.i18n[language.tagKey]?.name ?: entry.name else entry.name,
            count = entry.count,
            text = before + "$" + (if (exclude) "-" else "") + kind.namespace + ":" + entry.name + "$" + after,
        )
    }

    // 打つたびに全件（1 万件ほど）を見るので、小文字にした名前を先に作っておく
    private val candidates = entries.flatMap { (kind, list) ->
        // 同じ名前の別のサークルなどがある。検索は名前でするのでまとめて出る。候補も 1 件にする
        list.groupBy { it.name }.values.map { same -> same.maxBy { it.count }.copy(count = same.sumOf { it.count }) }
            .map { entry -> Candidate(kind, entry, (listOf(entry.name) + entry.i18n.values.mapNotNull { it.name }).map { it.lowercase() }.distinct()) }
    }

    /**
     * [text] の最後の語（入力中の語）に合う候補を、前方一致・作品数の多い順に [limit] 件。
     * 語はサイトの検索構文に合わせて読む：`耳かき`・`-耳かき`（除外）・`$tag:耳`・`$-va:名前`。閉じた `$...$` や、タグ・サークル・声優以外の条件（`$rate:4$` など）には出さない。
     */
    fun suggest(text: String, language: Language, limit: Int = 8): List<Suggestion> {
        val start = currentTermStart(text)
        val term = text.substring(start)
        if (term.length > 1 && term.endsWith('$')) return emptyList()
        var body = term
        var kinds: List<SuggestionKind> = SuggestionKind.entries
        val special = body.startsWith('$')
        if (special) body = body.drop(1)
        val exclude = body.startsWith('-')
        if (exclude) body = body.drop(1)
        if (special) {
            val namespace = body.substringBefore(':', missingDelimiterValue = "")
            kinds = when (namespace) {
                "tag", "t", "tagw", "tw" -> listOf(SuggestionKind.TAG)
                "circle", "c" -> listOf(SuggestionKind.CIRCLE)
                "va", "v" -> listOf(SuggestionKind.VA)
                else -> return emptyList()
            }
            body = body.substringAfter(':')
        }
        val query = body.trim().lowercase()
        if (query.isEmpty()) return emptyList()

        return candidates.asSequence()
            .filter { it.kind in kinds }
            .mapNotNull { c ->
                when {
                    c.keys.any { it.startsWith(query) } -> 0 to c
                    c.keys.any { query in it } -> 1 to c
                    else -> null
                }
            }
            .sortedWith(compareBy<Pair<Int, Candidate>> { it.first }.thenByDescending { it.second.entry.count })
            .take(limit)
            .map { (_, c) -> c.toSuggestion(language, before = text.substring(0, start), exclude, after = " ") }
            .toList()
    }

    /** [kind] の全件を、サイトの一覧と同じく作品数の多い順に。[filter] があれば、どの言語の名前でも一部が合うものだけ。 */
    fun all(kind: SuggestionKind, filter: String, language: Language): List<Suggestion> {
        val query = filter.trim().lowercase()
        return candidates.filter { it.kind == kind && it.keys.any { key -> query in key } }
            .sortedByDescending { it.entry.count }
            .map { it.toSuggestion(language) }
    }

    /** 入力中の語の始まり。`$` が閉じていなければその `$` から（名前に空白を含められる）、閉じていれば最後の空白の後から。 */
    private fun currentTermStart(text: String): Int =
        if (text.count { it == '$' } % 2 == 1) text.lastIndexOf('$')
        else text.indexOfLast { it.isWhitespace() } + 1
}

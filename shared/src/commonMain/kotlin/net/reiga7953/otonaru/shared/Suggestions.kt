package net.reiga7953.otonaru.shared

import kotlinx.serialization.Serializable

/**
 * 検索欄・フィルター欄に出す候補（タグ・サークル・声優）。選ぶと欄の中身を [text] に置き換える。
 * [label] は画面の言語でのタグ名（サークル・声優は名前のまま）、[count] はその作品数。
 */
data class Suggestion(val kind: SuggestionKind, val label: String, val count: Int, val text: String)

enum class SuggestionKind(internal val namespace: String) { TAG("tag"), CIRCLE("circle"), VA("va") }

/** /api/tags/・/api/circles/・/api/vas/ の 1 件。id は種類で型が違う（声優は UUID）ので読まない。 */
@Serializable
internal data class NamedEntry(val name: String, val count: Int = 0, val i18n: Map<String, TagName> = emptyMap())

/** サイトの一覧（全件）から、入力中の語に合う候補を探す。 */
internal class SuggestionIndex(entries: Map<SuggestionKind, List<NamedEntry>>) {
    private class Candidate(val kind: SuggestionKind, val entry: NamedEntry, val keys: List<String>)

    // 打つたびに全件（1 万件ほど）を見るので、小文字にした名前を先に作っておく
    private val candidates = entries.flatMap { (kind, list) ->
        list.map { entry -> Candidate(kind, entry, (listOf(entry.name) + entry.i18n.values.mapNotNull { it.name }).map { it.lowercase() }.distinct()) }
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
            .map { (_, c) ->
                val label = if (c.kind == SuggestionKind.TAG) c.entry.i18n[language.tagKey]?.name ?: c.entry.name else c.entry.name
                val keyword = "$" + (if (exclude) "-" else "") + c.kind.namespace + ":" + c.entry.name + "$"
                Suggestion(c.kind, label, c.entry.count, text.substring(0, start) + keyword + " ")
            }
            .toList()
    }

    /** 入力中の語の始まり。`$` が閉じていなければその `$` から（名前に空白を含められる）、閉じていれば最後の空白の後から。 */
    private fun currentTermStart(text: String): Int =
        if (text.count { it == '$' } % 2 == 1) text.lastIndexOf('$')
        else text.indexOfLast { it.isWhitespace() } + 1
}

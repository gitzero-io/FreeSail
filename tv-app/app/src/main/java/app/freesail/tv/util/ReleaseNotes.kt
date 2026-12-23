package app.freesail.tv.util

import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** What a developer wrote about a release: plain text, and when it came out. */
data class ReleaseNotes(val text: String, val publishedAt: String?)

/** The project's page ("github.com/owner/repo") for a file from a GitHub release; null for any other link. */
fun githubProject(apkUrl: String?): String? = releaseParts(apkUrl)?.let { "github.com/${it[0]}/${it[1]}" }

/** GitHub's address for the release an APK link belongs to. Only links to one fixed release have one. */
fun releaseApi(apkUrl: String?): HttpUrl? = releaseParts(apkUrl)?.let { (owner, repo, tag) ->
    HttpUrl.Builder().scheme("https").host("api.github.com")
        .addPathSegment("repos").addPathSegment(owner).addPathSegment(repo)
        .addPathSegment("releases").addPathSegment("tags").addPathSegment(tag).build()
}

private fun releaseParts(apkUrl: String?): List<String>? {
    val u = apkUrl?.toHttpUrlOrNull() ?: return null
    val p = u.pathSegments
    if (u.host != "github.com" || p.size != 6 || p[2] != "releases" || p[3] != "download") return null
    return listOf(p[0], p[1], p[4])
}

private const val NOTES_MAX = 4000

/** Marks what was taken out, so a line left with nothing else goes too. */
private const val GONE = "\u0000"

/** Release notes are Markdown, often with HTML and links. A TV shows the words: no markup, pictures or addresses. */
fun plainNotes(markdown: String): String {
    val text = markdown.replace("\r\n", "\n")
        .replace(Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL), GONE)
        .replace(Regex("!\\[[^\\]]*]\\([^)]*\\)"), GONE)
        .replace(Regex("\\[([^\\]]+)]\\([^)]*\\)"), "$1")
        .replace(Regex("<https?://[^>]*>"), GONE)
        .replace(Regex("</?[a-zA-Z][^>]*>"), GONE)
    val lines = text.lines().mapNotNull { raw ->
        if (raw.contains("Full Changelog", ignoreCase = true) || raw.trim().startsWith("```")) return@mapNotNull null
        if (Regex("^\\s*([-*_]\\s*){3,}$").matches(raw)) return@mapNotNull null
        if (raw.trimStart().startsWith("|")) return@mapNotNull null // a table: usually files and links, and unreadable without its columns
        val hadText = raw.isNotBlank()
        val line = raw.replace(GONE, "")
            .replace(Regex("(\\s+(in|at|by))?\\s*https?://\\S+"), "")
            .replace(Regex("^\\s*#{1,6}\\s*"), "").replace(Regex("^\\s*>\\s?"), "")
            .replace(Regex("^(\\s*)[-*+]\\s+"), "$1• ")
            .replace("**", "").replace("__", "").replace("`", "")
            .replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">")
            .trimEnd()
        if (hadText && line.trim().trimEnd(':').let { it.isEmpty() || it == "•" }) null else line
    }
    return lines.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim().let { if (it.length > NOTES_MAX) it.take(NOTES_MAX).trimEnd() + "…" else it }
}

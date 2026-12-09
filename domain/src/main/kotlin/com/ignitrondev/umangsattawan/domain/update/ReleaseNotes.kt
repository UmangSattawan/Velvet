/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.domain.update

/** One line of a release's notes: a change, or a heading that groups the changes after it. */
data class ReleaseNote(val text: String, val isHeading: Boolean = false)

/** Media kind attached inside a GitHub Release description or release assets. */
enum class ReleaseMediaType { IMAGE, VIDEO }

/** A photo or video attached to a GitHub Release, ready to render without exposing raw URLs. */
data class ReleaseMedia(
    val url: String,
    val type: ReleaseMediaType,
    val caption: String? = null,
)

/** Parsed plain-text changelog lines + extracted media attachments with zero raw URLs in text. */
data class ParsedReleaseBody(
    val notes: List<ReleaseNote>,
    val media: List<ReleaseMedia>,
)

/**
 * The lines of a release's notes, as plain text for display (with all raw URLs and media tags stripped).
 */
fun parseReleaseNotes(body: String?): List<ReleaseNote> = parseReleaseBody(body).notes

/**
 * Parses a GitHub Release Markdown/HTML body into:
 * 1. [ParsedReleaseBody.media]: All uploaded photos/videos (HTML `<img>`, `<video>`/`<source>`,
 *    Markdown `![alt](url)`, bare GitHub `user-attachments/assets/...` or `user-images` URLs,
 *    and direct image/video URLs).
 * 2. [ParsedReleaseBody.notes]: Clean human-readable headings and bullets with zero raw URLs,
 *    zero Markdown image/link syntax, and zero HTML tags.
 */
fun parseReleaseBody(body: String?): ParsedReleaseBody {
    if (body.isNullOrBlank()) return ParsedReleaseBody(emptyList(), emptyList())

    val mediaByUrl = LinkedHashMap<String, ReleaseMedia>()

    fun recordMedia(rawUrl: String, preferredType: ReleaseMediaType? = null, rawCaption: String? = null) {
        val url = rawUrl.trim().trimEnd(')', ']', '>', ',', '.', ';', '"', '\'')
        if (!isSafeHttpUrl(url)) return
        val type = preferredType ?: classifyMediaUrl(url) ?: return
        val caption = sanitizeCaption(rawCaption)
        val existing = mediaByUrl[url]
        if (existing == null) {
            mediaByUrl[url] = ReleaseMedia(url = url, type = type, caption = caption)
        } else if (existing.caption == null && caption != null) {
            mediaByUrl[url] = existing.copy(caption = caption)
        }
    }

    var working = body

    // 1. Linked Markdown images: [![alt](imgUrl)](targetUrl)
    working = LINKED_MARKDOWN_IMAGE_REGEX.replace(working) { match ->
        val alt = match.groupValues[1]
        val imgUrl = match.groupValues[2]
        recordMedia(imgUrl, preferredType = classifyMediaUrl(imgUrl) ?: ReleaseMediaType.IMAGE, rawCaption = alt)
        ""
    }

    // 2. Standard Markdown images: ![alt](url "optional title")
    working = MARKDOWN_IMAGE_REGEX.replace(working) { match ->
        val alt = match.groupValues[1]
        val url = match.groupValues[2]
        recordMedia(url, preferredType = classifyMediaUrl(url) ?: ReleaseMediaType.IMAGE, rawCaption = alt)
        ""
    }

    // 3. HTML <img ... src="..." ...> (single or multi-line tags)
    working = HTML_IMG_TAG_REGEX.replace(working) { match ->
        val tag = match.value
        val src = HTML_SRC_ATTR_REGEX.find(tag)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        val alt = HTML_ALT_ATTR_REGEX.find(tag)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        if (!src.isNullOrBlank()) {
            recordMedia(src, preferredType = classifyMediaUrl(src) ?: ReleaseMediaType.IMAGE, rawCaption = alt)
        }
        ""
    }

    // 4. HTML <video ...>...</video> and standalone <video>/<source> tags
    working = HTML_VIDEO_BLOCK_REGEX.replace(working) { match ->
        val block = match.value
        HTML_SRC_ATTR_REGEX.findAll(block).forEach { attr ->
            val src = attr.groupValues[1].ifEmpty { attr.groupValues[2] }
            if (src.isNotBlank()) {
                recordMedia(src, preferredType = ReleaseMediaType.VIDEO)
            }
        }
        ""
    }
    working = HTML_VIDEO_OR_SOURCE_TAG_REGEX.replace(working) { match ->
        val src = HTML_SRC_ATTR_REGEX.find(match.value)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        if (!src.isNullOrBlank()) {
            recordMedia(src, preferredType = ReleaseMediaType.VIDEO)
        }
        ""
    }

    // 5. Markdown links [label](url) -> if url is media, capture it; always replace with label only (never raw URL)
    working = MARKDOWN_LINK_REGEX.replace(working) { match ->
        val label = match.groupValues[1].trim()
        val url = match.groupValues[2].trim()
        val mediaType = classifyMediaUrl(url)
        if (mediaType != null) {
            recordMedia(url, preferredType = mediaType, rawCaption = label)
            ""
        } else if (BARE_URL_ONLY_REGEX.matches(label)) {
            ""
        } else {
            label
        }
    }

    // 6. Bare URLs in the body: capture any GitHub attachments or direct image/video URLs, then strip ALL URLs
    working = BARE_URL_REGEX.replace(working) { match ->
        val url = match.value
        val mediaType = classifyMediaUrl(url)
        if (mediaType != null) {
            recordMedia(url, preferredType = mediaType)
        }
        ""
    }

    // 7. Strip any remaining HTML tags (e.g., <p>, <br>, <details>, <summary>, <a>)
    working = HTML_ANY_TAG_REGEX.replace(working, " ")

    val notes = working.lineSequence()
        .map { it.trim() }
        .filterNot {
            it.isEmpty() ||
                it.startsWith("**Full Changelog**", ignoreCase = true) ||
                it.startsWith("Full Changelog:", ignoreCase = true) ||
                it.equals("Full Changelog", ignoreCase = true)
        }
        .mapNotNull { line ->
            if (line.startsWith("#")) {
                val heading = clean(line.trimStart('#'))
                ReleaseNote(heading, isHeading = true)
                    .takeIf { heading.isNotEmpty() && !heading.equals("What's Changed", ignoreCase = true) }
            } else {
                val stripped = line
                    .removePrefix("- ")
                    .removePrefix("* ")
                    .removePrefix("• ")
                    .replace(AUTHOR_SUFFIX, "")
                    .replace(AUTHOR_NO_URL_SUFFIX, "")
                val text = clean(stripped)
                ReleaseNote(text).takeIf { text.isNotEmpty() && text !in DEFAULT_NOTES }
            }
        }
        .toList()

    return ParsedReleaseBody(
        notes = notes,
        media = mediaByUrl.values.toList(),
    )
}

/**
 * Classifies a URL as [ReleaseMediaType.IMAGE] or [ReleaseMediaType.VIDEO] if it points to an
 * uploaded GitHub attachment or direct image/video asset; returns null for ordinary web links.
 */
internal fun classifyMediaUrl(url: String): ReleaseMediaType? {
    val cleanPath = url.substringBefore('?').substringBefore('#').lowercase()
    if (VIDEO_EXTENSIONS.any { cleanPath.endsWith(it) }) return ReleaseMediaType.VIDEO
    if (IMAGE_EXTENSIONS.any { cleanPath.endsWith(it) }) return ReleaseMediaType.IMAGE
    // GitHub "Add file" drag-and-drop uses extensionless user-attachments/assets/<uuid> URLs
    // for both photos and videos (and older releases use user-images.githubusercontent.com or /assets/).
    if (GITHUB_ATTACHMENT_URL_REGEX.containsMatchIn(url)) return ReleaseMediaType.IMAGE
    return null
}

/** True when a URL uses GitHub's extensionless attachment path (could be either image or video). */
fun isGitHubExtensionlessAttachment(url: String): Boolean {
    val cleanPath = url.substringBefore('?').substringBefore('#').lowercase()
    if (IMAGE_EXTENSIONS.any { cleanPath.endsWith(it) } || VIDEO_EXTENSIONS.any { cleanPath.endsWith(it) }) {
        return false
    }
    return GITHUB_ATTACHMENT_URL_REGEX.containsMatchIn(url)
}

private fun sanitizeCaption(raw: String?): String? {
    val cleaned = raw
        ?.trim()
        ?.replace(HTML_ANY_TAG_REGEX, "")
        ?.replace(BARE_URL_REGEX, "")
        ?.replace(MULTI_SPACE_REGEX, " ")
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: return null
    val lower = cleaned.lowercase()
    if (lower in GENERIC_ALT_LABELS) return null
    if (UUID_LIKE_REGEX.matches(cleaned)) return null
    if (FILE_NAME_LIKE_REGEX.matches(lower)) return null
    return cleaned
}

private fun clean(text: String): String = text
    .replace("**", "")
    .replace("__", "")
    .replace("`", "")
    .replace(EMPTY_BRACKETS_REGEX, "")
    .replace(MULTI_SPACE_REGEX, " ")
    .trim()
    .trimEnd(':')
    .takeIf { it.any(Char::isLetterOrDigit) }
    .orEmpty()

private fun isSafeHttpUrl(url: String): Boolean =
    url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

private val LINKED_MARKDOWN_IMAGE_REGEX =
    Regex("""\[!\[([^]]*)]\(\s*(https?://[^\s)"']+)(?:\s+"[^"]*")?\s*\)]\(\s*https?://[^\s)]+\s*\)""", RegexOption.IGNORE_CASE)
private val MARKDOWN_IMAGE_REGEX =
    Regex("""!\[([^]]*)]\(\s*(https?://[^\s)"']+)(?:\s+"[^"]*")?\s*\)""", RegexOption.IGNORE_CASE)
private val MARKDOWN_LINK_REGEX =
    Regex("""\[([^]]+)]\(\s*(https?://[^\s)"']+)(?:\s+"[^"]*")?\s*\)""", RegexOption.IGNORE_CASE)
private val HTML_IMG_TAG_REGEX =
    Regex("""<img\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val HTML_VIDEO_BLOCK_REGEX =
    Regex("""<video\b[^>]*>.*?</video>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val HTML_VIDEO_OR_SOURCE_TAG_REGEX =
    Regex("""<(?:video|source)\b[^>]*>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val HTML_SRC_ATTR_REGEX =
    Regex("""\bsrc\s*=\s*(?:"([^"]+)"|'([^']+)')""", RegexOption.IGNORE_CASE)
private val HTML_ALT_ATTR_REGEX =
    Regex("""\balt\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
private val HTML_ANY_TAG_REGEX =
    Regex("""</?[a-zA-Z][^>]*>""", RegexOption.DOT_MATCHES_ALL)
private val BARE_URL_REGEX =
    Regex("""https?://[^\s<>"'\)\]]+""", RegexOption.IGNORE_CASE)
private val BARE_URL_ONLY_REGEX =
    Regex("""^https?://\S+$""", RegexOption.IGNORE_CASE)
private val GITHUB_ATTACHMENT_URL_REGEX =
    Regex(
        """^https?://(?:github\.com/user-attachments/assets/|user-images\.githubusercontent\.com/|github\.com/[^/\s]+/[^/\s]+/assets/)""",
        RegexOption.IGNORE_CASE,
    )
private val AUTHOR_SUFFIX = Regex("""\s+by @\S+ in https?://\S+$""")
private val AUTHOR_NO_URL_SUFFIX = Regex("""\s+by @\S+\s+in\s*$""")
private val EMPTY_BRACKETS_REGEX = Regex("""\(\s*\)|\[\s*]|<\s*>""")
private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
private val UUID_LIKE_REGEX = Regex("""^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$""")
private val FILE_NAME_LIKE_REGEX = Regex("""^(?:img|image|screenshot|screen_recording|vid|video|pxl|dsc)[-_0-9a-z]*(\.[a-z0-9]{2,5})?$""")

private val IMAGE_EXTENSIONS = setOf(".png", ".jpg", ".jpeg", ".webp", ".gif", ".bmp", ".avif")
private val VIDEO_EXTENSIONS = setOf(".mp4", ".mov", ".webm", ".mkv", ".m4v")
private val GENERIC_ALT_LABELS = setOf("image", "img", "photo", "screenshot", "picture", "video", "attachment")
private val DEFAULT_NOTES = setOf("Beta release of Auralis.", "Auralis release.")

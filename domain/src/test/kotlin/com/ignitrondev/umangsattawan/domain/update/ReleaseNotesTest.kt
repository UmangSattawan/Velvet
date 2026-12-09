/*
 * Copyright (c) 2026 IgnitronDev
 */
package com.ignitrondev.umangsattawan.domain.update

import org.junit.Assert.assertEquals
import org.junit.Test

class ReleaseNotesTest {
    private fun h(text: String) = ReleaseNote(text, isHeading = true)

    private fun n(text: String) = ReleaseNote(text)

    @Test
    fun aTagMessageWithSectionsKeepsItsHeadings(): Unit {
        val body = """
            ### Added
            - Share the current song as a story card
            - Show lyrics in Now Playing

            ### Fixed
            * Smooth Now Playing transitions
        """.trimIndent()
        assertEquals(
            listOf(h("Added"), n("Share the current song as a story card"), n("Show lyrics in Now Playing"), h("Fixed"), n("Smooth Now Playing transitions")),
            parseReleaseNotes(body),
        )
    }

    @Test
    fun githubGeneratedNotesAreCleanedUp(): Unit {
        val body = """
            ## What's Changed
            * feat: show lyrics in Now Playing by @bimaadam in https://github.com/ignitrondev/Auralis/pull/44
            * fix: smooth **Now Playing** by @bimaadam in https://github.com/ignitrondev/Auralis/pull/46

            **Full Changelog**: https://github.com/ignitrondev/Auralis/compare/v2.0.0-beta.4...v2.0.0-beta.5
        """.trimIndent()
        assertEquals(listOf(n("feat: show lyrics in Now Playing"), n("fix: smooth Now Playing")), parseReleaseNotes(body))
    }

    @Test
    fun emptyAndDefaultNotesAreNoNotes(): Unit {
        assertEquals(emptyList<ReleaseNote>(), parseReleaseNotes(null))
        assertEquals(emptyList<ReleaseNote>(), parseReleaseNotes("  \n "))
        assertEquals(emptyList<ReleaseNote>(), parseReleaseNotes("Beta release of Auralis."))
        assertEquals(listOf(n("A")), parseReleaseNotes("Auralis release.\n- A"))
    }

    @Test
    fun extractsGithubAttachedPhotosAndVideosWithZeroRawUrlsInNotes(): Unit {
        val body = """
            ### Highlights
            - New centered lyrics header
            <img width="1080" height="2400" alt="Lyrics preview" src="https://github.com/user-attachments/assets/abc-123-photo" />
            ![Screenshot](https://user-images.githubusercontent.com/12345/shot.png)
            https://github.com/user-attachments/assets/def-456-attachment
            https://cdn.example.com/demo.mp4
            - Check [Release Guide](https://example.com/guide) for details https://example.com/extra
        """.trimIndent()

        val parsed = parseReleaseBody(body)

        assertEquals(
            listOf(
                ReleaseMedia("https://user-images.githubusercontent.com/12345/shot.png", ReleaseMediaType.IMAGE, caption = null),
                ReleaseMedia("https://github.com/user-attachments/assets/abc-123-photo", ReleaseMediaType.IMAGE, caption = "Lyrics preview"),
                ReleaseMedia("https://github.com/user-attachments/assets/def-456-attachment", ReleaseMediaType.IMAGE, caption = null),
                ReleaseMedia("https://cdn.example.com/demo.mp4", ReleaseMediaType.VIDEO, caption = null),
            ),
            parsed.media,
        )
        assertEquals(
            listOf(
                h("Highlights"),
                n("New centered lyrics header"),
                n("Check Release Guide for details"),
            ),
            parsed.notes,
        )
        parsed.notes.forEach { note ->
            assertEquals("No raw http URL allowed in note: ${note.text}", false, note.text.contains("http"))
            assertEquals("No HTML tag allowed in note: ${note.text}", false, note.text.contains("<img"))
        }
    }
}

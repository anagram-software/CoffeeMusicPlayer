package com.udeshcoffee.android.data.recs

import com.udeshcoffee.android.data.subsonic.isExternal
import com.udeshcoffee.android.data.subsonic.looksLikeCover
import com.udeshcoffee.android.model.Album
import com.udeshcoffee.android.model.Artist
import com.udeshcoffee.android.model.Song
import java.text.Normalizer

/*
 * Recommendations are MusicBrainz items. To open or play one, it's looked up on the music server
 * with search3: a library item if there is one, else (through Octo-Fiesta) a streaming-provider
 * item. Same rules as the web player (lib/subsonic/match.ts, lib/recs/resolve.ts).
 */

private val MARKS = Regex("\\p{Mn}+")
private val NON_WORD = Regex("[^\\p{L}\\p{N}]+")
private val BRACKETED = Regex("\\s*[(\\[][^)\\]]*[)\\]]")
private val DASH_SUFFIX = Regex("\\s+-\\s+.*$")
private val FEAT_SUFFIX = Regex("\\s+(feat\\.?|ft\\.?|featuring)\\s.*$", RegexOption.IGNORE_CASE)
// Qualifiers that don't make a different recording. Live versions, remixes and acoustic takes do.
private val NOISE = Regex("\\b(remaster(ed)?|feat\\.?|ft\\.?|featuring|with|explicit|clean|mono|stereo|single version|album version|radio edit|deluxe|bonus track)\\b",
        RegexOption.IGNORE_CASE)

/** Lowercase, no accents or punctuation, "&" -> "and", single spaces. */
fun normalise(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFKD).replace(MARKS, "").lowercase()
                .replace("&", " and ").replace(NON_WORD, " ").trim()

/** "Song (Remastered 2011)" / "Song - 2011 Remaster" / "Song [feat. X]" -> "song". */
fun coreTitle(title: String): String {
    val stripped = title
            .replace(BRACKETED) { if (NOISE.containsMatchIn(it.value)) "" else it.value }
            .replace(DASH_SUFFIX) { if (NOISE.containsMatchIn(it.value)) "" else it.value }
            .replace(FEAT_SUFFIX, "")
    return normalise(stripped)
}

/** Title without bracketed parts, for search queries ("Song (Live at X)" -> "Song"). */
fun searchTitle(title: String): String = title.replace(BRACKETED, "").replace(DASH_SUFFIX, "").trim().ifEmpty { title }

private fun stripThe(s: String) = normalise(s).removePrefix("the ")

/** Same artist, allowing for featured artists and "The" ("Beatles" vs "The Beatles, Billy Preston"). */
fun artistMatches(wanted: String, candidate: String): Boolean {
    val a = stripThe(wanted)
    val b = stripThe(candidate)
    if (a.isEmpty() || b.isEmpty()) return false
    if (a == b) return true
    // One is the other plus more artists, on a word boundary so "hole" doesn't match "holes".
    val (shorter, longer) = if (a.length <= b.length) a to b else b to a
    return longer.startsWith("$shorter ")
}

private fun sameArtist(a: String, b: String) = stripThe(a).let { it.isNotEmpty() && it == stripThe(b) }

/** 2 = exact title, 1 = same title once edition labels are removed, 0 = not this song. */
fun matchScore(artist: String, title: String, song: Song): Int {
    if (song.title.isBlank() || !artistMatches(artist, song.artistName)) return 0
    if (looksLikeCover(song.title, song.albumName, song.artistName) && !looksLikeCover(title, artist)) return 0
    if (normalise(song.title) == normalise(title)) return 2
    return if (coreTitle(song.title) == coreTitle(title)) 1 else 0
}

/** The best song for a recommended track: a library song if there is one, else a provider song. Ties keep the server's order. */
fun pickSong(artist: String, title: String, candidates: List<Song>): Song? =
        candidates.mapNotNull { song -> matchScore(artist, title, song).takeIf { it > 0 }?.let { song to it + if (song.isExternal) 0 else 10 } }
                .maxByOrNull { it.second }?.first

/** Library first, then the server's order. */
private fun <T> best(matches: List<T>, isExternal: (T) -> Boolean): T? = matches.firstOrNull { !isExternal(it) } ?: matches.firstOrNull()

fun pickArtist(name: String, candidates: List<Artist>): Artist? = best(candidates.filter { sameArtist(name, it.name) }) { it.isExternal }

fun pickAlbum(title: String, artists: List<String>, candidates: List<Album>): Album? {
    val byArtist = { a: Album -> artists.isEmpty() || artists.any { artistMatches(it, a.artist) } }
    val exact = candidates.filter { byArtist(it) && normalise(it.title) == normalise(title) }
    // "Album (Deluxe Edition)" / "Album - Remastered" when the plain edition isn't there.
    return best(exact) { it.isExternal } ?: best(candidates.filter { byArtist(it) && coreTitle(it.title) == coreTitle(title) }) { it.isExternal }
}

/** Apple Music artwork URLs end in "/<w>x<h>bb.jpg" and serve any size; the service asks for 600. */
fun resizedArtistImage(url: String, size: Int): String =
        if ("mzstatic.com/" in url) url.replace(Regex("/\\d+x\\d+bb\\.(jpg|png|webp)$"), "/${size}x${size}bb.$1") else url

/** MusicBrainz partial dates: "2026-03-14" -> "14 Mar 2026", "2026-03" -> "Mar 2026", "2026" -> "2026". */
fun formatPartialDate(date: String?, locale: java.util.Locale = java.util.Locale.getDefault()): String? {
    if (date.isNullOrBlank()) return null
    val parts = date.split("-")
    val month = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..12 }
            ?.let { java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.SHORT, locale) } ?: return parts[0]
    val day = parts.getOrNull(2)?.toIntOrNull() ?: return "$month ${parts[0]}"
    return "$day $month ${parts[0]}"
}

package com.udeshcoffee.android.playback

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.util.Log
import android.util.Size
import com.udeshcoffee.android.BuildConfig
import com.udeshcoffee.android.data.remote.Http
import com.udeshcoffee.android.data.subsonic.SubsonicRepository
import com.udeshcoffee.android.utils.ArtworkURI
import okhttp3.Request
import org.koin.core.context.GlobalContext
import java.io.File
import java.io.FileNotFoundException
import java.security.MessageDigest

/**
 * Artwork for media sessions and browsers, as `content://` URIs that other apps can open.
 *
 * Android Auto (a separate app) only loads artwork from content URIs it can read. MediaStore's
 * legacy `albumart` URIs don't resolve from API 29 and need the audio permission, and server
 * cover URLs carry the auth token, so media items point here instead:
 * - `album/<MediaStore album ID>`: the album's thumbnail, rendered on each request (MediaStore caches it)
 * - `cover/<Subsonic cover art ID>`: the server's cover, downloaded once into the cache dir.
 *   Navidrome changes the ID when the artwork changes, so caching by ID doesn't go stale.
 *
 * Read-only and exported: it serves album covers and nothing else.
 */
class ArtworkProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw SecurityException("Artwork is read-only")
        val segments = uri.pathSegments
        if (segments.size != 2) throw FileNotFoundException(uri.toString())
        val (kind, id) = segments
        val file = try {
            when (kind) {
                KIND_ALBUM -> albumThumbnail(id.toLongOrNull() ?: throw FileNotFoundException(uri.toString()))
                KIND_COVER -> serverCover(id)
                else -> null
            }
        } catch (e: FileNotFoundException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't load artwork $uri", e)
            null
        } ?: throw FileNotFoundException(uri.toString())
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    /** A device album's artwork, written to a temporary file. */
    private fun albumThumbnail(albumId: Long): File? {
        val context = context ?: return null
        val bitmap: Bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val albumUri = ContentUris.withAppendedId(MediaStore.Audio.Albums.EXTERNAL_CONTENT_URI, albumId)
            context.contentResolver.loadThumbnail(albumUri, Size(SIZE, SIZE), null)
        } else {
            context.contentResolver.openInputStream(ContentUris.withAppendedId(ArtworkURI, albumId))
                    ?.use { android.graphics.BitmapFactory.decodeStream(it) } ?: return null
        }
        val dir = File(context.cacheDir, "artwork-album").apply { mkdirs() }
        val file = File(dir, "$albumId.jpg")
        writeAtomically(file) { out -> bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out) }
        return file
    }

    /** A server cover, from the cache or downloaded at [SIZE] px. */
    private fun serverCover(coverArt: String): File? {
        val context = context ?: return null
        val dir = File(context.cacheDir, "artwork-cover").apply { mkdirs() }
        val file = File(dir, sha1(coverArt) + ".img")
        if (file.length() > 0) return file
        val subsonic: SubsonicRepository = GlobalContext.get().get()
        val url = subsonic.coverArtUrl(coverArt, SIZE) ?: return null
        Http.client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body
            // Subsonic errors come back as JSON with status 200.
            if (body.contentType()?.type != "image") return null
            writeAtomically(file) { out -> body.byteStream().copyTo(out) }
        }
        return file
    }

    private inline fun writeAtomically(file: File, write: (java.io.OutputStream) -> Unit) {
        val tmp = File(file.parentFile, file.name + ".tmp-" + Thread.currentThread().id)
        tmp.outputStream().use(write)
        if (!tmp.renameTo(file)) tmp.delete()
    }

    private fun sha1(text: String): String =
            MessageDigest.getInstance("SHA-1").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?,
                       sortOrder: String?): Cursor? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0

    companion object {
        private const val TAG = "ArtworkProvider"
        private const val AUTHORITY = BuildConfig.APPLICATION_ID + ".artwork"
        private const val KIND_ALBUM = "album"
        private const val KIND_COVER = "cover"
        private const val SIZE = 512

        /** Artwork of a device album. */
        fun albumUri(albumId: Long): Uri = uri(KIND_ALBUM, albumId.toString())

        /** A server cover art ID's artwork, or null without one. */
        fun coverUri(coverArt: String?): Uri? = coverArt?.let { uri(KIND_COVER, it) }

        private fun uri(kind: String, id: String): Uri =
                Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(kind).appendPath(id).build()
    }
}

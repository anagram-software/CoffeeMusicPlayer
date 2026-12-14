package xyz.udesh.coffeemusic.data.recs

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException

/** One Discover section as last loaded: [category] is a [RecCategory] name. */
@Serializable
data class CachedSection(val category: String, val total: Int, val items: List<RecItem>)

@Serializable
private data class CachedDiscover(val owner: String, val sections: List<CachedSection>)

/**
 * The Discover page's sections as last loaded, so the page shows them at once on opening (and
 * offline) until the service answers. One file ([file], in no-backup storage), for one [owner] at a
 * time (Coffee Recs address, music server and user, see [owner]), so another account's lists never show.
 * Main-safe.
 */
class DiscoverCache(private val file: File) {

    suspend fun read(owner: String): List<CachedSection>? = withContext(Dispatchers.IO) {
        try {
            if (!file.exists()) return@withContext null
            RecsApi.json.decodeFromString<CachedDiscover>(file.readText()).takeIf { it.owner == owner }?.sections
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't read the Discover cache", e); null
        } catch (e: SerializationException) {
            Log.w(TAG, "Couldn't read the Discover cache", e); null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Couldn't read the Discover cache", e); null
        }
    }

    suspend fun write(owner: String, sections: List<CachedSection>) = withContext(Dispatchers.IO) {
        try {
            // Written beside it and renamed over it, so a crash never leaves half a file.
            val temp = File(file.parentFile, "${file.name}.tmp")
            temp.writeText(RecsApi.json.encodeToString(CachedDiscover(owner, sections)))
            if (!temp.renameTo(file)) temp.delete()
        } catch (e: IOException) {
            Log.w(TAG, "Couldn't write the Discover cache", e)
        }
    }

    suspend fun clear() = withContext(Dispatchers.IO) { file.delete() }

    companion object {
        private const val TAG = "DiscoverCache"

        /** Whose lists these are: the Coffee Recs address, the music server and the user it signs in as. */
        fun owner(api: RecsApi): String = "${api.baseUrl}|${api.serverUrl}|${api.username}"
    }
}


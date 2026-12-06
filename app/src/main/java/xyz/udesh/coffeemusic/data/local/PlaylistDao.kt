package xyz.udesh.coffeemusic.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import xyz.udesh.coffeemusic.data.model.PlaylistItem
import xyz.udesh.coffeemusic.data.model.UserPlaylist
import xyz.udesh.coffeemusic.data.model.UserPlaylistWithCount
import kotlinx.coroutines.flow.Flow

@Dao
abstract class PlaylistDao {

    @Query("""SELECT p.id AS id, p.name AS name, COUNT(i.id) AS song_count
              FROM playlists p LEFT JOIN playlist_items i ON i.playlist_id = p.id
              GROUP BY p.id ORDER BY p.name COLLATE NOCASE""")
    abstract fun observePlaylists(): Flow<List<UserPlaylistWithCount>>

    @Query("SELECT * FROM playlists WHERE id != :exceptId ORDER BY date_modified DESC, name COLLATE NOCASE")
    abstract suspend fun getPlaylistsExcept(exceptId: Long): List<UserPlaylist>

    @Query("SELECT * FROM playlist_items WHERE playlist_id = :playlistId ORDER BY position")
    abstract fun observeItems(playlistId: Long): Flow<List<PlaylistItem>>

    @Query("SELECT * FROM playlist_items WHERE playlist_id = :playlistId ORDER BY position")
    abstract suspend fun getItems(playlistId: Long): List<PlaylistItem>

    @Query("SELECT song_id FROM playlist_items WHERE playlist_id = :playlistId")
    abstract suspend fun getSongIds(playlistId: Long): List<Long>

    @Insert
    abstract suspend fun insertPlaylist(playlist: UserPlaylist): Long

    @Query("UPDATE playlists SET name = :name WHERE id = :playlistId")
    abstract suspend fun renamePlaylist(playlistId: Long, name: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    protected abstract suspend fun deletePlaylistRow(playlistId: Long)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :playlistId")
    protected abstract suspend fun deleteAllItems(playlistId: Long)

    @Transaction
    open suspend fun deletePlaylist(playlistId: Long) {
        deleteAllItems(playlistId)
        deletePlaylistRow(playlistId)
    }

    @Insert
    protected abstract suspend fun insertItems(items: List<PlaylistItem>)

    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_items WHERE playlist_id = :playlistId")
    protected abstract suspend fun nextPosition(playlistId: Long): Int

    @Query("DELETE FROM playlist_items WHERE id = :itemId")
    protected abstract suspend fun deleteItem(itemId: Long)

    @Query("DELETE FROM playlist_items WHERE playlist_id = :playlistId AND song_id = :songId")
    abstract suspend fun removeSong(playlistId: Long, songId: Long)

    @Query("UPDATE playlist_items SET position = :position WHERE id = :itemId")
    protected abstract suspend fun setPosition(itemId: Long, position: Int)

    @Query("UPDATE playlists SET date_modified = :time WHERE id = :playlistId")
    protected abstract suspend fun setModified(playlistId: Long, time: Long)

    @Transaction
    open suspend fun appendSongs(playlistId: Long, songIds: List<Long>) {
        val start = nextPosition(playlistId)
        insertItems(songIds.mapIndexed { i, songId -> PlaylistItem(playlistId = playlistId, songId = songId, position = start + i) })
        setModified(playlistId, System.currentTimeMillis())
    }

    @Transaction
    open suspend fun removeItem(playlistId: Long, itemId: Long) {
        deleteItem(itemId)
        renumber(getItems(playlistId))
    }

    /** Moves the entry at index [from] to index [to] (indices in play order). */
    @Transaction
    open suspend fun moveItem(playlistId: Long, from: Int, to: Int) {
        val items = getItems(playlistId).toMutableList()
        if (from !in items.indices || to !in items.indices) return
        items.add(to, items.removeAt(from))
        renumber(items)
    }

    private suspend fun renumber(items: List<PlaylistItem>) {
        items.forEachIndexed { index, item -> if (item.position != index) setPosition(item.id, index) }
    }
}

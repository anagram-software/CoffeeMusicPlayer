package xyz.udesh.coffeemusic.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import xyz.udesh.coffeemusic.data.local.LocalDatabase
import xyz.udesh.coffeemusic.di.MIGRATION_1_2

/** Upgrades from each shipped schema (app/schemas) and checks Room accepts the result. */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), LocalDatabase::class.java)

    @Test
    fun migrate1To2() {
        helper.createDatabase(DB, 1).use { db ->
            db.execSQL("INSERT INTO playlists (id, name, date_added) VALUES (1, 'Mix', 1234)")
            db.execSQL("INSERT INTO playlist_items (playlist_id, song_id, position) VALUES (1, 42, 0)")
        }
        helper.runMigrationsAndValidate(DB, 2, true, MIGRATION_1_2).use { db ->
            db.query("SELECT name, date_modified FROM playlists WHERE id = 1").use { c ->
                c.moveToFirst()
                assertEquals("Mix", c.getString(0))
                assertEquals(1234L, c.getLong(1))
            }
            db.query("SELECT COUNT(*) FROM playlist_items WHERE playlist_id = 1").use { c ->
                c.moveToFirst()
                assertEquals(1, c.getInt(0))
            }
        }
    }

    private companion object {
        const val DB = "migration-test"
    }
}

package com.spotioffline.core.database

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.spotioffline.core.model.FAVORITES_PLAYLIST_ID


/**
 * Makes sure Favorites exists every time the database is opened. Idempotent, so it also heals a database
 * rebuilt by a destructive migration, for which onCreate never fires.
 */
private const val FAVORITES_PLAYLIST_NAME = "Favorites"

object SeedBuiltInPlaylists : RoomDatabase.Callback() {
    override fun onOpen(db: SupportSQLiteDatabase) {
        val now = System.currentTimeMillis()
        db.execSQL(
            "INSERT OR IGNORE INTO `playlists` (`id`, `name`, `isBuiltIn`, `createdAt`, `modifiedAt`) " +
                "VALUES ($FAVORITES_PLAYLIST_ID, '$FAVORITES_PLAYLIST_NAME', 1, $now, $now)",
        )
    }
}

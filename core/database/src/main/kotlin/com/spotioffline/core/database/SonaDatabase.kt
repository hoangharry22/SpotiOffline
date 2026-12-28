package com.spotioffline.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.spotioffline.core.database.dao.AddedDateDao
import com.spotioffline.core.database.dao.FileTagsDao
import com.spotioffline.core.database.dao.HeldLyricsDao
import com.spotioffline.core.database.dao.AlbumDao
import com.spotioffline.core.database.dao.ArrangementDao
import com.spotioffline.core.database.dao.ArtistDao
import com.spotioffline.core.database.dao.ArtistPictureDao
import com.spotioffline.core.database.dao.BackupDao
import com.spotioffline.core.database.dao.DownloadDao
import com.spotioffline.core.database.dao.FavoriteCollectionDao
import com.spotioffline.core.database.dao.GenreDao
import com.spotioffline.core.database.dao.LyricsIndexDao
import com.spotioffline.core.database.dao.LyricsOffsetDao
import com.spotioffline.core.database.dao.MediaHashDao
import com.spotioffline.core.database.dao.OnlineHeatmapDao
import com.spotioffline.core.database.dao.PlayStatsDao
import com.spotioffline.core.database.dao.PlaylistDao
import com.spotioffline.core.database.dao.QueueItemDao
import com.spotioffline.core.database.dao.ReplayHeatmapDao
import com.spotioffline.core.database.dao.ResumePositionDao
import com.spotioffline.core.database.dao.TrackDao
import com.spotioffline.core.database.dao.TrackMoveDao
import com.spotioffline.core.database.dao.VideoBookmarkDao
import com.spotioffline.core.database.dao.VideoChapterDao
import com.spotioffline.core.database.dao.VideoExtrasDao
import com.spotioffline.core.database.dao.VideoSubtitleDao
import com.spotioffline.core.database.dao.WatchedVideoDao
import com.spotioffline.core.database.entity.AddedDateEntity
import com.spotioffline.core.database.entity.FileTagsEntity
import com.spotioffline.core.database.entity.HeldLyricsEntity
import com.spotioffline.core.database.entity.AlbumEntity
import com.spotioffline.core.database.entity.ArrangementEntity
import com.spotioffline.core.database.entity.ArtistEntity
import com.spotioffline.core.database.entity.ArtistPictureEntity
import com.spotioffline.core.database.entity.DownloadCommandEntity
import com.spotioffline.core.database.entity.DownloadCommandShortcutEntity
import com.spotioffline.core.database.entity.DownloadEntity
import com.spotioffline.core.database.entity.DownloadWatchEntity
import com.spotioffline.core.database.entity.FavoriteCollectionEntity
import com.spotioffline.core.database.entity.GenreEntity
import com.spotioffline.core.database.entity.LyricsIndexEntity
import com.spotioffline.core.database.entity.LyricsOffsetEntity
import com.spotioffline.core.database.entity.MediaHashEntity
import com.spotioffline.core.database.entity.ListenEntity
import com.spotioffline.core.database.entity.OnlineHeatmapEntity
import com.spotioffline.core.database.entity.PlayStatsEntity
import com.spotioffline.core.database.entity.PlaylistEntity
import com.spotioffline.core.database.entity.PlaylistTrackEntity
import com.spotioffline.core.database.entity.QueueItemEntity
import com.spotioffline.core.database.entity.ReplayHeatmapEntity
import com.spotioffline.core.database.entity.ResumePositionEntity
import com.spotioffline.core.database.entity.TrackEntity
import com.spotioffline.core.database.entity.VideoBookmarkEntity
import com.spotioffline.core.database.entity.VideoChapterEntity
import com.spotioffline.core.database.entity.VideoExtraReadEntity
import com.spotioffline.core.database.entity.VideoSubtitleEntity
import com.spotioffline.core.database.entity.TasteSignalEntity
import com.spotioffline.core.database.entity.WatchedVideoEntity

@Database(
    entities = [
        TrackEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        GenreEntity::class,
        QueueItemEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        PlayStatsEntity::class,
        ResumePositionEntity::class,
        ArrangementEntity::class,
        FavoriteCollectionEntity::class,
        LyricsIndexEntity::class,
        MediaHashEntity::class,
        VideoSubtitleEntity::class,
        AddedDateEntity::class,
        HeldLyricsEntity::class,
        FileTagsEntity::class,
        ReplayHeatmapEntity::class,
        DownloadEntity::class,
        OnlineHeatmapEntity::class,
        VideoChapterEntity::class,
        VideoExtraReadEntity::class,
        DownloadCommandEntity::class,
        DownloadCommandShortcutEntity::class,
        DownloadWatchEntity::class,
        VideoBookmarkEntity::class,
        WatchedVideoEntity::class,
        ListenEntity::class,
        LyricsOffsetEntity::class,
        TasteSignalEntity::class,
        ArtistPictureEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(CoverArtUrisConverter::class, ArtistIdsConverter::class)
abstract class SonaDatabase : RoomDatabase() {
    abstract fun trackDao(): TrackDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun artistPictureDao(): ArtistPictureDao
    abstract fun genreDao(): GenreDao
    abstract fun queueItemDao(): QueueItemDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun playStatsDao(): PlayStatsDao
    abstract fun resumePositionDao(): ResumePositionDao
    abstract fun arrangementDao(): ArrangementDao
    abstract fun favoriteCollectionDao(): FavoriteCollectionDao
    abstract fun lyricsIndexDao(): LyricsIndexDao
    abstract fun lyricsOffsetDao(): LyricsOffsetDao
    abstract fun trackMoveDao(): TrackMoveDao

    abstract fun mediaHashDao(): MediaHashDao
    abstract fun backupDao(): BackupDao
    abstract fun videoSubtitleDao(): VideoSubtitleDao
    abstract fun addedDateDao(): AddedDateDao
    abstract fun heldLyricsDao(): HeldLyricsDao
    abstract fun fileTagsDao(): FileTagsDao
    abstract fun replayHeatmapDao(): ReplayHeatmapDao
    abstract fun downloadDao(): DownloadDao
    abstract fun onlineHeatmapDao(): OnlineHeatmapDao
    abstract fun videoChapterDao(): VideoChapterDao
    abstract fun videoExtrasDao(): VideoExtrasDao
    abstract fun videoBookmarkDao(): VideoBookmarkDao
    abstract fun watchedVideoDao(): WatchedVideoDao

    companion object {
        const val FILE_NAME = "spotioffline.db"
    }
}

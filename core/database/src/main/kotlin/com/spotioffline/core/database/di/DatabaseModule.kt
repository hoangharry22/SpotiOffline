package com.spotioffline.core.database.di

import android.content.Context
import androidx.room.Room
import com.spotioffline.core.database.SeedBuiltInPlaylists
import com.spotioffline.core.database.SonaDatabase
import com.spotioffline.core.database.dao.AddedDateDao
import com.spotioffline.core.database.dao.DownloadDao
import com.spotioffline.core.database.dao.FileTagsDao
import com.spotioffline.core.database.dao.OnlineHeatmapDao
import com.spotioffline.core.database.dao.VideoBookmarkDao
import com.spotioffline.core.database.dao.WatchedVideoDao
import com.spotioffline.core.database.dao.VideoChapterDao
import com.spotioffline.core.database.dao.VideoExtrasDao
import com.spotioffline.core.database.dao.ReplayHeatmapDao
import com.spotioffline.core.database.dao.HeldLyricsDao
import com.spotioffline.core.database.dao.AlbumDao
import com.spotioffline.core.database.dao.ArrangementDao
import com.spotioffline.core.database.dao.ArtistDao
import com.spotioffline.core.database.dao.ArtistPictureDao
import com.spotioffline.core.database.dao.BackupDao
import com.spotioffline.core.database.dao.FavoriteCollectionDao
import com.spotioffline.core.database.dao.GenreDao
import com.spotioffline.core.database.dao.LyricsIndexDao
import com.spotioffline.core.database.dao.LyricsOffsetDao
import com.spotioffline.core.database.dao.MediaHashDao
import com.spotioffline.core.database.dao.PlayStatsDao
import com.spotioffline.core.database.dao.PlaylistDao
import com.spotioffline.core.database.dao.QueueItemDao
import com.spotioffline.core.database.dao.ResumePositionDao
import com.spotioffline.core.database.dao.TrackDao
import com.spotioffline.core.database.dao.TrackMoveDao
import com.spotioffline.core.database.dao.VideoSubtitleDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideSonaDatabase(@ApplicationContext context: Context): SonaDatabase =
        Room.databaseBuilder(context, SonaDatabase::class.java, SonaDatabase.FILE_NAME)
            // Seeds Favorites on every open.
            .addCallback(SeedBuiltInPlaylists)
            // Still a net for a version pair no migration covers. Real migrations take precedence
            // when they exist, so from v4 onward playlists and play counts survive an upgrade.
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides
    fun provideTrackDao(database: SonaDatabase): TrackDao = database.trackDao()

    @Provides
    fun providePlaylistDao(database: SonaDatabase): PlaylistDao = database.playlistDao()

    @Provides
    fun providePlayStatsDao(database: SonaDatabase): PlayStatsDao = database.playStatsDao()

    @Provides
    fun provideAlbumDao(database: SonaDatabase): AlbumDao = database.albumDao()

    @Provides
    fun provideArtistDao(database: SonaDatabase): ArtistDao = database.artistDao()

    @Provides
    fun provideArtistPictureDao(database: SonaDatabase): ArtistPictureDao = database.artistPictureDao()

    @Provides
    fun provideGenreDao(database: SonaDatabase): GenreDao = database.genreDao()

    @Provides
    fun provideQueueItemDao(database: SonaDatabase): QueueItemDao = database.queueItemDao()

    @Provides
    fun provideResumePositionDao(database: SonaDatabase): ResumePositionDao = database.resumePositionDao()

    @Provides
    fun provideArrangementDao(database: SonaDatabase): ArrangementDao = database.arrangementDao()

    @Provides
    fun provideFavoriteCollectionDao(database: SonaDatabase): FavoriteCollectionDao = database.favoriteCollectionDao()

    @Provides
    fun provideLyricsIndexDao(database: SonaDatabase): LyricsIndexDao = database.lyricsIndexDao()

    @Provides
    fun provideTrackMoveDao(database: SonaDatabase): TrackMoveDao = database.trackMoveDao()

    @Provides
    fun provideMediaHashDao(database: SonaDatabase): MediaHashDao = database.mediaHashDao()

    @Provides
    fun provideBackupDao(database: SonaDatabase): BackupDao = database.backupDao()

    @Provides
    fun provideVideoSubtitleDao(database: SonaDatabase): VideoSubtitleDao = database.videoSubtitleDao()

    @Provides
    fun provideAddedDateDao(database: SonaDatabase): AddedDateDao = database.addedDateDao()

    @Provides
    fun provideHeldLyricsDao(database: SonaDatabase): HeldLyricsDao = database.heldLyricsDao()

    @Provides
    fun provideFileTagsDao(database: SonaDatabase): FileTagsDao = database.fileTagsDao()

    @Provides
    fun provideReplayHeatmapDao(database: SonaDatabase): ReplayHeatmapDao = database.replayHeatmapDao()

    @Provides
    fun provideDownloadDao(database: SonaDatabase): DownloadDao = database.downloadDao()

    @Provides
    fun provideOnlineHeatmapDao(database: SonaDatabase): OnlineHeatmapDao = database.onlineHeatmapDao()

    @Provides
    fun provideVideoChapterDao(database: SonaDatabase): VideoChapterDao = database.videoChapterDao()

    @Provides
    fun provideVideoExtrasDao(database: SonaDatabase): VideoExtrasDao = database.videoExtrasDao()

    @Provides
    fun provideVideoBookmarkDao(database: SonaDatabase): VideoBookmarkDao = database.videoBookmarkDao()

    @Provides
    fun provideLyricsOffsetDao(database: SonaDatabase): LyricsOffsetDao = database.lyricsOffsetDao()

    @Provides
    fun provideWatchedVideoDao(database: SonaDatabase): WatchedVideoDao = database.watchedVideoDao()
}

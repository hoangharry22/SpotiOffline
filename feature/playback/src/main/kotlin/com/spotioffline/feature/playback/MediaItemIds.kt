package com.spotioffline.feature.playback

import androidx.media3.common.MediaItem

/** Every queued item belongs to the library now that the Private Folder is gone. */
internal val MediaItem.space: PlaybackSpace get() = PlaybackSpace.Library

/** This item's library track id, or null for an outside file whose media id is not a number. */
internal val MediaItem.idInSpace: Long? get() = mediaId.toLongOrNull()

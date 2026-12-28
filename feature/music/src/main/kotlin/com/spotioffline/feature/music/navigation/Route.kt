package com.spotioffline.feature.music.navigation

/** Every screen that can sit on a tab's back stack. */
sealed interface Route {
    data object Home : Route
    data object Search : Route
    data object Library : Route
    data class Album(val id: Long) : Route
    data class Artist(val id: Long) : Route
    data class Playlist(val id: Long) : Route
    data class Genre(val id: Long) : Route
    data class Folder(val path: String) : Route
    data object RecentlyPlayed : Route
    data object MostPlayed : Route
    data class Mix(val index: Int) : Route
    data object Settings : Route
    data object Equalizer : Route
}

enum class Tab(val root: Route) { Home(Route.Home), Search(Route.Search), Library(Route.Library) }

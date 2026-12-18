// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

/**
 * Pure favourites logic (core-side, on-device). Mirrors GifRecentManager's
 * storage shape (prefs JSON of GifItem fields) but favourites never expire
 * and are user-pinned. Panel wiring: long-press tile -> toggle favourite;
 * Favourites tab beside Recent (slice wiring in GifPickerView, device-verified).
 */
object GifFavourites {
    const val MAX_FAVOURITES = 100

    fun <T> toggle(current: List<T>, item: T, idOf: (T) -> String): List<T> {
        val id = idOf(item)
        return if (current.any { idOf(it) == id }) current.filter { idOf(it) != id }
        else (listOf(item) + current).take(MAX_FAVOURITES)
    }

    fun <T> isFavourite(current: List<T>, item: T, idOf: (T) -> String): Boolean =
        current.any { idOf(it) == idOf(item) }
}

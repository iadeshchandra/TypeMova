// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.gif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GifFavouritesTest {
    @Test fun toggleAddsToFrontAndRemoves() {
        var favs = GifFavourites.toggle(emptyList(), "a") { it }
        favs = GifFavourites.toggle(favs, "b") { it }
        assertEquals(listOf("b", "a"), favs)
        assertTrue(GifFavourites.isFavourite(favs, "a") { it })
        favs = GifFavourites.toggle(favs, "a") { it }
        assertEquals(listOf("b"), favs)
        assertFalse(GifFavourites.isFavourite(favs, "a") { it })
    }

    @Test fun capIsEnforced() {
        var favs = emptyList<String>()
        for (i in 0 until GifFavourites.MAX_FAVOURITES + 20)
            favs = GifFavourites.toggle(favs, "id$i") { it }
        assertEquals(GifFavourites.MAX_FAVOURITES, favs.size)
        assertEquals("id${GifFavourites.MAX_FAVOURITES + 19}", favs.first())
    }
}

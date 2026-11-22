package com.udeshcoffee.android.ui.compose.library

import org.junit.Assert.assertEquals
import org.junit.Test

class AppendNewTest {

    @Test
    fun appendsNewItems() {
        assertEquals(listOf(1, 2, 3, 4), appendNew(listOf(1, 2), listOf(3, 4)) { it })
    }

    @Test
    fun dropsItemsAlreadyLoaded() {
        // The server's list shifted by one between pages, so the last item comes back first.
        assertEquals(listOf(1, 2, 3, 4), appendNew(listOf(1, 2, 3), listOf(3, 4)) { it })
    }

    @Test
    fun dropsDuplicatesWithinAPage() {
        assertEquals(listOf(1, 2), appendNew(emptyList(), listOf(1, 2, 1)) { it })
    }

    @Test
    fun keepsOrderOfExistingItems() {
        data class Item(val id: Long, val name: String)
        val items = listOf(Item(-5, "a"), Item(-3, "b"))
        val result = appendNew(items, listOf(Item(-3, "b again"), Item(-1, "c"))) { it.id }
        assertEquals(listOf("a", "b", "c"), result.map { it.name })
    }
}

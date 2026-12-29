package app.cinekano.core

import app.cinekano.core.Models.AccountPage

class PublicCollections {
    data class Entry(
        val url: String,
        val title: String,
        val author: String,
        val count: String
    )

    data class Directory(
        val entries: List<Entry>,
        val next: String
    )

    fun directory(term: String, page: String) = Directory(emptyList(), "")
    fun items(collection: Entry, page: String) = AccountPage(emptyList(), "")
}

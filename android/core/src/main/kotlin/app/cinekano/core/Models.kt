package app.cinekano.core

object Models {
    data class Anime(
        val url: String,
        val title: String,
        val poster: String,
        val backdrop: String,
        val description: String,
        val label: String,
        val aliases: String = title,
        val seriesId: Long = 0L,
        val portraitBackdrop: String = "",
        val listedYear: Int = 0,
        val listedEpisodes: Int = 0,
        val listedRating: String = ""
    )

    data class Shelf(
        val title: String,
        val items: List<Anime>
    )

    data class Home(
        val featured: List<Anime>,
        val shelves: List<Shelf>
    )

    data class Link(
        val title: String,
        val url: String
    )

    data class Episode(
        val title: String,
        val url: String,
        val number: String,
        val languages: String,
        val available: Boolean = url.isNotBlank(),
        val seen: Boolean = false,
        val releasedAt: String = ""
    )

    data class Detail(
        val anime: Anime,
        val seasons: List<Link>,
        val episodes: List<Episode>
    )

    data class Provider(
        val name: String,
        val language: String,
        val url: String,
        val trackKey: String = language,
        val linkId: String = ""
    )

    data class EpisodePage(
        val title: String,
        val providers: List<Provider>,
        val seriesId: Long = 0L,
        val episodeId: Long = 0L,
        val seasonNumber: Int = 0,
        val episodeNumber: Int = 0,
        val movieInfo: String = "",
        val description: String = "",
    )

    data class LoginForm(
        val action: String,
        val token: String
    )

    data class Media(
        val url: String,
        val referer: String,
        val mimeType: String = ""
    )

    data class AccountPage(
        val items: List<Anime>,
        val nextUrl: String
    )

    data class Membership(
        val watchlisted: Boolean,
        val subscribed: Boolean
    )

    data class Collection(
        val id: Long,
        val title: String,
        val count: Int
    )

    data class CollectionDetails(
        val id: Long,
        val title: String,
        val description: String,
        val isPublic: Boolean
    )

    data class Comment(
        val id: Long,
        val author: String,
        val body: String,
        val spoiler: Boolean
    )

    data class CommentsPage(
        val items: List<Comment>,
        val nextPage: Int
    )

    data class CalendarEpisode(
        val date: String,
        val time: String,
        val title: String,
        val url: String,
        val poster: String,
        val language: String,
        val released: Boolean,
        val trackKey: String = "",
    )
}

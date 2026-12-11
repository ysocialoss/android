package cc.ysocial.android.post

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.api.SongsApi
import cc.ysocial.shared.contract.PostEdits
import cc.ysocial.shared.contract.ProfileCard
import cc.ysocial.shared.contract.PostSong
import cc.ysocial.shared.contract.WebsiteLink
import cc.ysocial.shared.contract.WebsitePreview
import cc.ysocial.shared.network.ApiError
import cc.ysocial.shared.network.MediaUrl
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.delay
import cc.ysocial.shared.contract.Post as ApiPost

/** Titles and icons for the website links in a post, and the card for its first one. */
data class LinkDetails(val links: List<WebsiteLink>, val previews: List<WebsitePreview>) {
    private val byHref = (previews + links.map { WebsitePreview(href = it.href, title = it.title, iconKey = it.iconKey) })
        .associateBy { it.href }

    /** What's known about [href]: its title and icon. */
    fun about(href: String): WebsitePreview? = byHref[href] ?: byHref["$href/"] ?: byHref[href.removeSuffix("/")]

    /** The preview card for [href], if the server made one. */
    fun card(href: String): WebsitePreview? =
        previews.firstOrNull { it.href == href || it.href == "$href/" || it.href == href.removeSuffix("/") }
}

/**
 * What post attachments and text need beyond the post itself: where media is loaded from, link
 * details and linked posts (loaded once and kept for a while), fresh song links, and the audio
 * player. Its maps are observable from Compose.
 */
class PostMedia(
    val baseUrl: String,
    private val client: HttpClient,
    private val posts: PostsApi,
    private val songs: SongsApi,
    private val profiles: ProfilesApi,
    val audio: PostAudioPlayer,
) {
    /** Hosts whose links are this site's own, so links to posts there become post chips. */
    val ownHosts: Set<String> = setOf(apiHost(baseUrl), "ysocial.cc", "ysocial.cns-preview.de")

    private val linkDetails = LruStateMap<String, LinkDetails>(MAX_CACHED)
    private val linkedPosts = LruStateMap<String, LinkedPost>(MAX_CACHED)
    private val linkedProfiles = LruStateMap<String, LinkedProfile>(MAX_CACHED)
    private val freshSongs = mutableStateMapOf<Long, PostSong>()
    private val loading = HashSet<String>()

    /** [post]'s link details, once [loadLinkDetails] has loaded them. */
    fun linkDetails(postId: String, version: Long?): LinkDetails? = linkDetails[key(postId, version)]

    /** Loads every page of a post's link details, unless they're loaded or loading. */
    suspend fun loadLinkDetails(postId: String, version: Long?) {
        val key = key(postId, version)
        if (linkDetails[key] != null || !loading.add("links:$key")) return
        try {
            val links = mutableListOf<WebsiteLink>()
            var previews = emptyList<WebsitePreview>()
            var offset = 0
            while (true) {
                val page = try {
                    posts.linkPreviews(postId, offset)
                } catch (_: ApiError) {
                    break
                }
                links += page.links
                if (offset == 0) previews = page.previews
                val next = page.nextOffset ?: break
                if (next <= offset) break
                offset = next
            }
            linkDetails[key] = LinkDetails(links, previews)
        } finally {
            loading.remove("links:$key")
        }
    }

    /** A post linked from another post's text; null until loaded, [LinkedPost.Missing] when it can't be shown. */
    fun linkedPost(postId: String): LinkedPost? = linkedPosts[postId]

    suspend fun loadLinkedPost(postId: String) {
        if (linkedPosts[postId] != null || !loading.add("post:$postId")) return
        try {
            linkedPosts[postId] = try {
                LinkedPost.Found(posts.post(postId))
            } catch (error: ApiError) {
                if (error.isTransient) return
                LinkedPost.Missing
            }
        } finally {
            loading.remove("post:$postId")
        }
    }

    /** A profile linked from a message, by lowercase handle; null until loaded. */
    fun linkedProfile(handle: String): LinkedProfile? = linkedProfiles[handle.lowercase()]

    suspend fun loadLinkedProfile(handle: String) {
        val key = handle.lowercase()
        if (linkedProfiles[key] != null || !loading.add("profile:$key")) return
        try {
            linkedProfiles[key] = try {
                LinkedProfile.Found(profiles.card(key))
            } catch (error: ApiError) {
                if (error.isTransient) return
                LinkedProfile.Missing
            }
        } finally {
            loading.remove("profile:$key")
        }
    }

    /** [song] as last loaded: its links fill in after posting. */
    fun song(song: PostSong): PostSong = freshSongs[song.id] ?: song

    /** Reloads [song] now and then while its links are being looked up. Run while it's shown. */
    suspend fun watchSongLinks(song: PostSong) {
        var wait = SongsApi.FIRST_POLL_MS
        while (song(song).linksPending) {
            delay(wait)
            try {
                freshSongs[song.id] = songs.song(song.id)
            } catch (_: ApiError) {
                // Try again after the next wait.
            }
            wait = (wait * 2).coerceAtMost(SongsApi.LAST_POLL_MS)
        }
    }

    suspend fun edits(postId: String): PostEdits = posts.edits(postId)

    /** Downloads media from [url] (with the session, like the API's own requests), e.g. to save it. */
    suspend fun download(url: String): DownloadedFile {
        val response = client.get(url)
        if (!response.status.isSuccess()) throw ApiError(response.status.value, "download_failed")
        val type = response.contentType()
        val extension = type?.contentSubtype?.lowercase()?.replace("jpeg", "jpg")?.takeIf { it.all(Char::isLetterOrDigit) } ?: "img"
        return DownloadedFile(response.readRawBytes(), extension)
    }

    fun image(imageId: String) = MediaUrl.postImage(baseUrl, imageId)

    fun gif(url: String) = MediaUrl.gif(baseUrl, url)

    fun resolve(url: String?) = MediaUrl.resolve(baseUrl, url)

    fun songCover(coverMd5: String?, sizePx: Int) = MediaUrl.songCover(baseUrl, coverMd5, sizePx)

    fun songPreview(songId: Long) = MediaUrl.songPreview(baseUrl, songId)

    fun linkPreviewImage(postId: String, key: String) = MediaUrl.linkPreviewImage(baseUrl, postId, key)

    fun linkPreviewIcon(postId: String, key: String) = MediaUrl.linkPreviewIcon(baseUrl, postId, key)

    // An edit can change the links, so each version has its own details.
    private fun key(postId: String, version: Long?) = "$postId:${version ?: 0}"

    private fun apiHost(url: String) = url.substringAfter("://").substringBefore('/').lowercase()
}

class DownloadedFile(val bytes: ByteArray, val extension: String)

sealed interface LinkedPost {
    data class Found(val post: ApiPost) : LinkedPost

    /** Deleted, hidden, or never there. */
    data object Missing : LinkedPost
}

sealed interface LinkedProfile {
    data class Found(val card: ProfileCard) : LinkedProfile

    /** Unknown handle, or it can't be shown. */
    data object Missing : LinkedProfile
}

/** An observable map that forgets its oldest entries past [capacity]. */
private class LruStateMap<K : Any, V : Any>(private val capacity: Int) {
    private val values = mutableStateMapOf<K, V>()
    private val order = ArrayDeque<K>()

    operator fun get(key: K): V? = values[key]

    operator fun set(key: K, value: V) {
        if (values.put(key, value) == null) order.addLast(key)
        while (order.size > capacity) values.remove(order.removeFirst())
    }
}

private const val MAX_CACHED = 300

/** Provided by the app; previews leave it null, and attachments that need it are left out. */
val LocalPostMedia = staticCompositionLocalOf<PostMedia?> { null }

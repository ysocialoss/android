package cc.ysocial.android

import android.app.Application
import android.os.Build
import cc.ysocial.android.activity.NotificationsController
import cc.ysocial.android.dm.DmController
import cc.ysocial.android.dm.KeystoreDmStore
import cc.ysocial.android.relations.RelationsController
import cc.ysocial.shared.api.BlocksApi
import cc.ysocial.shared.dm.DmApi
import cc.ysocial.shared.dm.DmTrust
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import cc.ysocial.android.auth.KeystoreTokenStore
import cc.ysocial.android.auth.SessionController
import cc.ysocial.android.home.HomeFeedController
import cc.ysocial.android.auth.AuthState
import cc.ysocial.android.post.PostAudioPlayer
import cc.ysocial.android.post.PostAuthor
import cc.ysocial.android.post.PostInteractions
import cc.ysocial.android.post.PostMedia
import cc.ysocial.android.post.PostTranslations
import cc.ysocial.android.post.menu.PostMenuController
import cc.ysocial.android.realtime.RealtimeController
import cc.ysocial.shared.api.AuthApi
import cc.ysocial.shared.api.BuildChangelogApi
import cc.ysocial.android.changelog.ChangelogController
import cc.ysocial.shared.api.DmSocket
import cc.ysocial.shared.api.LiveFeed
import cc.ysocial.shared.api.NotificationsApi
import cc.ysocial.shared.api.PostsApi
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.api.GifsApi
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.shared.api.ReportsApi
import cc.ysocial.shared.api.SongsApi
import cc.ysocial.shared.api.SuggestionsApi
import cc.ysocial.shared.network.HttpClientFactory
import cc.ysocial.shared.network.SessionAuth
import cc.ysocial.android.post.composer.ComposerApis
import cc.ysocial.android.post.composer.PostComposers
import io.ktor.client.HttpClient
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.gif.AnimatedImageDecoder
import coil3.gif.GifDecoder
import kotlinx.coroutines.MainScope
import cc.ysocial.android.account.AccountApis
import cc.ysocial.android.push.PushController
import cc.ysocial.android.search.RecentSearches
import cc.ysocial.android.voicechat.VoiceChatController
import cc.ysocial.shared.api.SearchApi
import cc.ysocial.android.home.HomeFeeds
import cc.ysocial.android.home.FollowingPosition
import cc.ysocial.android.home.TrendingTopics
import cc.ysocial.android.feed.FeedTracker
import cc.ysocial.android.presence.PresenceController
import cc.ysocial.shared.api.PresenceApi
import coil3.svg.SvgDecoder
import cc.ysocial.android.ui.AppSounds
import cc.ysocial.android.dm.CallsController
import cc.ysocial.shared.dm.DmCallsApi
import cc.ysocial.android.celebrations.CelebrationsController
import cc.ysocial.shared.api.CelebrationsApi
import cc.ysocial.android.advent.AdventController
import cc.ysocial.shared.api.AdventApi

/** Holds what lives as long as the process: the API client and the signed-in session. */
class YsocialApp : Application(), SingletonImageLoader.Factory {

    /** Coil, with animated GIF / WebP support for GIFs in posts and Messages. */
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components {
                add(SvgDecoder.Factory())
                if (Build.VERSION.SDK_INT >= 28) add(AnimatedImageDecoder.Factory()) else add(GifDecoder.Factory())
            }
            .build()

    /** Work that outlives a screen. */
    val scope = MainScope()

    lateinit var httpClient: HttpClient
        private set

    lateinit var session: SessionController
        private set

    lateinit var profiles: ProfilesApi
        private set

    lateinit var homeFeeds: HomeFeeds
        private set

    lateinit var postInteractions: PostInteractions
        private set

    lateinit var realtime: RealtimeController
        private set

    lateinit var dm: DmController
        private set

    /** What others did with the viewer's posts, for the Activity tab and its badge. */
    lateinit var notifications: NotificationsController
        private set

    lateinit var posts: PostsApi
        private set

    lateinit var feed: FeedApi
        private set

    /** What's being talked about, above the latest posts. */
    lateinit var trending: TrendingTopics
        private set

    /** What the viewer looks at, for those who chose a personalised feed. */
    lateinit var feedTracker: FeedTracker
        private set

    /** When to show "What's new" after an update. */
    lateinit var changelog: ChangelogController
        private set

    /** The post composers, kept while the app runs. */
    lateinit var composers: PostComposers
        private set

    /** The menu on posts: edit, delete, pin, save and report. */
    lateinit var postMenu: PostMenuController
        private set

    /** Who the viewer follows and blocks. */
    lateinit var relations: RelationsController
        private set

    /** Posts translated to the phone's language. */
    lateinit var translations: PostTranslations
        private set

    /** Finds people by name, and topics. */
    lateinit var suggestions: SuggestionsApi
        private set

    lateinit var search: SearchApi
        private set

    lateinit var recentSearches: RecentSearches
        private set

    /** Editing the profile, and the settings. */
    lateinit var accountApis: AccountApis
        private set

    /** This phone's push notifications. */
    lateinit var push: PushController
        private set

    /** The viewer's status, and their friends'. */
    lateinit var presence: PresenceController
        private set

    /** Calls in the viewer's chats. */
    lateinit var calls: CallsController
        private set

    /** The voice chat this phone is in. */
    lateinit var voiceChat: VoiceChatController
        private set

    /** Media and link previews for post attachments, and the player for their audio. */
    lateinit var postMedia: PostMedia
        private set

    /** How this phone is listed among the account's chat devices, e.g. "Google Pixel 9". */
    private fun deviceLabel(): String {
        val maker = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        return (if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model").take(60).ifBlank { "Android phone" }
    }

    /** Seasons and special days: the logo, hats and the Advent calendar. */
    lateinit var celebrations: CelebrationsController
        private set

    /** The viewer's Advent calendar. */
    lateinit var advent: AdventController
        private set

    override fun onCreate() {
        super.onCreate()
        val tokenStore = KeystoreTokenStore(this)
        httpClient = HttpClientFactory.create(
            baseUrl = BuildConfig.API_URL,
            auth = SessionAuth.Token(tokenStore),
        )
        feed = FeedApi(httpClient)
        feedTracker = FeedTracker({ feed }, scope)
        posts = PostsApi(httpClient, seenAt = feedTracker::header)
        trending = TrendingTopics.create(this, feed, scope)
        profiles = ProfilesApi(httpClient)
        // Its own client: the changelog is on GitHub, so the session token must not go along.
        val changelogApi = BuildChangelogApi(HttpClientFactory.create(BuildConfig.CHANGELOG_URL), BuildConfig.CHANGELOG_URL)
        changelog = ChangelogController.create(this, changelogApi, BuildConfig.VERSION_CODE, BuildConfig.VERSION_NAME, scope)
        postMedia = PostMedia(BuildConfig.API_URL, httpClient, posts, SongsApi(httpClient), profiles, PostAudioPlayer(this, scope))
        homeFeeds = HomeFeeds(
            latest = HomeFeedController({ cursor, _ -> feed.latest(cursor) }, posts, scope),
            following = HomeFeedController(feed::following, posts, scope),
            position = FollowingPosition.create(this),
        )
        session = SessionController(
            baseUrl = BuildConfig.API_URL,
            authApi = AuthApi(httpClient, tokenStore),
            tokenStore = tokenStore,
            scope = scope,
            setPersonalized = { feed.setPersonalized(it) },
            waitlist = getSharedPreferences("waitlist", MODE_PRIVATE),
        )
        postInteractions = PostInteractions(
            api = posts,
            scope = scope,
            signedIn = { session.state is AuthState.Active },
            approved = { (session.state as? AuthState.Active)?.session?.pendingApproval != true },
            viewer = {
                (session.state as? AuthState.Active)?.session?.user?.let {
                    PostAuthor(displayName = it.displayName, handle = it.handle, avatarUrl = it.avatarUrl, id = it.id, paint = it.paint, eveStar = it.eveStar)
                }
            },
        )
        composers = PostComposers(
            context = this,
            apis = ComposerApis(BuildConfig.API_URL, httpClient, tokenStore::get),
            scope = scope,
            canPost = { postInteractions.canReply },
        )
        suggestions = SuggestionsApi(httpClient)
        search = SearchApi(httpClient)
        recentSearches = RecentSearches.create(this)
        accountApis = AccountApis(httpClient, tokenStore::get)
        val callsApi = DmCallsApi(httpClient)
        calls = CallsController(callsApi, scope, selfId = { (session.state as? AuthState.Active)?.session?.user?.id })
        voiceChat = VoiceChatController(
            this,
            accountApis.voiceChats,
            callsApi,
            scope,
            onJoin = { postMedia.audio.pause() },
            onCallLeft = calls::left,
        )
        push = PushController(this, accountApis.notifications, scope)
        translations = PostTranslations(
            api = posts,
            scope = scope,
            available = { (session.state as? AuthState.Active)?.session?.translation == true && postInteractions.canReply },
        )
        relations = RelationsController(profiles, BlocksApi(httpClient), postInteractions, scope)
        postMenu = PostMenuController(posts, ReportsApi(httpClient), postInteractions, relations, scope, newComposer = composers::edit)
        dm = DmController(
            api = DmApi(httpClient),
            trust = DmTrust(KeystoreDmStore(this)),
            scope = scope,
            gifs = GifsApi(httpClient),
            suggestions = suggestions,
            baseUrl = BuildConfig.API_URL,
            deviceLabel = deviceLabel(),
            deviceKind = if (resources.configuration.smallestScreenWidthDp >= 600) "tablet" else "phone",
            soundAllowed = { !presence.doNotDisturb },
            playSound = { AppSounds.play(this, R.raw.message) },
        )
        notifications = NotificationsController(NotificationsApi(httpClient), scope)
        presence = PresenceController(PresenceApi(httpClient), scope)
        celebrations = CelebrationsController(CelebrationsApi(httpClient), getSharedPreferences("celebrations", MODE_PRIVATE), scope)
        advent = AdventController(AdventApi(httpClient), celebrations, getSharedPreferences("celebrations", MODE_PRIVATE), scope)
        realtime = RealtimeController(
            liveFeed = LiveFeed(httpClient),
            dmSocket = DmSocket(httpClient, BuildConfig.API_URL),
            homeFeeds = homeFeeds,
            dm = dm,
            notifications = notifications,
            session = session,
            scope = scope,
            presence = presence,
            calls = calls,
            postMenu = postMenu,
        )
        // Realtime only while some screen of the app is visible; it catches up when it's back.
        // Per process, not per activity: the launcher aliases can briefly run a second instance.
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                realtime.start()
                celebrations.start()
            }

            override fun onStop(owner: LifecycleOwner) {
                realtime.stop()
                celebrations.stop(this@YsocialApp)
                feedTracker.flush()
                // Nothing shows what's playing once the app is gone, so it doesn't keep playing.
                postMedia.audio.pause()
            }
        })
    }
}

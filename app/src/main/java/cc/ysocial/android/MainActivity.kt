package cc.ysocial.android

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import cc.ysocial.android.auth.AcceptTermsScreen
import cc.ysocial.android.auth.AuthLoadingScreen
import cc.ysocial.android.auth.AuthState
import cc.ysocial.android.auth.OnboardingScreen
import cc.ysocial.android.auth.SessionController
import cc.ysocial.android.auth.SignedOutProfileScreen
import cc.ysocial.android.auth.UnreachableScreen
import cc.ysocial.android.home.HomeFeeds
import cc.ysocial.android.home.HomeFeedScreen
import cc.ysocial.android.navigation.MainScreen
import cc.ysocial.android.post.LocalPostInteractions
import cc.ysocial.android.post.PostInteractions
import cc.ysocial.android.post.LocalOpenPost
import cc.ysocial.android.post.LocalPostMedia
import cc.ysocial.android.post.PostScreen
import cc.ysocial.android.post.SavedPostsOverlay
import cc.ysocial.android.post.menu.LocalPostMenu
import cc.ysocial.android.post.menu.PostMenuController
import cc.ysocial.android.post.menu.PostMenuHost
import cc.ysocial.android.post.LocalReplyHandler
import cc.ysocial.android.post.Post
import cc.ysocial.android.relations.LocalRelations
import cc.ysocial.android.relations.RelationsController
import cc.ysocial.android.relations.RelationsHost
import cc.ysocial.shared.api.FeedApi
import cc.ysocial.shared.api.PostsApi
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.toMutableStateList
import cc.ysocial.android.realtime.RealtimeController
import cc.ysocial.android.dm.DmController
import cc.ysocial.android.activity.ActivityScreen
import cc.ysocial.android.activity.NotificationsController
import cc.ysocial.android.dm.DmSettingsScreen
import cc.ysocial.android.dm.MessagesAccess
import cc.ysocial.android.dm.MessagesScreen
import cc.ysocial.android.dm.ThreadScreen
import cc.ysocial.android.post.LocalQuoteHandler
import cc.ysocial.android.share.LocalShare
import cc.ysocial.android.share.ShareSheet
import cc.ysocial.android.share.ShareTarget
import cc.ysocial.android.share.ShareImageDialog
import cc.ysocial.android.share.openInBrowser
import cc.ysocial.android.post.LocalPostTranslations
import cc.ysocial.android.post.PostTranslations
import cc.ysocial.shared.api.SuggestionsApi
import cc.ysocial.android.post.composer.PostComposerDialog
import cc.ysocial.android.post.composer.PostComposers
import cc.ysocial.android.post.ApprovalPromptDialog
import cc.ysocial.android.post.SignInPromptDialog
import cc.ysocial.android.post.interactionErrorMessage
import cc.ysocial.shared.network.ApiError
import cc.ysocial.android.navigation.SignedInAccount
import cc.ysocial.android.profile.AccountProfileScreen
import cc.ysocial.android.profile.UserProfileScreen
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalOpenTopic
import cc.ysocial.android.post.TopicScreen
import cc.ysocial.shared.contract.ProfilePage
import cc.ysocial.shared.api.ProfilesApi
import cc.ysocial.android.settings.AppearanceSettings
import cc.ysocial.android.settings.isDark
import cc.ysocial.android.ui.theme.YsocialTheme
import cc.ysocial.android.update.UpdateGate
import cc.ysocial.android.changelog.ChangelogController
import cc.ysocial.android.changelog.ChangelogOverlay
import cc.ysocial.android.changelog.WhatsNewSheet
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.res.stringResource
import cc.ysocial.android.account.AccountApis
import cc.ysocial.android.profile.edit.EditProfileOverlay
import cc.ysocial.android.push.OpenTarget
import cc.ysocial.android.push.PushController
import cc.ysocial.android.push.PushNotification
import cc.ysocial.android.R
import cc.ysocial.android.search.RecentSearches
import cc.ysocial.android.search.SearchOverlay
import cc.ysocial.android.settings.AccountSection
import cc.ysocial.android.settings.BlockedAccountsOverlay
import cc.ysocial.android.settings.ConnectionsSettings
import cc.ysocial.android.ui.components.LocalNamePaintsDisabled
import cc.ysocial.android.voicechat.LocalVoiceChat
import cc.ysocial.android.voicechat.VoiceChatController
import cc.ysocial.android.voicechat.VoiceChatHost
import cc.ysocial.android.voicechat.VoiceChatTarget
import cc.ysocial.shared.api.SearchApi
import cc.ysocial.android.home.TrendingTopics
import cc.ysocial.android.feed.FeedTracker
import cc.ysocial.android.feed.LocalFeedTracker
import cc.ysocial.android.feed.LocalFeedPlace
import cc.ysocial.android.feed.FeedPlace
import cc.ysocial.shared.api.FeedSurface
import cc.ysocial.shared.api.FeedEventType
import cc.ysocial.android.ui.components.LocalNamePaintsStill
import cc.ysocial.android.presence.LocalPresence
import cc.ysocial.android.presence.PresenceController
import cc.ysocial.android.presence.StatusSheet
import cc.ysocial.android.navigation.BottomNavTab
import cc.ysocial.android.navigation.ShowTab
import cc.ysocial.android.dm.CallsController
import cc.ysocial.android.dm.IncomingCall
import cc.ysocial.android.dm.LocalCalls
import cc.ysocial.android.dm.title
import cc.ysocial.android.auth.BanDialog
import cc.ysocial.android.auth.EnterInviteDialog
import cc.ysocial.android.auth.FeedChoiceDialog
import cc.ysocial.android.auth.InviteScreen
import cc.ysocial.android.auth.InviteViewer
import cc.ysocial.android.auth.WelcomeDialog
import cc.ysocial.android.navigation.TopBanner
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.moderation.ModerationOverlay
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalUriHandler
import cc.ysocial.android.share.SiteLinks
import cc.ysocial.android.share.inApp
import cc.ysocial.android.ui.OfflineNotice
import cc.ysocial.android.home.FollowingScreen
import cc.ysocial.android.search.SearchScreen
import cc.ysocial.android.post.SavedPostsScreen
import cc.ysocial.android.settings.NavigationSettingsOverlay
import cc.ysocial.android.celebrations.LocalCelebrations
import cc.ysocial.android.ui.components.LocalEveStarSince
import cc.ysocial.android.advent.AdventController
import cc.ysocial.android.advent.LocalAdvent
import cc.ysocial.android.celebrations.LocalOwnPicture
import cc.ysocial.shared.network.MediaUrl
import cc.ysocial.android.celebrations.OwnPicture
import cc.ysocial.android.advent.AdventCalendarOverlay
import cc.ysocial.android.home.HomeMenuItem

// Same scrims enableEdgeToEdge() uses by default for 3-button navigation.
private val LightNavScrim = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val DarkNavScrim = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

class MainActivity : ComponentActivity() {
    /** What a tapped notification leads to, until it's shown. */
    private var opening by mutableStateOf<OpenTarget?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val appearance = AppearanceSettings(applicationContext)
        val session = (application as YsocialApp).session
        // Started by the sign-in redirect while the app wasn't running.
        if (savedInstanceState == null) handleRedirect(intent)
        setContent {
            val dark = appearance.isDark()
            // Status and nav bar icons follow the app's theme, not the system's.
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT,
                    ) { dark },
                    navigationBarStyle = SystemBarStyle.auto(LightNavScrim, DarkNavScrim) { dark },
                )
                onDispose {}
            }
            YsocialTheme(darkTheme = dark, oledBlack = appearance.oledDark) {
                val app = application as YsocialApp
                OfflineNotice {
                UpdateGate {
                    CompositionLocalProvider(
                        LocalPostMedia provides app.postMedia,
                        LocalCelebrations provides app.celebrations,
                        LocalAdvent provides app.advent,
                        LocalEveStarSince provides app.celebrations.today.eveStarSince,
                    ) {
                        AuthGate(
                            session = session,
                            profiles = app.profiles,
                            homeFeeds = app.homeFeeds,
                            interactions = app.postInteractions,
                            realtime = app.realtime,
                            dm = app.dm,
                            notifications = app.notifications,
                            posts = app.posts,
                            feed = app.feed,
                            trending = app.trending,
                            feedTracker = app.feedTracker,
                            composers = app.composers,
                            postMenu = app.postMenu,
                            relations = app.relations,
                            appearance = appearance,
                            changelog = app.changelog,
                            translations = app.translations,
                            suggestions = app.suggestions,
                            search = app.search,
                            recentSearches = app.recentSearches,
                            accountApis = app.accountApis,
                            advent = app.advent,
                            push = app.push,
                            voiceChat = app.voiceChat,
                            presence = app.presence,
                            calls = app.calls,
                            opening = opening,
                            onOpenLink = { opening = it },
                            onOpened = { opening = null },
                        )
                    }
                }
                }
            }
        }
    }

    // singleTask: the sign-in redirect comes back to this activity and closes the Custom Tab.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleRedirect(intent)
    }

    private fun handleRedirect(intent: Intent?) {
        if (intent?.action == PushNotification.ACTION_OPEN) {
            opening = intent.getStringExtra(PushNotification.EXTRA_PATH)?.let(OpenTarget::of)
            return
        }
        val uri = intent?.takeIf { it.action == Intent.ACTION_VIEW }?.data ?: return
        if ((application as YsocialApp).session.handleRedirect(uri)) return
        // A link to the site.
        opening = uri.inApp() ?: return
    }
}

/**
 * The app, with sign-in steps laid over it. The main screen stays composed underneath, so the
 * selected tab survives signing in and out. Signed out, the app stays usable and the Profile tab
 * offers sign-in.
 */
@Composable
private fun AuthGate(
    session: SessionController,
    profiles: ProfilesApi,
    homeFeeds: HomeFeeds,
    interactions: PostInteractions,
    realtime: RealtimeController,
    dm: DmController,
    notifications: NotificationsController,
    posts: PostsApi,
    feed: FeedApi,
    trending: TrendingTopics,
    feedTracker: FeedTracker,
    composers: PostComposers,
    postMenu: PostMenuController,
    relations: RelationsController,
    appearance: AppearanceSettings,
    changelog: ChangelogController,
    translations: PostTranslations,
    suggestions: SuggestionsApi,
    search: SearchApi,
    recentSearches: RecentSearches,
    accountApis: AccountApis,
    advent: AdventController,
    push: PushController,
    voiceChat: VoiceChatController,
    presence: PresenceController,
    calls: CallsController,
    opening: OpenTarget?,
    onOpenLink: (OpenTarget) -> Unit,
    onOpened: () -> Unit,
) {
    val context = LocalContext.current
    val state = session.state
    val active = (state as? AuthState.Active)?.session
    val account = active?.let {
        SignedInAccount(
            displayName = it.user.displayName,
            handle = it.user.handle,
            pronouns = it.user.pronouns,
            avatarUrl = it.user.avatarUrl,
        )
    }
    // Likes, reposts and what's visible depend on who is looking: reload when that changes. Not
    // while the session is still being read, so the start doesn't load the feed twice.
    val viewerKnown = state !is AuthState.Loading
    // The profile tab is disposed when swiped away; its last page stays here, per viewer.
    val profileCache = remember(account?.handle) { HashMap<String, ProfilePage>() }
    // The streams are filtered for the viewer; DMs need an approved, unbanned account.
    val dmAllowed = active != null && !active.pendingApproval && active.ban == null
    LaunchedEffect(account?.handle, dmAllowed, viewerKnown) {
        if (viewerKnown) realtime.viewerChanged(dmAllowed)
    }
    val dmUserId = if (dmAllowed) active?.user?.id else null
    LaunchedEffect(dmUserId, viewerKnown) {
        if (viewerKnown) {
            dm.viewerChanged(dmUserId)
            presence.viewerChanged(dmUserId)
            advent.viewerChanged(dmUserId)
        }
    }
    LaunchedEffect(account?.handle, dmUserId, viewerKnown) { if (viewerKnown) homeFeeds.viewerChanged(dmUserId) }
    val trackFeed = dmAllowed && active?.user?.feedPersonalize == true && !active.feedChoiceNeeded
    LaunchedEffect(trackFeed) { feedTracker.enable(trackFeed) }
    // On the waitlist the list can be read (it's empty), but nothing marked as read.
    val notificationsUserId = if (active != null && active.ban == null) active.user.id else null
    LaunchedEffect(notificationsUserId, dmAllowed, viewerKnown) {
        if (viewerKnown) notifications.viewerChanged(notificationsUserId, canWrite = dmAllowed)
    }
    val messagesAccess = when {
        active == null -> MessagesAccess.SignedOut
        !dmAllowed -> MessagesAccess.Waitlisted
        else -> MessagesAccess.Allowed
    }
    LaunchedEffect(dmUserId, state is AuthState.SignedOut) {
        if (dmUserId != null) push.onSignedIn() else if (state is AuthState.SignedOut) push.onSignedOut()
    }
    // Signed out, or not allowed to talk anymore.
    LaunchedEffect(dmAllowed, viewerKnown) { if (viewerKnown && !dmAllowed && voiceChat.session != null) voiceChat.leave() }
    // Failed likes and reposts are undone in place; say why in a toast.
    var actionError by remember { mutableStateOf<ApiError?>(null) }
    DisposableEffect(interactions) {
        interactions.onError = { actionError = it }
        onDispose { interactions.onError = {} }
    }
    actionError?.let { error ->
        val message = interactionErrorMessage(error)
        LaunchedEffect(error) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            actionError = null
        }
    }
    // Open post and profile views, newest on top; back closes the top one. "r:" marks a post opened
    // to reply, "u:" a profile by handle, "t:" a topic.
    val postStack = rememberSaveable(saver = listSaver(save = { it.toList() }, restore = { it.toMutableStateList() })) {
        mutableStateListOf<String>()
    }
    val openPost: (String) -> Unit = { id -> if (postStack.lastOrNull()?.removePrefix("r:") != id) postStack.add(id) }
    val openProfile: (String) -> Unit = { handle ->
        if (!postStack.lastOrNull().equals("u:$handle", ignoreCase = true)) postStack.add("u:$handle")
    }
    val openTopic: (String) -> Unit = { topic -> if (postStack.lastOrNull() != "t:$topic") postStack.add("t:$topic") }
    // Outside a post view, the reply button opens the post's view ready to reply.
    val replyTo: (Post) -> Unit = { post ->
        if (!interactions.canReply) interactions.promptForAccess() else postStack.add("r:" + post.id)
    }
    // The plus button's composer. What's in it outlives closing it, until it's posted or discarded.
    var newPostOpen by rememberSaveable { mutableStateOf(false) }
    val composerViewer = if (active != null) active.user.id else null
    LaunchedEffect(composerViewer, viewerKnown) {
        if (viewerKnown) {
            composers.viewerChanged(composerViewer)
            postMenu.viewerChanged(composerViewer)
            relations.viewerChanged(composerViewer)
        }
    }
    // The repost menu's "Quote" opens a composer for a quote of that post.
    val quotePost: (Post) -> Unit = { post ->
        if (!interactions.canReply) interactions.promptForAccess() else composers.startQuote(post)
    }
    // The share sheet of a post or profile, while it's open.
    var sharing by remember { mutableStateOf<ShareTarget?>(null) }
    val share: (ShareTarget) -> Unit = { sharing = it }
    // The post being made into an image to share.
    var sharingImage by remember { mutableStateOf<Post?>(null) }
    // The full changelog, from the profile's megaphone button.
    var changelogOpen by rememberSaveable { mutableStateOf(false) }
    // Saved posts, from the profile's bookmark button.
    var savedOpen by rememberSaveable { mutableStateOf(false) }
    // Search, from the home header.
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    // Editing the own profile, from the profile and the settings.
    var editProfileOpen by rememberSaveable { mutableStateOf(false) }
    var blockedOpen by rememberSaveable { mutableStateOf(false) }
    var moderationOpen by rememberSaveable { mutableStateOf(false) }
    var navigationOpen by rememberSaveable { mutableStateOf(false) }
    // The viewer's own choice of tabs, as far as they can use them.
    val allowedTabs = remember(dmAllowed) { BottomNavTab.entries.filter { dmAllowed || !it.needsApproval } }
    val chosenTabs = active?.user?.navigation
    val tabs = remember(chosenTabs, allowedTabs) { BottomNavTab.of(chosenTabs).filter { it in allowedTabs } }
    // Told by the moderators since the viewer last looked. The session is read again with every decision.
    var newNotices by remember(active?.user?.id) { mutableIntStateOf(0) }
    LifecycleResumeEffect(active?.user?.id, session.reloads) {
        val check = if (active == null) null else lifecycleScope.launch {
            try {
                newNotices = accountApis.moderation.notices().unseen
            } catch (_: ApiError) {
            }
        }
        onPauseOrDispose { check?.cancel() }
    }
    var profileEdits by remember { mutableIntStateOf(0) }
    val profileChanged: () -> Unit = {
        profileEdits++
        session.reloadQuietly()
        homeFeeds.mergeHead()
    }
    // An open chat needs no notification anymore.
    val openChat = dm.openConversationId
    LaunchedEffect(openChat) { if (openChat != null) PushNotification.clear(context, openChat) }
    // Which tab the main screen should go to: Home after posting, where the post appears.
    var showTab by remember { mutableStateOf<ShowTab?>(null) }
    // An invite link that was opened, until it's used or put aside.
    var invite by rememberSaveable { mutableStateOf<String?>(null) }
    var enteringInvite by rememberSaveable { mutableStateOf(false) }
    var banOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(active?.user?.id, active?.ban != null) { banOpen = active?.ban != null }
    // From a tapped notification or a link. Conversations open once this phone's keys are read.
    val dmIsReady = dm.ready != null
    LaunchedEffect(opening, active != null, viewerKnown, dmIsReady, dm.conversationsLoaded) {
        when {
            opening == null || !viewerKnown -> return@LaunchedEffect
            opening is OpenTarget.Post -> openPost(opening.id)
            opening is OpenTarget.Profile -> openProfile(opening.handle)
            opening is OpenTarget.Invite -> invite = opening.code
            // Messages say themselves what's missing.
            opening is OpenTarget.Messages && !dmAllowed -> showTab = ShowTab(BottomNavTab.Messages)
            opening is OpenTarget.Messages -> {
                // Joining a call also says whose it is.
                if (!dmIsReady || opening.answer && !dm.conversationsLoaded) return@LaunchedEffect
                // Nothing over the chat.
                postStack.clear()
                searchOpen = false
                savedOpen = false
                if (opening.conversationId == null) showTab = ShowTab(BottomNavTab.Messages)
                opening.conversationId?.let { id ->
                    dm.open(id)
                    if (opening.answer) {
                        calls.quiet(id)
                        voiceChat.request(VoiceChatTarget.call(id, dm.conversations.find { it.id == id }?.title(context, active?.user?.id.orEmpty()).orEmpty(), start = false))
                    }
                }
            }
        }
        onOpened()
    }
    val showHome: () -> Unit = { showTab = ShowTab(BottomNavTab.Home) }
    var statusOpen by rememberSaveable { mutableStateOf(false) }
    // Straight into the chat with someone, from their profile. Without this phone set up, Messages says what's missing.
    val messagePerson: (String) -> Unit = { handle ->
        val toChats = {
            postStack.clear()
            searchOpen = false
            savedOpen = false
            blockedOpen = false
            showTab = ShowTab(BottomNavTab.Messages)
        }
        if (dm.ready == null) {
            toChats()
            Toast.makeText(context, R.string.messages_not_ready, Toast.LENGTH_LONG).show()
        } else {
            dm.startConversation(handle, onFailed = { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }, onDone = toChats)
        }
    }
    // "What's new" waits until nothing else asks for the screen: not while signing in, onboarding
    // or accepting new terms. Checked again on every return to the app, e.g. if it was offline.
    val readyForWhatsNew = state is AuthState.SignedOut || (state is AuthState.Active && state.session.termsCurrent != false)
    LifecycleResumeEffect(readyForWhatsNew) {
        if (readyForWhatsNew) changelog.check()
        onPauseOrDispose {}
    }
    // Nothing over the tabs: what's under it isn't being read.
    val tabsVisible = postStack.isEmpty() && dm.openConversationId == null && !dm.settingsOpen && !savedOpen && !searchOpen &&
        !editProfileOpen && !blockedOpen && !changelogOpen && !newPostOpen && composers.quote == null
    val browser = LocalUriHandler.current
    CompositionLocalProvider(
        LocalUriHandler provides remember(browser) { SiteLinks(browser, onOpenLink) },
        LocalNamePaintsDisabled provides (active?.user?.namePaintsDisabled == true),
        LocalPresence provides presence,
        LocalOwnPicture provides active?.user?.let { OwnPicture(it.id, MediaUrl.resolve(BuildConfig.API_URL, it.avatarUrl)) },
        LocalCalls provides calls,
        LocalVoiceChat provides voiceChat,
        LocalNamePaintsStill provides (active?.user?.namePaintAnimationsDisabled == true),
    ) {
    IncomingCall(calls, voiceChat, dm, quiet = presence.doNotDisturb)
    VoiceChatHost(voiceChat, viewerId = active?.user?.id, onOpenProfile = openProfile) {
    Box(modifier = Modifier.fillMaxSize()) {
        CompositionLocalProvider(
            LocalPostInteractions provides interactions,
            LocalOpenPost provides openPost,
            LocalOpenProfile provides openProfile,
            LocalOpenTopic provides openTopic,
            LocalReplyHandler provides replyTo,
            LocalQuoteHandler provides quotePost,
            LocalShare provides share,
            LocalPostMenu provides postMenu,
            LocalRelations provides relations,
            LocalPostTranslations provides translations,
            LocalFeedTracker provides feedTracker,
        ) {
            MainScreen(
                appearance = appearance,
                account = account,
                banners = buildList {
                    val ban = active?.ban
                    if (ban != null) {
                        add(
                            TopBanner(
                                icon = LucideR.drawable.lucide_ic_shield_alert,
                                title = stringResource(R.string.ban_banner),
                                action = stringResource(R.string.ban_details),
                                serious = true,
                                onAction = { banOpen = true },
                            ),
                        )
                    } else if (active?.pendingApproval == true) {
                        add(
                            TopBanner(
                                icon = LucideR.drawable.lucide_ic_clock,
                                title = stringResource(R.string.awaiting_approval),
                                body = stringResource(R.string.awaiting_approval_banner),
                                action = stringResource(R.string.invite_enter),
                                onAction = { enteringInvite = true },
                            ),
                        )
                    }
                    if (newNotices > 0) {
                        add(
                            TopBanner(
                                icon = LucideR.drawable.lucide_ic_shield_alert,
                                title = if (newNotices == 1) stringResource(R.string.moderation_banner_one) else stringResource(R.string.moderation_banner_many, newNotices),
                                action = stringResource(R.string.moderation_view),
                                onAction = { moderationOpen = true },
                            ),
                        )
                    }
                },
                onNewPostClick = { if (interactions.canReply) newPostOpen = true else interactions.promptForAccess() },
                showTab = showTab,
                tabs = tabs,
                hiddenTabs = allowedTabs - tabs.toSet(),
                showHidden = appearance.showHiddenTabs,
                followingContent = { onTab -> FollowingScreen(homeFeeds, onTab && tabsVisible, interactions.outgoingPosts) },
                searchContent = {
                    CompositionLocalProvider(LocalFeedPlace provides FeedPlace(FeedSurface.Search, active = tabsVisible)) {
                        SearchScreen(api = search, recent = recentSearches, onBack = null)
                    }
                },
                savedContent = { onTab ->
                    CompositionLocalProvider(LocalFeedPlace provides FeedPlace(FeedSurface.Saved, active = onTab && tabsVisible)) {
                        SavedPostsScreen(api = posts, onBack = null)
                    }
                },
                onProfileTabHold = { if (dmAllowed) statusOpen = true },
                onMenuItem = { item ->
                    val url = item.url(BuildConfig.API_URL)
                    when {
                        url != null -> openInBrowser(context, url)
                        item == HomeMenuItem.Advent -> advent.openCalendar()
                        else -> changelogOpen = true
                    }
                },
                homeContent = { compact, onTab, onMenuClick ->
                    HomeFeedScreen(
                        feeds = homeFeeds,
                        trending = trending,
                        compact = compact,
                        active = onTab && tabsVisible,
                        following = dmAllowed && BottomNavTab.Following !in tabs,
                        outgoing = interactions.outgoingPosts,
                        onMenuClick = onMenuClick,
                        onSearchClick = { searchOpen = true },
                    )
                },
                messagesContent = {
                    MessagesScreen(controller = dm, access = messagesAccess, onSignIn = { session.signIn(context) })
                },
                activityContent = { onTab ->
                    ActivityScreen(
                        controller = notifications,
                        signedIn = notificationsUserId != null,
                        active = onTab && tabsVisible,
                        canMarkRead = dmAllowed,
                        onSignIn = { session.signIn(context) },
                    )
                },
                onActivityLeft = notifications::onTabLeft,
                unreadMessages = dm.unreadCount,
                unreadActivity = notifications.unreadCount,
                onSignOut = if (active != null) session::signOut else null,
                settingsContent = { section ->
                    AccountSection(
                        section = section,
                        session = session,
                        account = account,
                        approved = dmAllowed,
                        apis = accountApis,
                        cached = account?.let { profileCache[it.handle]?.profile },
                        edits = profileEdits,
                        dm = dm,
                        push = push,
                        onSignIn = { session.signIn(context) },
                        onEditProfile = { editProfileOpen = true },
                        onProfileChanged = profileChanged,
                        onBlockedAccounts = { blockedOpen = true },
                        onModeration = { moderationOpen = true },
                        onNavigation = { navigationOpen = true },
                        onDeleted = {
                            recentSearches.clear()
                            session.signOut()
                        },
                    )
                },
                profileContent = { openSettings ->
                    if (account != null) {
                        AccountProfileScreen(
                            account = account,
                            api = profiles,
                            onSettingsClick = openSettings,
                            onChangelogClick = { changelogOpen = true },
                            onSavedPostsClick = { if (interactions.canReply) savedOpen = true else interactions.promptForAccess() },
                            onEditProfileClick = { editProfileOpen = true },
                            edits = profileEdits,
                            cache = profileCache,
                        )
                    } else {
                        SignedOutProfileScreen(
                            error = (state as? AuthState.SignedOut)?.error,
                            onSignIn = { session.signIn(context) },
                            onSettingsClick = openSettings,
                            onChangelogClick = { changelogOpen = true },
                        )
                    }
                },
            )
        }
        CompositionLocalProvider(
            LocalPostInteractions provides interactions,
            LocalOpenPost provides openPost,
            LocalOpenProfile provides openProfile,
            LocalOpenTopic provides openTopic,
            LocalReplyHandler provides replyTo,
            LocalQuoteHandler provides quotePost,
            LocalShare provides share,
            LocalPostMenu provides postMenu,
            LocalRelations provides relations,
            LocalPostTranslations provides translations,
            LocalFeedTracker provides feedTracker,
        ) {
            // An open chat covers the tabs; posts and profiles opened from it go on top.
            val dmSession = dm.session
            val dmDevice = dm.ready?.device
            val openChat = dm.openConversationId
            val dmReady = dm.ready
            if (dm.settingsOpen && dmReady != null) {
                DmSettingsScreen(dm = dm, ready = dmReady, onBack = dm::closeSettings)
            }
            if (openChat != null && dmSession != null && dmDevice != null) {
                ThreadScreen(
                    dm = dm,
                    session = dmSession,
                    device = dmDevice,
                    conversationId = openChat,
                    onTyping = realtime::typing,
                )
            }
            // Posts and profiles opened from the saved posts go on top of them.
            CompositionLocalProvider(LocalFeedPlace provides FeedPlace(FeedSurface.Saved, active = postStack.isEmpty())) {
                SavedPostsOverlay(visible = savedOpen && active != null, api = posts, onClose = { savedOpen = false })
            }
            BlockedAccountsOverlay(visible = blockedOpen && dmAllowed, relations = relations, onClose = { blockedOpen = false })
            if (account != null) {
                EditProfileOverlay(
                    visible = editProfileOpen,
                    apis = accountApis,
                    handle = account.handle,
                    cached = profileCache[account.handle]?.profile,
                    connections = if (dmAllowed) ({ ConnectionsSettings(accountApis, onChanged = profileChanged) }) else null,
                    onChanged = profileChanged,
                    onClose = { editProfileOpen = false },
                )
            }
            CompositionLocalProvider(LocalFeedPlace provides FeedPlace(FeedSurface.Search, active = postStack.isEmpty())) {
                SearchOverlay(visible = searchOpen, api = search, recent = recentSearches, onClose = { searchOpen = false })
            }
            // Keyed by position, so each stacked view keeps its own scroll and loaded thread.
            postStack.forEachIndexed { index, entry ->
                key(index, entry) {
                    val surface = when {
                        entry.startsWith("t:") -> FeedSurface.Topic
                        entry.startsWith("u:") -> FeedSurface.Profile
                        else -> FeedSurface.Thread
                    }
                    CompositionLocalProvider(LocalFeedPlace provides FeedPlace(surface, active = index == postStack.lastIndex)) {
                    if (entry.startsWith("t:")) {
                        // Stays under what's opened from it, so back returns to the same place in the list.
                        TopicScreen(
                            topic = entry.removePrefix("t:"),
                            feed = feed,
                            onBack = { postStack.removeAt(postStack.lastIndex) },
                        )
                    } else if (index == postStack.lastIndex && entry.startsWith("u:")) {
                        UserProfileScreen(
                            handle = entry.removePrefix("u:"),
                            api = profiles,
                            onBack = { postStack.removeAt(postStack.lastIndex) },
                            viewerHandle = account?.handle,
                            cache = profileCache,
                            onMessage = if (dmAllowed) messagePerson else null,
                        )
                    } else if (index == postStack.lastIndex) {
                        PostScreen(
                            postId = entry.removePrefix("r:"),
                            api = posts,
                            focusReply = entry.startsWith("r:"),
                            composers = composers,
                            avatarUrl = account?.avatarUrl,
                            onBack = {
                                // Its unsent replies go with it, unless the same post is still open further down.
                                val threadId = entry.removePrefix("r:")
                                postStack.removeAt(postStack.lastIndex)
                                if (postStack.none { it.removePrefix("r:") == threadId }) composers.endReplies(threadId)
                            },
                        )
                    }
                    }
                }
            }
            PostMenuHost(postMenu, avatarUrl = account?.avatarUrl)
            RelationsHost(relations)
        }
        if (statusOpen && dmAllowed) StatusSheet(presence) { statusOpen = false }
        NavigationSettingsOverlay(
            visible = navigationOpen && active != null,
            tabs = BottomNavTab.of(chosenTabs),
            custom = chosenTabs != null,
            appearance = appearance,
            onChange = { session.setNavigation(it?.map(BottomNavTab::item)) },
            onClose = { navigationOpen = false },
        )
        ModerationOverlay(
            visible = moderationOpen && active != null,
            api = accountApis.moderation,
            onSeen = { newNotices = 0 },
            onClose = { moderationOpen = false },
        )
        AdventCalendarOverlay(advent = advent, viewer = active?.user, onStarEarned = session::reloadQuietly)
        ChangelogOverlay(
            visible = changelogOpen,
            load = changelog::history,
            onClose = { changelogOpen = false },
        )
        sharing?.let { target ->
            ShareSheet(
                target = target,
                dm = dm,
                suggestions = suggestions,
                onShareImage = { sharingImage = it },
                onShared = { target.post?.let { feedTracker.track(FeedEventType.Share, it.id) } },
                onDismiss = { sharing = null },
            )
        }
        sharingImage?.let { post ->
            // With the viewer's own like counted.
            CompositionLocalProvider(LocalPostInteractions provides interactions) {
                ShareImageDialog(post = post, onDismiss = { sharingImage = null })
            }
        }
        val newPost = composers.newPost
        if (newPostOpen && active != null && newPost != null) {
            PostComposerDialog(
                controller = newPost,
                avatarUrl = account?.avatarUrl,
                viewerId = composerViewer,
                postError = interactions.postError,
                onClearPostError = interactions::clearPostError,
                onDismiss = {
                    newPostOpen = false
                    interactions.clearPostError()
                },
                onPublish = { outgoing ->
                    // Shown at the top of Home at once; the composer closes without waiting.
                    interactions.sendPost(
                        outgoing,
                        onSent = { post ->
                            homeFeeds.addOwnPost(post)
                            // The server ends a chat nobody joins.
                            post.attachments.voiceChat?.let { voiceChat.request(VoiceChatTarget(post.id, post.text, it.hostId)) }
                            outgoing.draftId?.let(newPost::draftPosted)
                        },
                        onFailed = { failed ->
                            // Back in the composer, with the error, unless a new post was started.
                            newPost.restore(failed)
                            newPostOpen = true
                        },
                    )
                    newPostOpen = false
                    showHome()
                },
            )
        }
        val quoting = composers.quote
        if (quoting != null && active != null) {
            PostComposerDialog(
                controller = quoting,
                avatarUrl = account?.avatarUrl,
                postError = null,
                onClearPostError = {},
                onDismiss = composers::endQuote,
                onPublish = { outgoing ->
                    composers.quoteSent()
                    interactions.sendPost(
                        outgoing,
                        onSent = homeFeeds::addOwnPost,
                        onFailed = { failed ->
                            // Reopened with what was written, so it can be sent again.
                            quoting.quote?.let { original ->
                                composers.startQuote(original)
                                composers.quote?.restore(failed)
                            }
                        },
                    )
                    showHome()
                },
            )
        }
        if (interactions.approvalPrompt) {
            ApprovalPromptDialog(onDismiss = interactions::dismissApprovalPrompt)
        }
        if (interactions.signInPrompt) {
            SignInPromptDialog(
                onSignIn = {
                    interactions.dismissSignInPrompt()
                    session.signIn(context)
                },
                onDismiss = interactions::dismissSignInPrompt,
            )
        }
        when (state) {
            AuthState.Loading -> AuthLoadingScreen()
            is AuthState.Unreachable -> UnreachableScreen(
                error = state.error,
                onRetry = session::refresh,
                onSignOut = session::signOut,
            )
            is AuthState.Onboarding -> OnboardingScreen(
                suggestedHandle = state.session.suggestedHandle,
                suggestedDisplayName = state.session.suggestedDisplayName,
                busy = session.busy,
                error = session.actionError,
                account = accountApis.account,
                invitedBy = session.invitedBy,
                canNotify = push.supported,
                onSubmit = { chosen ->
                    session.onboard(chosen.handle, chosen.pronouns, chosen.displayName, chosen.personalize) {
                        if (chosen.notify) push.turnOn()
                    }
                },
                onSignOut = session::signOut,
                onDiscard = session::discardSignup,
            )
            is AuthState.Active -> if (state.session.termsCurrent == false) {
                AcceptTermsScreen(
                    busy = session.busy,
                    error = session.actionError,
                    onAccept = { session.acceptTerms(state.session.termsVersion) },
                    onSignOut = session::signOut,
                )
            } else if (session.welcome) {
                WelcomeDialog(onDismiss = session::welcomed)
            } else if (dmAllowed && state.session.feedChoiceNeeded) {
                FeedChoiceDialog(busy = session.busy, error = session.actionError, onChoose = session::chooseFeed)
            }
            is AuthState.SignedOut -> Unit
        }
        active?.ban?.let { ban ->
            if (banOpen && active.termsCurrent != false) BanDialog(ban, onOpenProfile = openProfile, onDismiss = { banOpen = false })
        }
        if (enteringInvite) {
            EnterInviteDialog(
                onCode = {
                    enteringInvite = false
                    invite = it
                },
                onDismiss = { enteringInvite = false },
            )
        }
        val inviteCode = invite
        if (inviteCode != null && viewerKnown) {
            InviteScreen(
                code = inviteCode,
                api = accountApis.invites,
                viewer = when {
                    active == null -> InviteViewer.New
                    active.pendingApproval -> InviteViewer.Waitlisted
                    else -> InviteViewer.Member
                },
                onSignIn = { inviter ->
                    invite = null
                    session.signIn(context, inviteCode, inviter)
                },
                onRedeemed = {
                    invite = null
                    session.reloadQuietly()
                },
                onClose = { invite = null },
            )
        }
        WhatsNewSheet(
            whatsNew = changelog.whatsNew?.takeIf { readyForWhatsNew },
            onConfirm = changelog::confirm,
        )
    }
    }
    }
}

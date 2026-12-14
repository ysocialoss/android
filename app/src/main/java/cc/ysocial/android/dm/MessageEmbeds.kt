package cc.ysocial.android.dm

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.post.EmbedSkeleton
import cc.ysocial.android.post.LinkedPost
import cc.ysocial.android.post.LinkedProfile
import cc.ysocial.android.post.LocalOpenProfile
import cc.ysocial.android.post.LocalPostMedia
import cc.ysocial.android.post.PostEmbedCard
import cc.ysocial.android.post.SiteIcon
import cc.ysocial.android.profile.ProfileStat
import cc.ysocial.android.ui.components.UserAvatar
import cc.ysocial.shared.text.MessageEmbed
import cc.ysocial.shared.text.MessageEmbeds
import coil3.compose.AsyncImage
import com.composables.icons.lucide.R as LucideR
import cc.ysocial.android.ui.components.PaintedName

private val CardShape = RoundedCornerShape(14.dp)
private val CardWidth = 280.dp

/** The message is only a post or profile link: its card stands in for the text. */
@Composable
fun isOnlyCard(text: String): Boolean {
    val ownHosts = LocalPostMedia.current?.ownHosts ?: return false
    return remember(text, ownHosts) { MessageEmbeds.isOnlyCard(text, ownHosts) }
}

/** Cards for a message's links, like on the web: posts, profiles, websites, YouTube videos and images. */
@Composable
fun MessageEmbedCards(text: String, thread: ThreadController) {
    val media = LocalPostMedia.current ?: return
    val embeds = remember(text, media.ownHosts) { MessageEmbeds.of(text, media.ownHosts) }
    if (embeds.isEmpty()) return
    // Each card brings its own top margin, like the post card and skeletons it shares with the feed.
    Column(Modifier.widthIn(max = CardWidth)) {
        for (embed in embeds) {
            when (embed) {
                is MessageEmbed.Post -> {
                    LaunchedEffect(embed.postId) { media.loadLinkedPost(embed.postId) }
                    when (val linked = media.linkedPost(embed.postId)) {
                        null -> EmbedSkeleton(website = false)
                        else -> PostEmbedCard(embed.href, (linked as? LinkedPost.Found)?.post)
                    }
                }
                is MessageEmbed.Profile -> {
                    LaunchedEffect(embed.handle) { media.loadLinkedProfile(embed.handle) }
                    ProfileEmbedCard(embed, media.linkedProfile(embed.handle))
                }
                is MessageEmbed.Website -> WebsiteEmbedCard(embed.href, thread)
                is MessageEmbed.YouTube, is MessageEmbed.Image -> MediaEmbedCard(embed)
            }
        }
    }
}

@Composable
private fun Card(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f))
            .clickable(onClick = onClick),
    ) { content() }
}

@Composable
private fun ProfileEmbedCard(embed: MessageEmbed.Profile, linked: LinkedProfile?) {
    val openProfile = LocalOpenProfile.current
    val uriHandler = LocalUriHandler.current
    val profile = (linked as? LinkedProfile.Found)?.card?.profile
    // While loading, placeholders take the loaded name and stats rows' exact height.
    val loading = linked == null
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(onClick = { if (openProfile != null) openProfile(embed.handle) else runCatching { uriHandler.openUri(embed.href) } }) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (profile != null) {
                    UserAvatar(profile.avatarUrl, Modifier.size(40.dp), CircleShape)
                } else {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    val name = profile?.displayName?.trim().orEmpty()
                    if (loading) {
                        TextPlaceholder("Display name", MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold))
                    } else if (name.isNotEmpty()) {
                        PaintedName(name, profile?.paint?.definition, star = profile?.eveStar, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                    val small = loading || name.isNotEmpty()
                    Text(
                        "@${embed.handle}",
                        style = if (small) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                        fontWeight = if (small) null else FontWeight.SemiBold,
                        color = if (small) muted else Color.Unspecified,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (linked == LinkedProfile.Missing) {
                        Text(stringResource(R.string.post_embed_unavailable), style = MaterialTheme.typography.bodySmall, color = muted)
                    }
                }
                Icon(painterResource(LucideR.drawable.lucide_ic_arrow_up_right), null, Modifier.size(16.dp), tint = muted)
            }
            // The bio always takes two lines, so the card is as tall as its skeleton.
            if (profile != null) {
                Text(profile.bio.trim(), style = MaterialTheme.typography.bodyMedium, minLines = 2, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (loading) {
                Column {
                    TextPlaceholder("A short bio that fills a whole line", MaterialTheme.typography.bodyMedium)
                    TextPlaceholder("and a bit more", MaterialTheme.typography.bodyMedium)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextPlaceholder("00 followers", MaterialTheme.typography.bodyMedium)
                    TextPlaceholder("00 following", MaterialTheme.typography.bodyMedium)
                    TextPlaceholder("000 posts", MaterialTheme.typography.bodyMedium)
                }
            } else if (profile != null) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ProfileStat(profile.followerCount, stringResource(R.string.followers))
                    ProfileStat(profile.followingCount, stringResource(R.string.following))
                    ProfileStat(profile.postCount, pluralStringResource(R.plurals.posts, profile.postCount))
                }
            }
        }
    }
}

/** A grey bar exactly as tall (and about as wide) as [sample] in [style]. */
@Composable
private fun TextPlaceholder(sample: String, style: TextStyle) {
    Text(
        sample,
        style = style,
        color = Color.Transparent,
        maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(4.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

/** The API's preview of another website; nothing when it has none. */
@Composable
private fun WebsiteEmbedCard(url: String, thread: ThreadController) {
    LaunchedEffect(url) { thread.preview(url) }
    if (url !in thread.previews) {
        EmbedSkeleton(website = true)
        return
    }
    val preview = thread.previews[url] ?: return
    val uriHandler = LocalUriHandler.current
    val open = { runCatching { uriHandler.openUri(preview.href) }; Unit }
    var imageFailed by remember(url) { mutableStateOf(false) }
    var iconFailed by remember(url) { mutableStateOf(false) }
    val image by produceState<ByteArray?>(null, preview.imageKey) {
        value = preview.imageKey?.let { thread.previewAsset("image", url, it) }
    }
    val icon by produceState<ByteArray?>(null, preview.iconKey) {
        value = preview.iconKey?.let { thread.previewAsset("icon", url, it) }
    }
    // An image link: just the image.
    if (preview.kind == "image") {
        image?.takeIf { !imageFailed }?.let {
            AsyncImage(
                model = it,
                contentDescription = preview.title,
                onError = { imageFailed = true },
                modifier = Modifier.padding(top = 8.dp).heightIn(max = 320.dp).clip(CardShape).clickable(onClick = open),
            )
        }
        return
    }
    Card(onClick = open) {
        Column {
            image?.takeIf { !imageFailed }?.let {
                AsyncImage(
                    model = it,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onError = { imageFailed = true },
                    modifier = Modifier.fillMaxWidth().aspectRatio(1200f / 630f).background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (icon != null && !iconFailed) {
                        // Falls back to the globe for icons that can't be decoded, e.g. SVG.
                        AsyncImage(
                            model = icon,
                            contentDescription = null,
                            onError = { iconFailed = true },
                            modifier = Modifier.size(14.dp).clip(RoundedCornerShape(2.dp)),
                        )
                    } else {
                        SiteIcon(null)
                    }
                    Text(
                        preview.siteName ?: runCatching { java.net.URI(url).host }.getOrNull().orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(preview.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                preview.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/**
 * A YouTube video or an image on another site. Nothing loads from that site until the user taps
 * "Load video" or "Show image", like on the web. The video then shows its thumbnail and opens in
 * YouTube when tapped.
 */
@Composable
private fun MediaEmbedCard(embed: MessageEmbed) {
    val uriHandler = LocalUriHandler.current
    val open = { runCatching { uriHandler.openUri(embed.href) }; Unit }
    var shown by rememberSaveable(embed.href) { mutableStateOf(false) }
    var failed by remember(embed.href) { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        Modifier
            .padding(top = 8.dp)
            .fillMaxWidth()
            .clip(CardShape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CardShape)
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)),
    ) {
        Row(Modifier.padding(start = 12.dp, end = 4.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(painterResource(LucideR.drawable.lucide_ic_globe), null, Modifier.size(16.dp), tint = muted)
            Spacer(Modifier.width(8.dp))
            Text(
                embed.host,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).clickable(onClick = open),
            )
            if (!shown) {
                TextButton(onClick = { shown = true }) {
                    Text(stringResource(if (embed is MessageEmbed.YouTube) R.string.dm_embed_load_video else R.string.dm_embed_show_image))
                }
            }
        }
        if (shown && failed) {
            Text(
                stringResource(R.string.post_embed_unavailable),
                style = MaterialTheme.typography.bodySmall,
                color = muted,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 8.dp),
            )
        }
        if (shown && !failed) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            when (embed) {
                is MessageEmbed.YouTube -> Box(Modifier.clickable(onClick = open), contentAlignment = Alignment.Center) {
                    AsyncImage(
                        model = "https://i.ytimg.com/vi/${embed.videoId}/hqdefault.jpg",
                        contentDescription = stringResource(R.string.dm_embed_video),
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                        modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
                    )
                    Box(Modifier.size(52.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                        Icon(painterResource(LucideR.drawable.lucide_ic_play), null, tint = Color.White)
                    }
                }
                else -> AsyncImage(
                    model = embed.href,
                    contentDescription = stringResource(R.string.dm_embed_image),
                    onError = { failed = true },
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp).clickable(onClick = open),
                )
            }
        }
    }
}

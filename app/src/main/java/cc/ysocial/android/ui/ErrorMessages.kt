package cc.ysocial.android.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import cc.ysocial.android.post.composer.composerMessage
import cc.ysocial.android.R
import cc.ysocial.shared.network.ApiError

/**
 * Why a request failed, in the words the web client uses, for screens about the account: search,
 * profile editing, settings and voice chats. Ends in the trace code people can report.
 */
@Composable
fun errorMessage(failure: Throwable): String = errorMessage(LocalContext.current, failure)

fun errorMessage(context: Context, failure: Throwable): String {
    val error = failure as? ApiError ?: return context.getString(R.string.error_generic)
    return "${context.getString(errorText(error))} (${error.traceCode})"
}

@StringRes
private fun errorText(error: ApiError): Int = when (error.code) {
    "invalid_search" -> R.string.error_invalid_search
    "handle_taken" -> R.string.error_handle_taken
    "invalid_profile" -> R.string.error_check_profile
    "paint_not_owned" -> R.string.error_paint_not_owned
    "paint_not_found", "invalid_paint" -> R.string.error_paint_gone
    "invalid_banner" -> R.string.error_invalid_banner
    "avatar_storage_not_configured" -> R.string.error_pictures_off
    "avatar_not_found" -> R.string.error_avatar_gone
    "avatar_storage_unavailable" -> R.string.error_pictures_unavailable
    "invalid_avatar", "avatar_png_required" -> R.string.error_invalid_avatar
    "safety_check_unavailable" -> R.string.error_uploads_paused
    "gif_search_unavailable" -> R.string.error_gif_unavailable
    "invalid_profile_link" -> R.string.error_invalid_profile_link
    "connection_already_connected" -> R.string.error_already_connected
    "invalid_domain" -> R.string.error_invalid_domain
    "domain_taken" -> R.string.error_domain_taken
    "domain_exists" -> R.string.error_domain_exists
    "domain_limit" -> R.string.error_domain_limit
    "domain_not_found" -> R.string.error_domain_gone
    "domain_record_missing" -> R.string.error_domain_record_missing
    "domain_connect_unsupported" -> R.string.error_domain_connect_unsupported
    "domain_connect_unavailable" -> R.string.error_domain_connect_unavailable
    "invite_limit_reached" -> R.string.error_invites_used_up
    "invite_not_found" -> R.string.error_invite_gone
    "invite_invalid" -> R.string.invite_gone_title
    "already_approved" -> R.string.invite_member_body
    "already_appealed" -> R.string.error_already_appealed
    "decision_reversed", "appeal_window_closed" -> R.string.error_appeal_closed
    "invalid_confirmation" -> R.string.error_invalid_confirmation
    "protected_account" -> R.string.error_protected_account
    "export_rate_limited" -> R.string.error_export_rate_limited
    "voice_chat_ended" -> R.string.error_voice_chat_ended
    "voice_chat_full" -> R.string.error_voice_chat_full
    "voice_chat_removed" -> R.string.error_voice_chat_removed
    "voice_chat_not_found" -> R.string.error_voice_chat_gone
    "vote_kick_unavailable" -> R.string.error_vote_kick_unavailable
    "not_in_voice_chat" -> R.string.error_not_in_voice_chat
    "not_voice_chat_host" -> R.string.error_not_voice_chat_host
    else -> when {
        error.status == 413 -> R.string.error_picture_too_large
        error.status == 408 -> R.string.error_timeout
        error.status == 409 && error.endpoint.orEmpty().endsWith("/profiles/me") -> R.string.error_handle_taken
        error.status >= 500 && error.code == "unexpected_response" -> R.string.error_server
        else -> composerMessage(error).text
    }
}

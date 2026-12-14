package cc.ysocial.android.dm

import android.content.Context
import cc.ysocial.android.R
import cc.ysocial.shared.dm.DmPayload

/** A message in one line: its text, or what it is when it has none. */
fun DmPayload.label(context: Context): String = when {
    text.isNotBlank() -> text
    file != null -> if (file!!.isImage) context.getString(R.string.dm_photo) else file!!.name
    voice != null -> context.getString(R.string.dm_voice_message)
    poll != null -> context.getString(R.string.dm_poll_label, poll!!.title)
    gif != null -> context.getString(R.string.dm_label_gif)
    else -> ""
}

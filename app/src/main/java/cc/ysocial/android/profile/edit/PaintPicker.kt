package cc.ysocial.android.profile.edit

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.ysocial.android.R
import cc.ysocial.android.ui.components.PaintedName
import cc.ysocial.android.ui.errorMessage
import cc.ysocial.shared.api.PaintsApi
import cc.ysocial.shared.contract.CatalogPaint
import cc.ysocial.shared.contract.Paint
import cc.ysocial.shared.network.ApiError
import com.composables.icons.lucide.R as LucideR
import kotlinx.coroutines.launch

/** The web's "Name paint" picker: the viewer's name in every paint. A tap saves at once. */
@Composable
internal fun PaintPicker(api: PaintsApi, name: String, selected: Paint?, onSaved: (Paint?) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var paints by remember { mutableStateOf<List<CatalogPaint>?>(null) }
    var loadError by remember { mutableStateOf<ApiError?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    // The paint being saved, with "" for none.
    var saving by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(attempt) {
        loadError = null
        try {
            paints = api.paints()
        } catch (failure: ApiError) {
            loadError = failure
        }
    }

    fun choose(paint: CatalogPaint?) {
        if (saving != null || paint?.id == selected?.id) return
        saving = paint?.id.orEmpty()
        error = null
        scope.launch {
            try {
                api.setPaint(paint?.id)
                onSaved(paint?.let { Paint(it.id, it.name, it.definition) })
            } catch (failure: ApiError) {
                error = errorMessage(context, failure)
                // Which paints are owned may have changed.
                if (failure.status == 403) attempt++
            } finally {
                saving = null
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.paint_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { ErrorText(it) }
        val catalog = paints
        val failure = loadError
        when {
            catalog != null -> (listOf<CatalogPaint?>(null) + catalog).chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { paint ->
                        PaintOption(
                            name = name,
                            paint = paint,
                            selected = paint?.id == selected?.id,
                            saving = saving != null && saving == paint?.id.orEmpty(),
                            onClick = { choose(paint) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            failure != null -> {
                ErrorText(errorMessage(failure))
                OutlinedButton(onClick = { attempt++ }) { Text(stringResource(R.string.try_again)) }
            }
            else -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}

@Composable
private fun PaintOption(name: String, paint: CatalogPaint?, selected: Boolean, saving: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val locked = paint != null && !paint.owned
    Column(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) colors.surfaceVariant else Color.Transparent)
            .border(1.dp, if (selected) colors.onSurface else colors.outlineVariant, RoundedCornerShape(12.dp))
            .selectable(selected = selected, enabled = !locked, role = Role.RadioButton, onClick = onClick)
            .alpha(if (locked || saving) 0.5f else 1f)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PaintedName(name, paint?.definition, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (locked) Icon(painterResource(LucideR.drawable.lucide_ic_lock), stringResource(R.string.paint_locked), Modifier.size(12.dp), tint = colors.onSurfaceVariant)
            if (selected) Icon(painterResource(LucideR.drawable.lucide_ic_check), null, Modifier.size(12.dp), tint = colors.onSurfaceVariant)
            Text(
                paint?.name ?: stringResource(R.string.paint_none),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

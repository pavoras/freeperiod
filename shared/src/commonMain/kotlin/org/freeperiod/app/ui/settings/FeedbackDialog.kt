package org.freeperiod.app.ui.settings

import org.freeperiod.shared.resources.*
import org.freeperiod.shared.onIos
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.freeperiod.shared.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import org.freeperiod.app.ui.theme.LocalDaylight

const val SUPPORT_EMAIL = "support@jaysay.it"

/** Opens the user's mail app with a prepared message to [SUPPORT_EMAIL]; false when there is no mail app. */
fun interface FeedbackMail {
    fun open(subject: String, includeInfo: Boolean): Boolean
}

/** The platform's mail hand-off; the app provides it at its root. */
val LocalFeedbackMail = staticCompositionLocalOf { FeedbackMail { _, _ -> false } }

/** Hands a prepared email to the user's mail app; FreePeriod itself sends nothing and needs no internet. */
@Composable
fun FeedbackDialog(onDismiss: () -> Unit) {
    val mail = LocalFeedbackMail.current
    val t = LocalDaylight.current
    var includeInfo by rememberSaveable { mutableStateOf(false) }
    var noMailApp by rememberSaveable { mutableStateOf(false) }
    val subject = stringResource(Res.string.feedback_subject)
    AlertDialog(onDismissRequest = onDismiss, containerColor = t.surface, textContentColor = t.ink,
        title = { Text(stringResource(Res.string.feedback)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(Res.string.feedback_text), style = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().toggleable(includeInfo, role = Role.Checkbox) { includeInfo = it },
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Checkbox(includeInfo, onCheckedChange = null)
                    Text(stringResource(if (onIos) Res.string.feedback_include_info_ios else Res.string.feedback_include_info), style = MaterialTheme.typography.bodyMedium)
                }
                if (noMailApp) Text(stringResource(Res.string.feedback_no_app, SUPPORT_EMAIL), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
        confirmButton = {
            TextButton(onClick = {
                if (mail.open(subject, includeInfo)) onDismiss() else noMailApp = true
            }) { Text(stringResource(Res.string.feedback_open)) }
        })
}

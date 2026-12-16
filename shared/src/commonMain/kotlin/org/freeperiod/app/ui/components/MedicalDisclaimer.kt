package org.freeperiod.app.ui.components

import org.freeperiod.shared.resources.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Shared disclaimer; onboarding keeps the essential note visible in the welcome step. */
@Composable
fun MedicalDisclaimer(modifier: Modifier = Modifier, compact: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(Res.string.medical_disclaimer_title), Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleMedium)
        Text(stringResource(if (compact) Res.string.medical_disclaimer_note else Res.string.app_estimates),
            style = MaterialTheme.typography.bodyMedium)
    }
}

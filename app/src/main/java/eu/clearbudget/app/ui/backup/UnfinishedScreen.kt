package eu.clearbudget.app.ui.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.clearbudget.app.R
import eu.clearbudget.app.ui.theme.clearColors

/** All there is while a restore is half done. */
@Composable
fun UnfinishedScreen(onContinue: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = clearColors.page) {
        Column(
            Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(R.string.restore_unfinished), style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
            Button(onClick = onContinue) { Text(stringResource(R.string.continue_action)) }
        }
    }
}

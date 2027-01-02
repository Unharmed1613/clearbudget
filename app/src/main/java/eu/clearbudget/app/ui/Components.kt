package eu.clearbudget.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.ui.theme.clearColors
import eu.clearbudget.app.ui.theme.tabular

/** Name and amount at both ends of a line; with a large system font the amount moves below the name instead of breaking it. */
@Composable
fun NameAndAmount(name: String, amount: String, modifier: Modifier = Modifier, amountColor: Color = clearColors.heading) {
    FlowRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            name, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 12.dp),
        )
        Text(amount, style = MaterialTheme.typography.bodyLarge.tabular(), color = amountColor, maxLines = 1)
    }
}

/** Back arrow for top bars; mirrors itself in right-to-left languages. */
@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) {
        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
    }
}

/** Top bar in the app's colours. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ClearTopBar(
    title: String,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
    val c = clearColors
    TopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }) },
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = c.page,
            scrolledContainerColor = c.page,
            titleContentColor = c.heading,
            navigationIconContentColor = c.heading,
            actionIconContentColor = c.heading,
        ),
    )
}

/** Switches between Expenses and Income. */
@Composable
fun KindSwitch(kind: Kind, onKind: (Kind) -> Unit, modifier: Modifier = Modifier) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        Kind.entries.forEachIndexed { index, option ->
            SegmentedButton(
                selected = option == kind,
                onClick = { onKind(option) },
                shape = SegmentedButtonDefaults.itemShape(index, Kind.entries.size),
                modifier = Modifier.heightIn(min = 48.dp),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                ),
            ) { Text(stringResource(if (option == Kind.EXPENSE) R.string.expenses else R.string.incomes)) }
        }
    }
}

/** Rounded top on the first and bottom on the last row of a group, so the rows read as one card. */
fun groupShape(index: Int, size: Int): Shape {
    val r = 16.dp
    return RoundedCornerShape(
        topStart = if (index == 0) r else 0.dp,
        topEnd = if (index == 0) r else 0.dp,
        bottomStart = if (index == size - 1) r else 0.dp,
        bottomEnd = if (index == size - 1) r else 0.dp,
    )
}

/** For names and notes: sentences start with a capital, the action key finishes. */
val sentenceKeyboard = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done)

/** The menu (three dots) of the main screens. */
@Composable
fun MainMenu(items: List<Pair<Int, () -> Unit>>) {
    if (items.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.MoreVert, contentDescription = stringResource(R.string.menu_more), tint = clearColors.heading)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            for ((label, onClick) in items) {
                DropdownMenuItem(text = { Text(stringResource(label)) }, onClick = { open = false; onClick() })
            }
        }
    }
}

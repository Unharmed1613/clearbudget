package eu.clearbudget.app.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.categoryColor
import eu.clearbudget.app.ui.categoryColors
import eu.clearbudget.app.ui.categoryIcon
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.categorySymbols
import eu.clearbudget.app.ui.colorName
import eu.clearbudget.app.ui.sentenceKeyboard
import eu.clearbudget.app.ui.symbolName
import eu.clearbudget.app.ui.theme.clearColors

/** Name, colour and symbol of one category; [id] 0 adds a new one of [kind]. */
@Composable
fun EditCategoryScreen(id: Long, kind: Kind, onBack: () -> Unit, viewModel: CategoriesViewModel = viewModel()) {
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    val question by viewModel.question.collectAsStateWithLifecycle()
    val done by viewModel.done.collectAsStateWithLifecycle()
    LaunchedEffect(done) { if (done) onBack() }
    val all = categories
    val isNew = id == 0L
    // Null while the screen fades out after deleting, when the list no longer has it.
    val category = if (isNew) Category(0, kind, null, null, categoryColors.first(), "dots", 0) else all?.firstOrNull { it.id == id }
    Scaffold(
        containerColor = clearColors.page,
        topBar = {
            ClearTopBar(
                stringResource(if (isNew) R.string.new_category else R.string.edit_category),
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (!isNew && category != null) {
                        IconButton(onClick = { viewModel.delete(category) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.delete))
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (category != null) CategoryForm(category, viewModel::save, Modifier.padding(padding))
    }
    if (category == null) return
    when (val asked = question) {
        null -> Unit
        DeleteQuestion.LastCategory -> AlertDialog(
            onDismissRequest = viewModel::dismissQuestion,
            text = { Text(stringResource(R.string.last_category)) },
            confirmButton = { TextButton(onClick = viewModel::dismissQuestion) { Text(stringResource(R.string.ok)) } },
        )
        is DeleteQuestion.MoveEntries -> MoveDialog(
            targets = asked.targets,
            onDelete = { viewModel.deleteNow(category, it) },
            onDismiss = viewModel::dismissQuestion,
        )
    }
}

@Composable
private fun CategoryForm(category: Category, onSave: (Category) -> Unit, modifier: Modifier) {
    val c = clearColors
    val shownName = if (category.id == 0L) "" else categoryName(category)
    var name by rememberSaveable { mutableStateOf(shownName) }
    var color by rememberSaveable { mutableStateOf(category.color) }
    var symbol by rememberSaveable { mutableStateOf(category.symbol) }
    var nameMissing by rememberSaveable { mutableStateOf(false) }
    val enterName = stringResource(R.string.enter_name)
    Column(modifier.fillMaxSize().imePadding()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryBadge(color, symbol, 48.dp)
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.replace('\n', ' ').take(MAX_CATEGORY_NAME_LENGTH)
                        nameMissing = false
                    },
                    label = { Text(stringResource(R.string.category_name)) },
                    singleLine = true,
                    isError = nameMissing,
                    supportingText = if (nameMissing) ({ Text(enterName) }) else null,
                    keyboardOptions = sentenceKeyboard,
                    // Without the text TalkBack only says that the input is invalid.
                    modifier = Modifier.weight(1f).semantics { if (nameMissing) error(enterName) },
                )
            }
            Heading(stringResource(R.string.color))
            FlowRow(Modifier.selectableGroup()) {
                for (option in categoryColors) {
                    Choice(selected = option == color, label = colorName(option), onClick = { color = option }) {
                        Box(Modifier.size(36.dp).background(categoryColor(option), CircleShape), contentAlignment = Alignment.Center) {
                            if (option == color) Icon(Icons.Outlined.Check, contentDescription = null, tint = Color.White)
                        }
                    }
                }
            }
            Heading(stringResource(R.string.symbol))
            FlowRow(Modifier.selectableGroup()) {
                for (option in categorySymbols) {
                    val selected = option == symbol
                    Choice(selected = selected, label = symbolName(option), onClick = { symbol = option }) {
                        Box(
                            Modifier.size(36.dp).background(if (selected) categoryColor(color) else c.raised, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(categoryIcon(option), contentDescription = null, tint = if (selected) Color.White else c.heading, modifier = Modifier.size(22.dp))
                        }
                    }
                }
            }
        }
        Button(
            onClick = {
                // A starter category keeps its translated name when the field is left empty; a new one has none.
                if (category.id == 0L && name.isBlank()) nameMissing = true
                else onSave(renamed(category, shownName, name).copy(color = color, symbol = symbol))
            },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 48.dp),
        ) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = clearColors.heading, modifier = Modifier.semantics { heading() })
}

/** One colour or symbol to choose, 48 dp in size; the chosen one also has a ring. */
@Composable
private fun Choice(selected: Boolean, label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(52.dp)
            .padding(2.dp)
            .clip(CircleShape)
            .then(if (selected) Modifier.border(2.dp, clearColors.heading, CircleShape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Asks where the Entries go; nothing is deleted before a target is chosen. */
@Composable
private fun MoveDialog(targets: List<Category>, onDelete: (Long) -> Unit, onDismiss: () -> Unit) {
    var target by rememberSaveable { mutableStateOf<Long?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.move_entries_to)) },
        text = {
            LazyColumn(Modifier.selectableGroup()) {
                items(targets, key = { it.id }) { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = option.id == target, role = Role.RadioButton) { target = option.id }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option.id == target, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        CategoryBadge(option.color, option.symbol, 28.dp)
                        Spacer(Modifier.width(10.dp))
                        Text(categoryName(option), style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = target != null, onClick = { target?.let(onDelete) }) { Text(stringResource(R.string.delete)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

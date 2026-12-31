package eu.clearbudget.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.clearbudget.app.R
import eu.clearbudget.app.core.AmountInput
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.PadKey
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.ui.quick.MAX_NOTE_LENGTH
import eu.clearbudget.app.ui.quick.Missing
import eu.clearbudget.app.ui.quick.NumberPad
import eu.clearbudget.app.ui.quick.noteText
import eu.clearbudget.app.ui.receipt.ReceiptButton
import eu.clearbudget.app.ui.receipt.ReceiptField
import eu.clearbudget.app.ui.receipt.receiptPicker
import eu.clearbudget.app.ui.recurring.MAX_RECURRING_NAME_LENGTH
import eu.clearbudget.app.ui.settings.ChoiceRow
import eu.clearbudget.app.ui.theme.clearColors
import eu.clearbudget.app.ui.theme.tabular
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** What the user can do on an [EntryForm]. */
class EntryFormActions(
    val onKey: (PadKey) -> Unit,
    val onClear: () -> Unit,
    val onDate: (LocalDate) -> Unit,
    val onKind: (Kind) -> Unit,
    val onNote: (String) -> Unit,
    val onCategory: (Category) -> Unit,
    /** Shows the save button if not null. */
    val onSave: (() -> Unit)?,
)

/** Replaces the note button on an [EntryForm] by the name of a Recurring entry and adds its interval. */
class RecurringFields(
    val name: String,
    val interval: Interval,
    val onName: (String) -> Unit,
    val onInterval: (Interval) -> Unit,
)

/**
 * Amount, small buttons, categories and number pad: used for a new Entry and for changing one.
 * Only the categories scroll. In landscape the number pad stands next to the categories.
 *
 * @param date null means today
 * @param tapSaves tapping a category saves at once, which is what it then says to TalkBack
 * @param saveLabel what the save button says
 * @param recurring for a Recurring entry, whose [date] is the next one due
 * @param earliestDate days before it cannot be chosen
 * @param receipt the photo; null hides its button
 */
@Composable
fun EntryForm(
    money: MoneyFormat,
    input: AmountInput,
    date: LocalDate?,
    today: LocalDate,
    kind: Kind,
    note: String,
    categories: List<Category>,
    selectedCategoryId: Long?,
    missing: Missing?,
    tapSaves: Boolean,
    actions: EntryFormActions,
    modifier: Modifier = Modifier,
    saveLabel: Int = R.string.save,
    recurring: RecurringFields? = null,
    earliestDate: LocalDate? = null,
    receipt: ReceiptField? = null,
    header: @Composable () -> Unit = {},
) {
    val amount = money.typed(input)
    val shown = remember(categories, kind) { categories.filter { it.kind == kind } }
    // Out here, because the two layouts below keep their saved state apart.
    val photo = receipt?.let { receiptPicker(it) }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val grid: @Composable (Modifier) -> Unit = { gridModifier ->
            CategoryGrid(
                categories = shown,
                selectedCategoryId = selectedCategoryId,
                spokenAmount = amount.takeIf { tapSaves && input.text.isNotEmpty() },
                onCategory = actions.onCategory,
                modifier = gridModifier,
            )
        }
        if (landscape) {
            Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    header()
                    DetailButtons(date, today, kind, note, actions, recurring, earliestDate, photo)
                    grid(Modifier.weight(1f))
                    // Not below the number pad: its keys need the height.
                    actions.onSave?.let { SaveButton(saveLabel, it) }
                }
                Column(Modifier.weight(0.8f).fillMaxHeight()) {
                    AmountLine(amount, input, missing, height = 48.dp)
                    NumberPad(money, actions.onKey, actions.onClear, Modifier.weight(1f).fillMaxWidth())
                }
            }
        } else {
            val padHeight = (maxHeight * 0.4f).coerceIn(192.dp, 300.dp)
            Column(Modifier.fillMaxSize()) {
                header()
                AmountLine(amount, input, missing)
                DetailButtons(date, today, kind, note, actions, recurring, earliestDate, photo)
                grid(Modifier.weight(1f))
                NumberPad(money, actions.onKey, actions.onClear, Modifier.height(padHeight).fillMaxWidth())
                actions.onSave?.let { SaveButton(saveLabel, it) }
            }
        }
    }
}

/** The amount, or what is missing. The hint stands here so that it never pushes "Undo" away. */
@Composable
internal fun AmountLine(amount: String, input: AmountInput, missing: Missing?, height: Dp = 56.dp) {
    val c = clearColors
    val hint = when (missing) {
        Missing.AMOUNT -> stringResource(R.string.enter_amount_first)
        Missing.NAME -> stringResource(R.string.enter_name)
        Missing.CATEGORY -> stringResource(R.string.choose_category)
        null -> null
    }
    Column(
        Modifier.fillMaxWidth().height(height).padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // With an amount typed, something else that is missing must not hide it.
        val both = hint != null && missing != Missing.AMOUNT
        // Sized by the room there is: a large system font must not make the amount smaller.
        val largest = with(LocalDensity.current) { 40.dp.toSp() }
        if (hint == null || both) {
            BasicText(
                amount,
                // A changed text is read out only if it is a live region itself, not just its parent.
                modifier = Modifier.weight(1f, fill = false).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.displaySmall.tabular()
                    .copy(
                        color = if (input.text.isEmpty()) c.body else c.heading,
                        textAlign = TextAlign.Center,
                        lineHeight = TextUnit.Unspecified,
                    ),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(largest * 0.3f, largest, largest * 0.025f),
            )
        }
        if (hint != null) {
            BasicText(
                hint,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = c.error, textAlign = TextAlign.Center, lineHeight = TextUnit.Unspecified,
                ),
                maxLines = 1,
                softWrap = false,
                autoSize = TextAutoSize.StepBased(largest * 0.25f, largest * (if (both) 0.35f else 0.55f), largest * 0.025f),
            )
        }
    }
}

@Composable
private fun DetailButtons(
    date: LocalDate?,
    today: LocalDate,
    kind: Kind,
    note: String,
    actions: EntryFormActions,
    recurring: RecurringFields?,
    earliestDate: LocalDate?,
    photo: ReceiptButton?,
) {
    var dateDialog by rememberSaveable { mutableStateOf(false) }
    var noteDialog by rememberSaveable { mutableStateOf(false) }
    val income = kind == Kind.INCOME
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        recurring?.let { NameAndInterval(it) }
        val day = dayName(date ?: today, today)
        DetailButton(
            icon = Icons.Outlined.CalendarToday,
            text = if (recurring != null) stringResource(R.string.next_due, day) else day,
            filled = date != null && date != today,
            action = stringResource(R.string.change_date),
            onClick = { dateDialog = true },
        )
        DetailButton(
            icon = if (income) Icons.Outlined.Add else Icons.Outlined.Remove,
            text = stringResource(if (income) R.string.income else R.string.expense),
            filled = income,
            action = stringResource(if (income) R.string.switch_to_expense else R.string.switch_to_income),
            onClick = { actions.onKind(if (income) Kind.EXPENSE else Kind.INCOME) },
        )
        photo?.let { DetailButton(Icons.Outlined.PhotoCamera, it.text, it.filled, it.action, it.onClick) }
        if (recurring == null) {
            DetailButton(
                icon = Icons.Outlined.Edit,
                text = stringResource(R.string.note),
                filled = note.isNotBlank(),
                action = stringResource(R.string.change_note),
                spokenValue = note.ifBlank { null },
                onClick = { noteDialog = true },
            )
        }
    }
    if (dateDialog) {
        DateDialog(date ?: today, earliestDate, onPick = { dateDialog = false; actions.onDate(it) }, onDismiss = { dateDialog = false })
    }
    if (noteDialog) {
        TextDialog(
            stringResource(R.string.note), note, MAX_NOTE_LENGTH,
            onDone = { noteDialog = false; actions.onNote(it) }, onDismiss = { noteDialog = false },
        )
    }
}

@Composable
private fun NameAndInterval(fields: RecurringFields) {
    var nameDialog by rememberSaveable { mutableStateOf(false) }
    var intervalDialog by rememberSaveable { mutableStateOf(false) }
    DetailButton(
        icon = Icons.Outlined.Edit,
        text = fields.name.ifBlank { stringResource(R.string.category_name) },
        filled = fields.name.isNotBlank(),
        action = stringResource(R.string.change_name),
        onClick = { nameDialog = true },
    )
    DetailButton(
        icon = Icons.Outlined.Repeat,
        text = intervalName(fields.interval),
        filled = fields.interval != Interval.MONTHLY,
        action = stringResource(R.string.change_interval),
        onClick = { intervalDialog = true },
    )
    if (nameDialog) {
        TextDialog(
            stringResource(R.string.category_name), fields.name, MAX_RECURRING_NAME_LENGTH,
            onDone = { nameDialog = false; fields.onName(it) }, onDismiss = { nameDialog = false },
        )
    }
    if (intervalDialog) {
        AlertDialog(
            onDismissRequest = { intervalDialog = false },
            title = { Text(stringResource(R.string.interval)) },
            text = {
                Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                    for (option in Interval.entries) {
                        ChoiceRow(intervalName(option), option == fields.interval) { intervalDialog = false; fields.onInterval(option) }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { intervalDialog = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
internal fun intervalName(interval: Interval): String = stringResource(
    when (interval) {
        Interval.WEEKLY -> R.string.interval_weekly
        Interval.MONTHLY -> R.string.interval_monthly
        Interval.QUARTERLY -> R.string.interval_quarterly
        Interval.HALF_YEARLY -> R.string.interval_half_yearly
        Interval.YEARLY -> R.string.interval_yearly
    },
)

/** A small button; [filled] when it holds something other than the usual. */
@Composable
private fun DetailButton(
    icon: ImageVector,
    text: String,
    filled: Boolean,
    action: String,
    onClick: () -> Unit,
    spokenValue: String? = null,
) {
    val c = clearColors
    val content = if (filled) c.onAction else c.heading
    val spoken = if (spokenValue == null) text else "$text: $spokenValue"
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = action, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = spoken },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 36.dp)
                .background(if (filled) c.action else c.raised, CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clearAndSetSemantics { },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text, color = content, style = MaterialTheme.typography.labelLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 200.dp),
            )
        }
    }
}

@Composable
private fun CategoryGrid(
    categories: List<Category>,
    selectedCategoryId: Long?,
    spokenAmount: String?,
    onCategory: (Category) -> Unit,
    modifier: Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items(categories, key = { it.id }) { category ->
            CategoryTile(category, category.id == selectedCategoryId, spokenAmount) { onCategory(category) }
        }
    }
}

@Composable
private fun CategoryTile(category: Category, marked: Boolean, spokenAmount: String?, onClick: () -> Unit) {
    val c = clearColors
    val shape = RoundedCornerShape(14.dp)
    val name = categoryName(category)
    val spoken = if (spokenAmount != null) stringResource(R.string.save_as_spoken, spokenAmount, name) else name
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(shape)
            .background(if (marked) c.tint else c.raised)
            .then(if (marked) Modifier.border(2.dp, c.action, shape) else Modifier)
            .clickable(onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                if (marked) selected = true
                onClick { onClick(); true }
            }
            .padding(horizontal = 4.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CategoryBadge(category.color, category.symbol, 32.dp)
        Spacer(Modifier.height(2.dp))
        // A bit smaller rather than cut off, for long names and large system fonts.
        BasicText(
            name,
            style = MaterialTheme.typography.labelMedium.copy(color = c.heading, textAlign = TextAlign.Center),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(9.sp, MaterialTheme.typography.labelMedium.fontSize, 0.5.sp),
        )
    }
}

@Composable
internal fun SaveButton(label: Int = R.string.save, onSave: () -> Unit) {
    Button(onClick = onSave, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp).heightIn(min = 48.dp)) {
        Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(initial: LocalDate, earliest: LocalDate?, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The calendar does not fit in landscape or on very small screens; typing the date does.
    val small = LocalConfiguration.current.screenHeightDp < 560
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        initialDisplayMode = if (small) DisplayMode.Input else DisplayMode.Picker,
        selectableDates = remember(earliest) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = earliest == null || dayOf(utcTimeMillis) >= earliest
                override fun isSelectableYear(year: Int) = earliest == null || year >= earliest.year
            }
        },
    )
    val chosen = state.selectedDateMillis?.let(::dayOf)?.takeIf { earliest == null || it >= earliest }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = chosen != null,
                onClick = { chosen?.let(onPick) },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state, showModeToggle = !small)
    }
}

/** The date picker counts in UTC. */
private fun dayOf(utcMillis: Long): LocalDate = Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

/** Asks for one line of text, a note or a name. */
@Composable
private fun TextDialog(title: String, initial: String, maxLength: Int, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = noteText(it, maxLength) },
                singleLine = true,
                keyboardOptions = sentenceKeyboard,
                keyboardActions = KeyboardActions(onDone = { onDone(text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onDone(text) }) { Text(stringResource(R.string.ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

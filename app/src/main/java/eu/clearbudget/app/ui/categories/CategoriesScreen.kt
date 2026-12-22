package eu.clearbudget.app.ui.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.ui.BackButton
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.ClearTopBar
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.groupShape
import eu.clearbudget.app.ui.theme.clearColors

/** The categories of one kind in their order. Buttons instead of dragging also work with TalkBack. */
@Composable
fun CategoriesScreen(
    onBack: () -> Unit,
    onOpen: (Category) -> Unit,
    onNew: (Kind) -> Unit,
    viewModel: CategoriesViewModel = viewModel(),
) {
    val c = clearColors
    val loaded by viewModel.categories.collectAsStateWithLifecycle()
    var kind by rememberSaveable { mutableStateOf(Kind.EXPENSE) }
    Scaffold(
        containerColor = c.page,
        topBar = { ClearTopBar(stringResource(R.string.menu_categories), navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                Kind.entries.forEachIndexed { index, option ->
                    SegmentedButton(
                        selected = option == kind,
                        onClick = { kind = option },
                        shape = SegmentedButtonDefaults.itemShape(index, Kind.entries.size),
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text(stringResource(if (option == Kind.EXPENSE) R.string.expenses else R.string.incomes)) }
                }
            }
            val shown = loaded?.filter { it.kind == kind } ?: return@Column
            LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)) {
                itemsIndexed(shown, key = { _, category -> category.id }) { index, category ->
                    CategoryRow(
                        category = category,
                        isFirst = index == 0,
                        isLast = index == shown.lastIndex,
                        onOpen = { onOpen(category) },
                        onMove = { viewModel.move(category, it) },
                        modifier = Modifier.animateItem().clip(groupShape(index, shown.size)),
                    )
                }
                item(key = "new") {
                    Button(onClick = { onNew(kind) }, modifier = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 48.dp)) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.new_category))
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryRow(
    category: Category,
    isFirst: Boolean,
    isLast: Boolean,
    onOpen: () -> Unit,
    onMove: (Int) -> Unit,
    modifier: Modifier,
) {
    val c = clearColors
    val name = categoryName(category)
    Row(
        modifier
            .fillMaxWidth()
            .background(c.raised)
            .clickable(role = Role.Button, onClick = onOpen)
            .heightIn(min = 56.dp)
            .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(category.color, category.symbol, 36.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            name, style = MaterialTheme.typography.bodyLarge, color = c.heading,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        MoveButton(Icons.Outlined.KeyboardArrowUp, stringResource(R.string.move_up, name), enabled = !isFirst) { onMove(-1) }
        MoveButton(Icons.Outlined.KeyboardArrowDown, stringResource(R.string.move_down, name), enabled = !isLast) { onMove(1) }
    }
}

@Composable
private fun MoveButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = clearColors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(contentColor = c.heading, disabledContentColor = c.body.copy(alpha = 0.35f)),
    ) { Icon(icon, contentDescription = label) }
}

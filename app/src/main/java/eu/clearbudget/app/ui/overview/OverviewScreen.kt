package eu.clearbudget.app.ui.overview

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.core.BudgetMonth
import eu.clearbudget.app.core.OverviewRow
import eu.clearbudget.app.data.Category
import eu.clearbudget.app.ui.CategoryBadge
import eu.clearbudget.app.ui.KindSwitch
import eu.clearbudget.app.ui.MoneyFormat
import eu.clearbudget.app.ui.budgetColor
import eu.clearbudget.app.ui.budgetText
import eu.clearbudget.app.ui.categoryColor
import eu.clearbudget.app.ui.categoryName
import eu.clearbudget.app.ui.currentLocale
import eu.clearbudget.app.ui.groupShape
import eu.clearbudget.app.ui.monthName
import eu.clearbudget.app.ui.rememberMoneyFormat
import eu.clearbudget.app.ui.rememberToday
import eu.clearbudget.app.ui.theme.clearColors
import eu.clearbudget.app.ui.theme.tabular

/** Where the money of one month went: a sum and a bar for each category, largest first. */
@Composable
fun OverviewScreen(
    onOpen: (categoryId: Long, month: BudgetMonth) -> Unit,
    menu: @Composable () -> Unit,
    viewModel: OverviewViewModel = viewModel(),
) {
    val c = clearColors
    val today = rememberToday()
    LaunchedEffect(today) { viewModel.setToday(today) }
    val loaded by viewModel.data.collectAsStateWithLifecycle()
    Scaffold(
        containerColor = c.page,
        topBar = { loaded?.let { MonthBar(it, viewModel::showPrevious, viewModel::showNext, menu) } },
    ) { padding ->
        val data = loaded ?: return@Scaffold
        val money = rememberMoneyFormat(data.chosenCurrency)
        // Another month starts at the top, with its sum.
        key(data.month) {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 16.dp),
            ) {
                item(key = "head") {
                    KindSwitch(data.kind, viewModel::setKind, Modifier.padding(vertical = 8.dp))
                    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 16.dp).semantics(mergeDescendants = true) { }) {
                        Text(money.format(data.sum), style = MaterialTheme.typography.headlineMedium.tabular(), color = c.heading)
                        data.totalBudget?.let {
                            Text(
                                budgetText(data.sum, it, money, full = true),
                                style = MaterialTheme.typography.bodyLarge.tabular(), color = budgetColor(data.sum, it),
                            )
                        }
                    }
                }
                if (data.rows.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            stringResource(R.string.no_entries_in_month),
                            style = MaterialTheme.typography.titleMedium.copy(textAlign = TextAlign.Center), color = c.body,
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                        )
                    }
                }
                itemsIndexed(data.rows, key = { _, row -> row.categoryId }) { index, row ->
                    val category = data.categories[row.categoryId] ?: return@itemsIndexed
                    CategorySumRow(row, category, money, groupShape(index, data.rows.size)) { onOpen(row.categoryId, data.month) }
                }
            }
        }
    }
}

/** The month between two arrows, which stop at the first and the last month with Entries. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MonthBar(data: OverviewData, onPrevious: () -> Unit, onNext: () -> Unit, menu: @Composable () -> Unit) {
    val largest = MaterialTheme.typography.titleLarge.fontSize
    Row(
        Modifier.fillMaxWidth().background(clearColors.page).windowInsetsPadding(TopAppBarDefaults.windowInsets).height(64.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Arrow(
            Icons.AutoMirrored.Outlined.KeyboardArrowLeft, stringResource(R.string.previous_month),
            enabled = data.month.start > data.firstMonth.start, onClick = onPrevious,
        )
        // Smaller rather than cut off, for long names and large system fonts.
        BasicText(
            monthName(data.month, currentLocale()),
            style = MaterialTheme.typography.titleLarge.copy(
                color = clearColors.heading, textAlign = TextAlign.Center, lineHeight = TextUnit.Unspecified,
            ),
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(10.sp, largest, 0.5.sp),
            modifier = Modifier.weight(1f).semantics {
                heading()
                liveRegion = LiveRegionMode.Polite
            },
        )
        Arrow(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight, stringResource(R.string.next_month),
            enabled = data.month.start < data.lastMonth.start, onClick = onNext,
        )
        menu()
    }
}

@Composable
private fun Arrow(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val c = clearColors
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(contentColor = c.heading, disabledContentColor = c.body.copy(alpha = 0.35f)),
    ) { Icon(icon, contentDescription = label) }
}

/** One element for TalkBack: name, sum and what is left of the budget. */
@Composable
private fun CategorySumRow(row: OverviewRow, category: Category, money: MoneyFormat, shape: Shape, onClick: () -> Unit) {
    val c = clearColors
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.raised)
            .clickable(role = Role.Button, onClickLabel = stringResource(R.string.show_entries), onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryBadge(category.color, category.symbol, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row {
                Text(
                    categoryName(category), style = MaterialTheme.typography.bodyLarge, color = c.heading,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(money.format(row.amount), style = MaterialTheme.typography.bodyLarge.tabular(), color = c.heading, maxLines = 1)
            }
            Bar(row.share, categoryColor(category.color))
            row.budget?.let {
                Text(
                    budgetText(row.amount, it, money, full = true),
                    style = MaterialTheme.typography.bodyMedium.tabular(), color = budgetColor(row.amount, it),
                )
            }
        }
    }
}

/** Always the sum relative to the largest category, never the budget. Decorative: the sum stands above it. */
@Composable
private fun Bar(share: Float, color: Color) {
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(clearColors.soft)) {
        Box(Modifier.fillMaxWidth(share).fillMaxHeight().background(color, CircleShape))
    }
}

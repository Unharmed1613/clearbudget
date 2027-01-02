package eu.clearbudget.app.ui

import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.List
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.ShortNavigationBarItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.info.InfoScreen
import eu.clearbudget.app.info.ThisApp
import eu.clearbudget.app.reminders.Reminders
import eu.clearbudget.app.ui.budgets.BudgetsScreen
import eu.clearbudget.app.ui.budgets.EditBudgetScreen
import eu.clearbudget.app.ui.categories.CategoriesScreen
import eu.clearbudget.app.ui.categories.EditCategoryScreen
import eu.clearbudget.app.ui.due.DueScreen
import eu.clearbudget.app.ui.entries.EditEntryScreen
import eu.clearbudget.app.ui.entries.EntriesScreen
import eu.clearbudget.app.ui.overview.CategoryEntriesScreen
import eu.clearbudget.app.ui.overview.OverviewScreen
import eu.clearbudget.app.ui.quick.QuickEntryScreen
import eu.clearbudget.app.ui.recurring.EditRecurringScreen
import eu.clearbudget.app.ui.recurring.RecurringScreen
import eu.clearbudget.app.ui.settings.SettingsScreen
import eu.clearbudget.app.ui.theme.clearColors
import kotlinx.serialization.Serializable

/** The screens of the app. */
sealed interface Route {
    /** Quick entry, the start screen. */
    @Serializable data object Add : Route

    /** The list of Entries. */
    @Serializable data object Entries : Route

    /** The sums of a month. */
    @Serializable data object Overview : Route

    /** The Entries of one category in the month that begins on [monthStart], an ISO date. */
    @Serializable data class CategoryEntries(val categoryId: Long, val monthStart: String) : Route

    /** One Entry to change or delete; with [due], [id] is a Due entry that is changed and then added. */
    @Serializable data class EditEntry(val id: Long, val due: Boolean = false) : Route

    /** The Due entries. */
    @Serializable data object Due : Route

    /** The Recurring entries. */
    @Serializable data object Recurring : Route

    /** One Recurring entry; [id] 0 adds a new one. */
    @Serializable data class EditRecurring(val id: Long) : Route

    @Serializable data object Categories : Route

    /** One category; [id] 0 adds a new one. No enum here: a minified build could not find it by name. */
    @Serializable data class EditCategory(val id: Long, val income: Boolean) : Route

    /** The Total budget and the budgets of the categories. */
    @Serializable data object Budgets : Route

    /** One budget; [categoryId] 0 is the Total budget. */
    @Serializable data class EditBudget(val categoryId: Long) : Route

    @Serializable data object Settings : Route

    /** About the app: website, privacy, licenses. */
    @Serializable data object Info : Route
}

private class Tab(val route: Route, val label: Int, val icon: ImageVector)

private val tabs = listOf(
    Tab(Route.Add, R.string.tab_add, Icons.Outlined.AddCircleOutline),
    Tab(Route.Entries, R.string.tab_entries, Icons.AutoMirrored.Outlined.List),
    Tab(Route.Overview, R.string.tab_overview, Icons.Outlined.BarChart),
)

/**
 * The whole app: screens, the bar at the bottom and one place for messages with "Undo".
 * [openDue] shows the Due entries on top of what is open, so nothing typed is lost.
 */
@Composable
fun ClearBudgetApp(
    navController: NavHostController = rememberNavController(),
    openDue: Boolean = false,
    onDueOpened: () -> Unit = {},
) {
    val context = LocalContext.current
    // Whenever the app comes to the front, and when a new day begins while it is open.
    LifecycleResumeEffect(rememberToday()) {
        Reminders.onAppOpened(context)
        onPauseOrDispose { }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val current = tabs.firstOrNull { tab -> backStackEntry?.destination?.hasRoute(tab.route::class) == true }
    val menu: @Composable () -> Unit = {
        MainMenu(
            listOf(
                R.string.menu_recurring to { navController.navigate(Route.Recurring) { launchSingleTop = true } },
                R.string.menu_categories to { navController.navigate(Route.Categories) { launchSingleTop = true } },
                R.string.menu_budgets to { navController.navigate(Route.Budgets) { launchSingleTop = true } },
                R.string.menu_settings to { navController.navigate(Route.Settings) { launchSingleTop = true } },
                R.string.info_page_title to { navController.navigate(Route.Info) { launchSingleTop = true } },
            ),
        )
    }
    val sides = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Column(Modifier.fillMaxSize().background(clearColors.page)) {
        Box(
            Modifier
                .weight(1f)
                .then(if (current != null) Modifier.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier),
        ) {
            NavHost(
                navController = navController,
                startDestination = Route.Add,
                enterTransition = { fadeIn(tween(150)) },
                exitTransition = { fadeOut(tween(100)) },
            ) {
                composable<Route.Add> { entry ->
                    QuickEntryScreen(
                        onDue = { navController.from(entry) { navigate(Route.Due) } },
                        menu = menu,
                        modifier = Modifier.windowInsetsPadding(sides),
                    )
                }
                composable<Route.Entries> { entry ->
                    EntriesScreen(
                        onOpen = { id -> navController.from(entry) { openForm(Route.EditEntry(id)) } },
                        menu = menu,
                    )
                }
                composable<Route.Overview> { entry ->
                    OverviewScreen(
                        onOpen = { id, month ->
                            navController.from(entry) { navigate(Route.CategoryEntries(id, month.start.toString())) }
                        },
                        menu = menu,
                    )
                }
                composable<Route.CategoryEntries> { entry ->
                    CategoryEntriesScreen(
                        onBack = { navController.from(entry) { popBackStack() } },
                        onOpen = { id -> navController.from(entry) { openForm(Route.EditEntry(id)) } },
                    )
                }
                composable<Route.EditEntry> { entry -> EditEntryScreen(onBack = { navController.from(entry) { popBackStack() } }) }
                composable<Route.Due> { entry ->
                    DueScreen(
                        onBack = { navController.from(entry) { popBackStack() } },
                        onChange = { id -> navController.from(entry) { openForm(Route.EditEntry(id, due = true)) } },
                    )
                }
                composable<Route.Recurring> { entry ->
                    RecurringScreen(
                        onBack = { navController.from(entry) { popBackStack() } },
                        onOpen = { id -> navController.from(entry) { openForm(Route.EditRecurring(id)) } },
                    )
                }
                composable<Route.EditRecurring> { entry -> EditRecurringScreen(onBack = { navController.from(entry) { popBackStack() } }) }
                composable<Route.Categories> { entry ->
                    CategoriesScreen(
                        onBack = { navController.from(entry) { popBackStack() } },
                        onOpen = { navController.from(entry) { openForm(Route.EditCategory(it.id, it.kind == Kind.INCOME)) } },
                        onNew = { navController.from(entry) { openForm(Route.EditCategory(0, it == Kind.INCOME)) } },
                    )
                }
                composable<Route.EditCategory> { entry ->
                    val route = entry.toRoute<Route.EditCategory>()
                    EditCategoryScreen(route.id, if (route.income) Kind.INCOME else Kind.EXPENSE, onBack = { navController.from(entry) { popBackStack() } })
                }
                composable<Route.Budgets> { entry ->
                    BudgetsScreen(
                        onBack = { navController.from(entry) { popBackStack() } },
                        onOpen = { id -> navController.from(entry) { openForm(Route.EditBudget(id)) } },
                    )
                }
                composable<Route.EditBudget> { entry -> EditBudgetScreen(onBack = { navController.from(entry) { popBackStack() } }) }
                composable<Route.Settings> { entry ->
                    SettingsScreen(onBack = { navController.from(entry) { popBackStack() } })
                }
                composable<Route.Info> { entry -> InfoScreen(ThisApp, onBack = { navController.from(entry) { popBackStack() } }) }
            }
            // After the NavHost, which sets the start screen first.
            LaunchedEffect(openDue) {
                if (openDue) {
                    navController.navigate(Route.Due) { launchSingleTop = true }
                    onDueOpened()
                }
            }
            // On top while typing, so that "Undo" never covers the number pad.
            val onTop = current?.route == Route.Add
            MessageHost(
                Modifier.align(if (onTop) Alignment.TopCenter else Alignment.BottomCenter).windowInsetsPadding(sides)
                    // Takes back most of the margin of the snackbar, so it stays clear of the amount.
                    .then(if (onTop) Modifier.offset(y = (-10).dp) else Modifier),
            )
        }
        if (current != null) {
            ShortNavigationBar(containerColor = clearColors.card) {
                for (tab in tabs) {
                    ShortNavigationBarItem(
                        selected = tab == current,
                        onClick = {
                            navController.navigate(tab.route) {
                                popUpTo<Route.Add> { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(tab.icon, contentDescription = null) },
                        colors = ShortNavigationBarItemDefaults.colors(
                            selectedIndicatorColor = MaterialTheme.colorScheme.tertiaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        ),
                        label = {
                            // A bit smaller rather than broken within the word.
                            val style = LocalTextStyle.current
                            BasicText(
                                stringResource(tab.label),
                                style = style.copy(color = LocalContentColor.current),
                                maxLines = 1,
                                autoSize = TextAutoSize.StepBased(9.sp, style.fontSize, 0.5.sp),
                            )
                        },
                    )
                }
            }
        }
    }
}

/** With TalkBack, "Undo" is reached by swiping, which takes longer than any fixed time; so it stays until it is answered or replaced. */
internal fun messageDuration(canUndo: Boolean, touchExploration: Boolean): SnackbarDuration = when {
    !canUndo -> SnackbarDuration.Short
    touchExploration -> SnackbarDuration.Indefinite
    else -> SnackbarDuration.Long
}

@Composable
private fun MessageHost(modifier: Modifier) {
    val message by Messages.current.collectAsStateWithLifecycle()
    val host = remember { SnackbarHostState() }
    val text = message?.text?.invoke()
    val undo = stringResource(R.string.undo)
    val accessibility = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    LaunchedEffect(message) {
        val shown = message
        if (shown == null || text == null) return@LaunchedEffect
        val canUndo = shown.undo != null
        val duration = messageDuration(canUndo, accessibility?.isTouchExplorationEnabled == true)
        val result = host.showSnackbar(
            message = text,
            actionLabel = undo.takeIf { canUndo },
            withDismissAction = duration == SnackbarDuration.Indefinite,
            duration = duration,
        )
        if (result == SnackbarResult.ActionPerformed) Messages.undo(shown) else Messages.dismiss(shown)
    }
    SnackbarHost(host, modifier) { MessageBar(it) }
}

/** Like Material's, but a large system font gets the whole width and at most three lines, so the number pad stays free. */
@Composable
private fun MessageBar(data: SnackbarData) {
    val visuals = data.visuals
    Snackbar(
        modifier = Modifier.padding(12.dp),
        action = visuals.actionLabel?.let { label ->
            {
                TextButton(onClick = data::performAction, colors = ButtonDefaults.textButtonColors(contentColor = SnackbarDefaults.actionColor)) {
                    Text(label)
                }
            }
        },
        dismissAction = if (!visuals.withDismissAction) null else {
            {
                IconButton(onClick = data::dismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close))
                }
            }
        },
        actionOnNewLine = LocalDensity.current.fontScale >= 1.3f,
    ) {
        val style = LocalTextStyle.current
        BasicText(
            visuals.message,
            style = style.copy(color = LocalContentColor.current, lineHeight = TextUnit.Unspecified),
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            autoSize = TextAutoSize.StepBased(style.fontSize * 0.5f, style.fontSize, 0.5.sp),
        )
    }
}

/**
 * Opens a form with "Save" at the bottom. A pending message goes away: it would lie over that button,
 * and its "Undo" could delete the very Entry that is being changed.
 */
private fun NavHostController.openForm(route: Route) {
    Messages.clear()
    navigate(route)
}

/** Runs [action] only while [entry] is the current screen, so a double tap neither opens nor closes two. */
private fun NavHostController.from(entry: NavBackStackEntry, action: NavHostController.() -> Unit) {
    if (currentBackStackEntry?.id == entry.id) action()
}

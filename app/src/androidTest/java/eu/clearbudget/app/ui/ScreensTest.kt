package eu.clearbudget.app.ui

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.then
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.RecurringDraft
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Checks the layout on other phones and saves pictures to files/screens for a look by eye. */
@RunWith(AndroidJUnit4::class)
class ScreensTest : AppTest() {
    /** A forced size is scaled to fit, so a dp has fewer pixels than usual. */
    private fun pixelsPerDp(width: Int, height: Int): Float {
        val metrics = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics
        return minOf(metrics.widthPixels / width.toFloat(), metrics.heightPixels / height.toFloat())
    }

    /** A screen of [width] x [height] dp with bars of 24 dp each, scaled into the real one. */
    private fun phone(width: Int, height: Int): DeviceConfigurationOverride {
        val bar = (24 * pixelsPerDp(width, height)).toInt()
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, bar, 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bar))
            .build()
        return DeviceConfigurationOverride.ForcedSize(DpSize(width.dp, height.dp)) then DeviceConfigurationOverride.WindowInsets(insets)
    }

    private val slip = "3f2504e0-4f89-41d3-9a0c-0305e82c3301.jpg"

    @Before fun someEntries() = runBlocking {
        val categories = repository.categories.first().associateBy { it.key }
        val today = LocalDate.now()
        suspend fun add(key: String, amount: Long, daysAgo: Long, note: String? = null, receipt: String? = null) {
            val category = categories.getValue(key)
            repository.add(Entry(kind = category.kind, amount = amount, categoryId = category.id, date = today.minusDays(daysAgo), note = note, receiptFile = receipt, createdAt = amount))
        }
        File(ReceiptStore.testRoot, "receipts/$slip").apply { parentFile!!.mkdirs() }.outputStream().use(::writeTillSlip)
        add("groceries", 1250, 0, "Wochenmarkt", slip)
        add("transport", 2590, 0)
        add("housing", 42000, 1, "Miete Dezember, Überweisung an die Hausverwaltung mit einem langen Zusatz")
        add("salary", 285000, 1)
        add("eating_out", 1890, 40)
        val month = budgetMonthOf(today, 1)
        // Overspent as soon as the rent counts in the same month; the groceries stay below theirs.
        repository.setBudget(null, 40_000, month)
        repository.setBudget(categories.getValue("groceries").id, 25_000, month)
        repository.saveRecurring(
            0, RecurringDraft("Miete", Kind.EXPENSE, 85_000, categories.getValue("housing").id, Interval.MONTHLY, today.minusMonths(1)), today,
        )
        repository.saveRecurring(
            0,
            RecurringDraft(
                "Kfz-Versicherung mit einem langen Namen", Kind.EXPENSE, 123_456,
                categories.getValue("insurance").id, Interval.YEARLY, today.plusDays(1),
            ),
            today,
        )
        Unit
    }

    private fun bounds(label: String): Rect =
        rule.onAllNodes(hasText(label) or hasContentDescription(label)).fetchSemanticsNodes().first().boundsInRoot

    /** How high a text is really drawn, measured in the picture: layout values ignore what is cut off. */
    private fun drawnHeightDp(text: String): Float {
        val image = rule.onNode(hasText(text), useUnmergedTree = true).captureToImage().toPixelMap()
        val rows = (0 until image.height).filter { y -> (0 until image.width).any { x -> image[x, y] != image[0, 0] } }
        return with(rule.density) { (rows.last() - rows.first() + 1).toDp().value }
    }

    /** The second row of categories ends above the number pad. */
    private fun assertTwoRowsVisible() {
        val secondRow = bounds("Freizeit")
        assertTrue("$secondRow is cut off", secondRow.bottom <= bounds("1").top && secondRow.height > 0)
        val first = bounds("Lebensmittel")
        assertTrue("Second row is cut: $secondRow, first: $first", secondRow.height >= first.height - 1)
    }

    /** Every key of the number pad is at least 48 dp high. */
    private fun assertKeysLargeEnough(pixelsPerDp: Float) {
        for (key in listOf("1", "4", "7", "0")) {
            val height = bounds(key).height / pixelsPerDp
            assertTrue("Key $key is only $height dp high", height >= 48)
        }
    }

    private fun allScreens(name: String) {
        screenshot("$name-add")
        tap("2 fällig")
        waitFor("Überspringen")
        screenshot("$name-due")
        tap("Ändern")
        waitFor("Fällige Buchung eintragen")
        screenshot("$name-due-edit")
        tap("Zurück")
        waitFor("Überspringen")
        tap("Zurück")
        waitFor("2 fällig")
        tap("Buchungen")
        waitFor("Wochenmarkt")
        screenshot("$name-entries")
        tap("Wochenmarkt")
        waitFor("Buchung ändern")
        screenshot("$name-edit")
        tap("Foto")
        waitFor("Ersetzen")
        screenshot("$name-photo")
        tap("Ersetzen")
        waitFor("Aufnehmen")
        screenshot("$name-photo-source")
        tapLast("Abbrechen")
        waitGone("Aufnehmen")
        tap("Zurück")
        tap("Filter")
        waitFor("Fertig")
        screenshot("$name-filter")
        tapLast("Eigener Zeitraum")
        waitFor("Abbrechen")
        screenshot("$name-range")
        tapLast("Abbrechen")
        waitGone("Abbrechen")
        tapLast("Dieser Monat")
        tapLast("Fertig")
        waitGone("Fertig")
        waitFor("Filter aktiv")
        screenshot("$name-filtered")
        tap("Zurücksetzen")
        tap("Übersicht")
        waitFor("Voriger Monat")
        waitFor("Lebensmittel")
        screenshot("$name-overview")
        tap("Lebensmittel")
        waitGone("Voriger Monat")
        waitFor("Wochenmarkt")
        screenshot("$name-overview-category")
        tap("Zurück")
        openMenu("Budgets")
        waitFor("Gesamtbudget")
        screenshot("$name-budgets")
        tap("Gesamtbudget")
        waitFor("Budget entfernen")
        screenshot("$name-budget")
        tap("Zurück")
        waitFor("Lebensmittel")
        tap("Zurück")
        openMenu("Wiederkehrend")
        waitFor("Miete")
        screenshot("$name-recurring")
        tap("Miete")
        waitFor("Wiederkehrendes ändern")
        screenshot("$name-recurring-edit")
        tap("Monatlich")
        waitFor("Vierteljährlich")
        screenshot("$name-interval")
        tapLast("Abbrechen")
        waitGone("Vierteljährlich")
        tap("Zurück")
        waitFor("Neue wiederkehrende Buchung")
        tap("Zurück")
        openMenu("Kategorien")
        waitFor("Wohnen")
        screenshot("$name-categories")
        tap("Wohnen")
        waitFor("Farbe")
        screenshot("$name-category")
        tap("Zurück")
        waitFor("Lebensmittel nach unten")
        tap("Zurück")
        openMenu("Einstellungen")
        waitFor("Darstellung")
        screenshot("$name-settings")
        rule.onNode(hasText("Auch in der Galerie zeigen")).performScrollTo()
        screenshot("$name-settings-photos")
        tap("Zurück")
        openMenu("Info")
        waitFor("Entwickelt von Timo Genzen")
        screenshot("$name-info")
        rule.onNode(hasText("Verwendete Bibliotheken")).performScrollTo()
        screenshot("$name-info-end")
        tap("Verwendete Bibliotheken")
        waitFor("Gson")
        screenshot("$name-libraries")
    }

    @Test fun germanDark() { show(dark = true, override = germanPhone); allScreens("dark") }

    @Test fun germanLight() { show(dark = false, override = germanPhone); allScreens("light") }

    @Test fun english() {
        show(dark = false, override = DeviceConfigurationOverride.Locales(LocaleList("en-US")))
        waitFor("Groceries")
        screenshot("en-add")
        tap("2 due")
        waitFor("Skip")
        screenshot("en-due")
        tap("Back")
        waitFor("2 due")
        tap("More options")
        tap(rule.activity.getString(R.string.menu_recurring))
        waitFor("New recurring entry")
        screenshot("en-recurring")
        tap("Back")
        tap("Entries")
        waitFor("Today")
        screenshot("en-entries")
        tap("Overview")
        waitFor("Previous month")
        waitFor("Groceries")
        screenshot("en-overview")
    }

    @Test fun smallPhoneShowsTwoRowsOfCategories() {
        show(override = germanPhone then phone(360, 640))
        assertTwoRowsVisible()
        allScreens("small")
    }

    @Test fun doubleFontSize() {
        show(override = germanPhone then DeviceConfigurationOverride.FontScale(2f))
        val amount = drawnHeightDp("0\u00a0€")
        assertTrue("The amount is only $amount dp", amount >= 24)
        allScreens("font2")
    }

    @Test fun smallPhoneWithDoubleFontSize() {
        show(override = germanPhone then phone(360, 640) then DeviceConfigurationOverride.FontScale(2f))
        allScreens("small-font2")
    }

    private fun backupScreens(name: String) {
        openMenu("Einstellungen")
        tap("Sichern")
        waitFor("Passwort wiederholen")
        screenshot("$name-backup-password")
        tapLast("Abbrechen")
        waitGone("Passwort wiederholen")
        rule.onNode(hasText("Mit Dropbox verbinden")).performScrollTo()
        screenshot("$name-cloud")
        runBlocking { cloud.connect("test-passwort") }
        waitFor("Verbindung trennen")
        rule.onNode(hasText("Verbindung trennen")).performScrollTo()
        screenshot("$name-cloud-connected")
    }

    @Test fun backup() { show(override = germanPhone); backupScreens("dark") }

    @Test fun backupWithDoubleFontSize() {
        show(override = germanPhone then DeviceConfigurationOverride.FontScale(2f))
        backupScreens("font2")
    }

    /** A name that does not fit beside its amount stands above it and is not broken within a word. */
    @Test fun doubleFontSizeBreaksNoNameInBudgetsAndOverview() {
        runBlocking {
            val insurance = repository.categories.first().first { it.key == "insurance" }
            repository.add(Entry(kind = insurance.kind, amount = 123_456, categoryId = insurance.id, date = LocalDate.now(), createdAt = 1))
        }
        show(override = germanPhone then DeviceConfigurationOverride.FontScale(2f))
        tap("Übersicht")
        waitFor("Voriger Monat")
        assertOneLine("Versicherung")
        openMenu("Budgets")
        waitFor("Gesamtbudget")
        assertOneLine("Gesundheit")
    }

    @Test fun smallPhoneWithDoubleFontSizeBreaksNoWord() {
        show(override = germanPhone then phone(360, 640) then DeviceConfigurationOverride.FontScale(2f))
        assertOneLine("Buchungen")
        tap("Buchungen")
        waitFor("Wochenmarkt")
        assertOneLine("Lebensmittel")
        openMenu("Kategorien")
        waitFor("Wohnen")
        assertOneLine("Lebensmittel")
    }

    /** What was saved stays for a while, so it must leave room for the next amount. */
    @Test fun smallPhoneWithDoubleFontSizeKeepsTheNumberPadFreeWhenSaved() {
        runBlocking { repository.setBudget(repository.categories.first().first { it.key == "groceries" }.id, 100, budgetMonthOf(LocalDate.now(), 1)) }
        show(override = germanPhone then phone(360, 640) then DeviceConfigurationOverride.FontScale(2f))
        add("999,99", "Lebensmittel")
        waitFor("Rückgängig")
        val message = rule.onNode(hasText("gespeichert. ", substring = true), useUnmergedTree = true)
        val undo = rule.onNode(hasText("Rückgängig")).fetchSemanticsNode().boundsInRoot
        val pad = rule.onNode(hasText("1") and hasClickAction()).fetchSemanticsNode().boundsInRoot
        assertTrue("The message ends at ${undo.bottom}, the number pad starts at ${pad.top}", maxOf(undo.bottom, message.fetchSemanticsNode().boundsInRoot.bottom) <= pad.top)
        val layouts = mutableListOf<TextLayoutResult>()
        message.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertTrue("${layouts.single().lineCount} lines", layouts.single().lineCount <= 3)
        screenshot("small-font2-saved", covered = true)
    }

    private fun assertOneLine(text: String) {
        val layouts = mutableListOf<TextLayoutResult>()
        rule.onNode(hasText(text), useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertEquals("Lines of $text", 1, layouts.single().lineCount)
    }

    @Test fun landscape() {
        show(override = germanPhone then phone(800, 360))
        assertTrue(bounds("Lebensmittel").right <= bounds("1").left)
        assertKeysLargeEnough(pixelsPerDp(800, 360))
        screenshot("land-add")
        tap("Buchungen")
        tap("Wochenmarkt")
        waitFor("Buchung ändern")
        assertKeysLargeEnough(pixelsPerDp(800, 360))
        screenshot("land-edit")
        tap("Foto")
        waitFor("Ersetzen")
        screenshot("land-photo")
        tap("Schließen")
        waitGone("Ersetzen")
        tap("Zurück")
        tap("Übersicht")
        waitFor("Voriger Monat")
        screenshot("land-overview")
        openMenu("Budgets")
        tap("Gesamtbudget")
        waitFor("Budget entfernen")
        assertKeysLargeEnough(pixelsPerDp(800, 360))
        screenshot("land-budget")
        tap("Zurück")
        waitFor("Lebensmittel")
        tap("Zurück")
        openMenu("Wiederkehrend")
        tap("Miete")
        waitFor("Wiederkehrendes ändern")
        assertKeysLargeEnough(pixelsPerDp(800, 360))
        screenshot("land-recurring-edit")
        tap("Zurück")
        waitFor("Neue wiederkehrende Buchung")
        tap("Zurück")
        runBlocking { settings.setSaveWithButton(true) }
        tap("Eintragen")
        waitFor("Speichern")
        assertKeysLargeEnough(pixelsPerDp(800, 360))
        screenshot("land-add-button")
    }

    @Test fun rightToLeftKeepsTheNumberPad() {
        val texts = textsIn("ar-EG")
        fun text(id: Int) = texts.getString(id)
        show(override = DeviceConfigurationOverride.Locales(LocaleList("ar-EG")), firstKey = "\u0661")
        assertTrue("1 stands left of 3", bounds("\u0661").left < bounds("\u0663").left)
        assertTrue("Categories run from right to left", bounds(text(R.string.category_groceries)).left > bounds(text(R.string.category_housing)).left)
        tour("rtl", "ar-EG")
    }

    /** The screens with the longest texts in every language, on a small phone. */
    private fun tour(name: String, language: String) {
        val texts = textsIn(language)
        fun text(id: Int) = texts.getString(id)
        // The menu is a window of its own, which the override does not always reach: then it speaks the language of the app.
        val own = InstrumentationRegistry.getInstrumentation().targetContext
        fun menu(item: Int) {
            tap(text(R.string.menu_more))
            val names = listOf(text(item), own.getString(item))
            rule.waitUntil("one of $names is shown", 20_000) { names.any(::isShown) }
            tap(names.first(::isShown))
        }
        val due = texts.getQuantityString(R.plurals.due_count, 2, 2)
        waitFor(due)
        screenshot("$name-add")
        tap(due)
        waitFor(text(R.string.due_title))
        screenshot("$name-due")
        tap(text(R.string.back))
        tap(text(R.string.tab_entries))
        waitFor("Wochenmarkt")
        screenshot("$name-entries")
        tap("Wochenmarkt")
        waitFor(text(R.string.edit_entry))
        screenshot("$name-edit")
        tap(text(R.string.back))
        tap(text(R.string.tab_overview))
        waitFor(text(R.string.previous_month))
        waitFor(text(R.string.category_housing))
        screenshot("$name-overview")
        menu(R.string.menu_budgets)
        waitFor(text(R.string.total_budget))
        screenshot("$name-budgets")
        tap(text(R.string.back))
        menu(R.string.menu_recurring)
        waitFor(text(R.string.new_recurring))
        screenshot("$name-recurring")
        tap(text(R.string.back))
        menu(R.string.menu_settings)
        waitFor(text(R.string.settings_saving))
        screenshot("$name-settings")
        rule.onNode(hasText(text(R.string.backup_restore))).performScrollTo()
        screenshot("$name-settings-end")
        tap(text(R.string.back))
        menu(R.string.info_page_title)
        waitFor(text(R.string.info_page_title))
        screenshot("$name-info")
    }

    /** One language per run, English without the argument: `-e lang pl`. */
    @Test fun everyLanguageFitsASmallPhone() {
        val language = InstrumentationRegistry.getArguments().getString("lang") ?: "en"
        val money = MoneyFormat("EUR", java.util.Locale.forLanguageTag(language))
        show(dark = false, override = DeviceConfigurationOverride.Locales(LocaleList(language)) then phone(360, 640), firstKey = money.digit(1))
        tour("lang-$language", language)
    }
}

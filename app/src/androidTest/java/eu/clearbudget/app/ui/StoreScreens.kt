package eu.clearbudget.app.ui

import android.graphics.Bitmap
import android.util.Base64
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.intl.LocaleList
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.R
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.core.Today
import eu.clearbudget.app.core.budgetMonthOf
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.RecurringDraft
import eu.clearbudget.app.ui.theme.ClearBudgetTheme
import java.io.File
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Draws the pictures for the store and the website with invented amounts; nothing is tested here. Only runs when
 * asked to: `-e store true -e lang pl -e sample <JSON of the names, in Base64>`. Writes files/store-<lang>-<name>.png.
 */
class StoreScreens : AppTest() {
    private val arguments = InstrumentationRegistry.getArguments()
    private val today = LocalDate.of(2026, 12, 22)

    @After fun realDateAgain() { Today.fixed = null }

    private suspend fun fill(sample: JSONObject) {
        val ids = repository.categories.first().associate { it.key to it.id }
        var n = 0L
        suspend fun entry(key: String, amount: Long, day: Int, note: String? = null, month: Int = 12) {
            val kind = if (key == "salary") Kind.INCOME else Kind.EXPENSE
            repository.add(Entry(kind = kind, amount = amount, categoryId = ids.getValue(key), date = LocalDate.of(2026, month, day), note = note?.let(sample::getString), createdAt = ++n))
        }
        // The same sums as in the example month on the website.
        entry("housing", 85_000, 1, "rent")
        entry("salary", 285_000, 1)
        entry("transport", 4_900, 1, "pass")
        entry("groceries", 6_780, 6)
        entry("subscriptions", 1_299, 10, "music")
        entry("groceries", 7_215, 14)
        entry("eating_out", 3_890, 17, "pizza")
        entry("leisure", 2_400, 20, "cinema")
        entry("groceries", 3_420, 21, "market")
        entry("groceries", 1_225, 22)
        entry("eating_out", 2_460, 22, "lunch")
        entry("housing", 85_000, 1, month = 11)
        entry("groceries", 23_110, 30, month = 11)
        val november = budgetMonthOf(LocalDate.of(2026, 11, 1), 1)
        repository.setBudget(null, 150_000, november)
        repository.setBudget(ids.getValue("groceries"), 25_000, november)
        repository.setBudget(ids.getValue("eating_out"), 8_000, november)
        repository.saveRecurring(0, RecurringDraft(sample.getString("electricity"), Kind.EXPENSE, 6_400, ids.getValue("housing"), Interval.MONTHLY, today.minusDays(1)), today)
        repository.saveRecurring(0, RecurringDraft(sample.getString("liability"), Kind.EXPENSE, 5_890, ids.getValue("insurance"), Interval.YEARLY, today), today)
    }

    @Test fun draw() {
        assumeTrue(arguments.getString("store") == "true")
        val lang = arguments.getString("lang")!!
        Today.fixed = today
        runBlocking { fill(JSONObject(String(Base64.decode(arguments.getString("sample"), Base64.DEFAULT)))) }
        val texts = textsIn(lang)
        val money = MoneyFormat("EUR", Locale.forLanguageTag(lang))
        var dark by mutableStateOf(false)
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                // Without the bars of the system, whatever the size of the screen.
                val size = with(LocalDensity.current) { Modifier.requiredSize(1080.toDp(), 2160.toDp()) }
                Box(Modifier.consumeWindowInsets(WindowInsets.safeDrawing).then(size).testTag(TAG)) {
                    DeviceConfigurationOverride(DeviceConfigurationOverride.Locales(LocaleList(lang))) {
                        ClearBudgetTheme(dark) { ClearBudgetApp() }
                    }
                }
            }
        }
        fun save(name: String) {
            rule.waitForIdle()
            val picture = rule.onNodeWithTag(TAG).captureToImage().asAndroidBitmap()
            check(picture.width == 1080 && picture.height == 2160) { "${picture.width} x ${picture.height}" }
            File(rule.activity.filesDir, "store-$lang-$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val due = texts.getQuantityString(R.plurals.due_count, 2, 2)
        waitFor(due)
        for (key in listOf(money.digit(1), money.digit(2), texts.getString(R.string.key_decimal), money.digit(5), money.digit(0))) tap(key)
        save("add")
        dark = true
        save("dark")
        dark = false
        tap(texts.getString(R.string.tab_overview))
        waitFor(texts.getString(R.string.previous_month))
        waitFor(texts.getString(R.string.category_housing))
        save("overview")
        tap(texts.getString(R.string.tab_entries))
        waitFor(texts.getString(R.string.today))
        save("entries")
        tap(texts.getString(R.string.tab_add))
        tap(due)
        waitFor(texts.getString(R.string.due_title))
        save("due")
    }

    private companion object { const val TAG = "store" }
}

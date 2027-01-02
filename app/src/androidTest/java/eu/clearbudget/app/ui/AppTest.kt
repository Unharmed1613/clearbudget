package eu.clearbudget.app.ui

import android.app.ActivityOptions
import android.app.LocaleManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.compose.setContent
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.Locales
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.AndroidComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.intl.LocaleList
import androidx.room.Room
import androidx.test.ext.junit.rules.ActivityScenarioRule
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.MainActivity
import eu.clearbudget.app.cloud.CloudBackup
import eu.clearbudget.app.cloud.FakeCloud
import eu.clearbudget.app.data.Appearance
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.GoogleBackup
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.Settings
import eu.clearbudget.app.data.defaultCurrencyCode
import eu.clearbudget.app.ui.theme.ClearBudgetTheme
import java.io.File
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain

/** The app in German, whatever the phone is set to. */
val germanPhone = DeviceConfigurationOverride.Locales(LocaleList("de-DE"))

/** Grants the notification permission, as if the user had allowed it (Android 13 and newer). */
fun allowNotifications() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val command = "pm grant ${instrumentation.targetContext.packageName} android.permission.POST_NOTIFICATIONS"
    // Reading to the end waits until it is done.
    ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand(command)).use { it.readBytes() }
}

const val LONG = 90_000L

/** Runs the real app on a database in memory, in German and with the euro. */
abstract class AppTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: BudgetDb
    protected lateinit var cloud: FakeCloud
        private set
    protected val repository get() = BudgetRepository(db)
    protected val settings = Settings(context)

    private var inGallery = false

    private val database = object : ExternalResource() {
        override fun before() {
            db = Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build()
            BudgetDb.instance = db
            ReceiptStore.testRoot = File(context.cacheDir, "app-test").apply { deleteRecursively(); mkdirs() }
            cloud = FakeCloud(context)
            CloudBackup.instance = cloud.cloud
            GoogleBackup.fileName = "google_backup_test"
            GoogleBackup(context).on = false
            Messages.clear()
            runBlocking {
                settings.setCurrency("EUR")
                settings.setSaveWithButton(false)
                settings.setAppearance(Appearance.SYSTEM)
                // Neither a notification nor the question for the permission gets in the way.
                settings.setDueReminders(false)
                inGallery = settings.receiptsInGallery.first()
                settings.setReceiptsInGallery(false)
            }
        }

        override fun after() {
            runBlocking {
                settings.setDueReminders(true)
                settings.setReceiptsInGallery(inGallery)
            }
            BudgetDb.instance = null
            CloudBackup.instance = null
            cloud.close()
            GoogleBackup.fileName = "google_backup"
            context.deleteSharedPreferences("google_backup_test")
            ReceiptStore.testRoot?.deleteRecursively()
            ReceiptStore.testRoot = null
            db.close()
        }
    }

    /** On a display of its own when `-e display` names one, so that other apps on the same emulator cannot cover it. */
    private val display = InstrumentationRegistry.getArguments().getString("display")?.toInt()

    protected val rule = AndroidComposeTestRule(
        ActivityScenarioRule(MainActivity::class.java, display?.let { ActivityOptions.makeBasic().setLaunchDisplayId(it).toBundle() }),
    ) { scenario -> lateinit var activity: MainActivity; scenario.scenario.onActivity { activity = it }; activity }

    @get:Rule val chain: RuleChain = RuleChain.outerRule(database).around(rule)

    /** Shows the app under [override], without touching any setting of the phone. [results] answer instead of other apps. */
    protected fun show(
        dark: Boolean = true,
        override: DeviceConfigurationOverride? = null,
        firstKey: String = "1",
        results: ActivityResultRegistry? = null,
    ) {
        rule.activity.runOnUiThread {
            rule.activity.setContent {
                val app: @Composable () -> Unit = { ClearBudgetTheme(dark) { ClearBudgetApp() } }
                val content: @Composable () -> Unit = if (results == null) app else {
                    {
                        val owner = remember { object : ActivityResultRegistryOwner { override val activityResultRegistry: ActivityResultRegistry = results } }
                        CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner, content = app)
                    }
                }
                if (override == null) content() else DeviceConfigurationOverride(override, content)
            }
        }
        waitFor(firstKey)
    }

    /** The currency of the phone's region, whatever language the app itself is set to. */
    protected fun currencyOfTheRegion(): String {
        val locales = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) context.getSystemService(LocaleManager::class.java).systemLocales
        else Resources.getSystem().configuration.locales
        return defaultCurrencyCode(locales[0])
    }

    /** Turning a password into a key is slow on purpose, and takes [LONG] on a busy computer. */
    protected fun waitFor(label: String, millis: Long = 20_000) = try {
        rule.waitUntil("\"$label\" is shown", millis) { isShown(label) }
    } catch (e: ComposeTimeoutException) {
        throw AssertionError("${e.message}, but only ${shownTexts()}", e)
    }

    private fun shownTexts() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) or SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription))
        .fetchSemanticsNodes().map { node -> node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: node.config.getOrNull(SemanticsProperties.ContentDescription) }

    protected fun waitGone(label: String) = rule.waitUntil("\"$label\" is gone", 20_000) { !isShown(label) }

    protected fun isShown(label: String): Boolean =
        rule.onAllNodes(hasText(label) or hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty()

    /** Taps what says [label]; of several the first, for example a row before the same name further down. */
    protected fun tap(label: String) {
        waitFor(label)
        rule.onAllNodes((hasText(label) or hasContentDescription(label)) and hasClickAction())
            .onFirst().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** Taps the last of several things that say [label], for example the button of a dialog. */
    protected fun tapLast(label: String) {
        rule.onAllNodes((hasText(label) or hasContentDescription(label)) and hasClickAction())
            .onLast().performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
    }

    /** The texts of the app in another language than that of the phone. */
    protected fun textsIn(language: String): Resources =
        context.createConfigurationContext(Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }).resources

    protected fun openMenu(item: String) {
        tap("Weitere Optionen")
        tap(item)
    }

    protected fun enterText(text: String) {
        rule.onNode(hasSetTextAction()).performTextInput(text)
        rule.waitForIdle()
    }

    /** Types an amount on the number pad; ',' is the decimal key. */
    protected fun type(amount: String) = amount.forEach { tap(if (it == ',') "Komma" else it.toString()) }

    /** Saves [amount] by tapping [category], exactly as the tile says it. */
    protected fun add(amount: String, category: String) {
        type(amount)
        tap("$amount\u00a0€ als $category speichern")
    }

    /** Found on the way by [screenshot], so that one run shows them all. */
    private val problems = mutableListOf<String>()

    @After fun everythingShownIsUsable() = assertEquals("", problems.joinToString("\n"))

    /** [covered]: something lies over the screen on purpose and goes away again, like the message after saving. */
    protected fun screenshot(name: String, covered: Boolean = false) {
        rule.waitForIdle()
        val dir = File(context.filesDir, "screens").apply { mkdirs() }
        // A dialog or a sheet is a window of its own, which captureToImage() misses: then the whole screen.
        val roots = rule.onAllNodes(isRoot())
        val nodes = roots.fetchSemanticsNodes()
        val image = if (nodes.size == 1) roots.onFirst().captureToImage().asAndroidBitmap()
        else if (display != null) {
            // takeScreenshot() only knows the main display: put the windows on top of each other here.
            val pictures = nodes.indices.map { roots[it].captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false) }
            Bitmap.createBitmap(pictures.maxOf { it.width }, pictures.maxOf { it.height }, Bitmap.Config.ARGB_8888).also { all ->
                val canvas = Canvas(all)
                pictures.forEachIndexed { i, picture -> nodes[i].positionOnScreen.let { canvas.drawBitmap(picture, it.x, it.y, null) } }
            }
        }
        else {
            // What was drawn last reaches the screen a few frames later.
            Thread.sleep(300)
            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        }
        File(dir, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!covered) problems += rule.usabilityProblems().map { "$name: $it" }
    }
}

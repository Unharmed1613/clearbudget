package eu.clearbudget.app.cloud

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.BackupSettings
import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.BackupSummary
import eu.clearbudget.app.data.BudgetDb
import eu.clearbudget.app.data.BudgetRepository
import eu.clearbudget.app.data.Entry
import eu.clearbudget.app.data.OpenedBackup
import eu.clearbudget.app.data.ReceiptStore
import eu.clearbudget.app.data.Settings
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CloudBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val fake = FakeCloud(context)
    private val cloud = fake.cloud
    private val dropbox = fake.dropbox
    private lateinit var db: BudgetDb
    private lateinit var before: BackupSettings
    private val repository get() = BudgetRepository(db)

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, BudgetDb::class.java).addCallback(BudgetDb.StarterSet).build()
        BudgetDb.instance = db
        ReceiptStore.testRoot = fake.folder
        before = Settings(context).forBackup()
        Settings(context).setCurrency("EUR")
    }

    @After
    fun tearDown() = runBlocking {
        Settings(context).restore(before)
        BudgetDb.instance = null
        ReceiptStore.testRoot = null
        db.close()
        fake.close()
    }

    private suspend fun add(amount: Long = 1_250) =
        repository.add(Entry(0, Kind.EXPENSE, amount, repository.categories.first().first().id, fake.now.toLocalDate(), null, null, 1))

    private fun answer(text: String) = Uri.parse("eu.test://oauth/$text")

    @Test
    fun signingInConnectsAndIsRemembered() = runBlocking {
        assertEquals(true, fake.connect("test-passwort"))
        assertEquals("test-passwort", cloud.link.value!!.password)
        assertEquals(1, fake.scheduled)
        // As after a restart of the app.
        assertEquals(cloud.link.value, LinkStore(fake.linkFile, KeystoreSealer).link.value)
        // On the disk it is encrypted.
        val stored = fake.linkFile.readBytes().decodeToString()
        assertFalse(stored.contains("DROPBOX") || stored.contains("test-passwort"))
    }

    @Test
    fun strangersAnswersCountForNothing() = runBlocking {
        val state = fake.beginSignIn()
        assertNull(cloud.finishSignIn(answer("dropbox?code=c&state=wrong")))
        assertNull(cloud.finishSignIn(answer("dropbox?code=c")))
        assertEquals(false, cloud.finishSignIn(answer("dropbox?error=access_denied&state=$state")))
        // Used up.
        assertNull(cloud.finishSignIn(answer("dropbox?code=c&state=$state")))
        assertNull(cloud.link.value)
    }

    @Test
    fun anEncryptedBackupIsSavedAndComesBack() = runBlocking {
        fake.connect("test-passwort")
        add()
        assertEquals(SaveResult.SAVED, cloud.save())
        assertEquals(setOf("clearbudget-2026-12-24-00aa.clearbudget"), dropbox.files.keys)
        assertEquals("CLRBUDG1", dropbox.files.values.single().copyOf(8).decodeToString())
        assertNotNull(cloud.link.value!!.savedAt)

        val file = cloud.fetch(cloud.backups()!!.single())!!
        val opened = backupOf(context).open(Uri.fromFile(file), cloud.link.value!!.password)
        assertEquals(OpenedBackup.Ready(BackupSummary(fake.now.toLocalDate(), 1, 0)), opened)
        backupOf(context).discard()
        // Nothing readable is left lying around.
        assertFalse(File(fake.folder, "upload").exists())
    }

    @Test
    fun withoutAChangeNothingIsSent() = runBlocking {
        fake.connect()
        add()
        cloud.save()
        fake.now = fake.now.plusDays(1)
        assertEquals(SaveResult.UNCHANGED, cloud.save())
        assertEquals(1, dropbox.uploads)
        add(99)
        assertEquals(SaveResult.SAVED, cloud.save())
        assertEquals(SaveResult.SAVED, cloud.save(always = true))
        assertEquals(3, dropbox.uploads)
    }

    @Test
    fun aBigBackupWaitsForWifiFromTheFirstOneOn() = runBlocking {
        fake.connect()
        val photo = "3f2504e0-4f89-41d3-9a0c-0305e82c3301.jpg"
        val receipts = File(fake.folder, "receipts").apply { mkdirs() }
        File(receipts, photo).writeBytes(Random(1).nextBytes(6 * 1024 * 1024))
        repository.add(Entry(0, Kind.EXPENSE, 1, repository.categories.first().first().id, fake.now.toLocalDate(), null, photo, 1))
        fake.metered = true
        val before = fake.scheduled
        assertEquals(SaveResult.LATER, cloud.save())
        assertEquals(0, dropbox.uploads)
        assertEquals(before + 1, fake.scheduled)
        assertTrue(scheduleFor(cloud.link.value!!, 0).onlyWifi)
        fake.metered = false
        assertEquals(SaveResult.SAVED, cloud.save())
    }

    @Test
    fun leavingTheAppDoesNotStopABackupOnItsWay() = runBlocking {
        fake.connect()
        add()
        val before = fake.scheduled
        var during = -1
        dropbox.onUpload = { cloud.changed(); during = fake.scheduled }
        assertEquals(SaveResult.SAVED, cloud.save())
        assertEquals(before, during)
        // Made up for afterwards.
        assertEquals(before + 1, fake.scheduled)
    }

    @Test
    fun anEmptyAppNeverReplacesABackup() = runBlocking {
        dropbox.files["clearbudget-2026-12-24-00aa.zip"] = "precious".toByteArray()
        fake.connect()
        assertEquals(SaveResult.EMPTY, cloud.save(always = true))
        assertEquals("precious", dropbox.files.values.single().decodeToString())
    }

    @Test
    fun threeDaysAreKeptAndOtherFilesLeftAlone() = runBlocking {
        val others = listOf("clearbudget-2020-01-01-ffff.zip", "notes.txt")
        others.forEach { dropbox.files[it] = ByteArray(1) }
        fake.connect()
        repeat(5) {
            add()
            assertEquals(SaveResult.SAVED, cloud.save())
            fake.now = fake.now.plusDays(1)
        }
        assertEquals((26..28).map { "clearbudget-2026-12-$it-00aa.zip" }.toSet() + others, dropbox.files.keys)
    }

    @Test
    fun aFailureIsShownUntilItWorksAgain() = runBlocking {
        fake.connect()
        add()
        cloud.save()
        val savedAt = cloud.link.value!!.savedAt
        dropbox.offline = true
        assertEquals(SaveResult.FAILED, cloud.save(always = true))
        assertEquals(CloudProblem.NO_ANSWER, cloud.link.value!!.problem)
        assertEquals(savedAt, cloud.link.value!!.savedAt)
        assertNull(cloud.backups())
        dropbox.offline = false
        // Even without another change.
        assertEquals(SaveResult.SAVED, cloud.save())
        assertNull(cloud.link.value!!.problem)
    }

    @Test
    fun aWithdrawnGrantAsksToSignInAgain() = runBlocking {
        fake.connect()
        add()
        dropbox.signedOut = true
        assertEquals(SaveResult.SIGN_IN_AGAIN, cloud.save())
        val count = fake.scheduled
        cloud.changed()
        assertEquals(count, fake.scheduled)
        dropbox.signedOut = false
        fake.connect()
        assertEquals(SaveResult.SAVED, cloud.save())
    }

    @Test
    fun disconnectingLeavesTheBackups() = runBlocking {
        fake.connect()
        add()
        cloud.save()
        cloud.disconnect()
        assertEquals(SaveResult.NOT_LINKED, cloud.save())
        cloud.changed()
        assertEquals(0, fake.scheduled)
        assertEquals(1, dropbox.files.size)
        assertNull(LinkStore(fake.linkFile, KeystoreSealer).link.value)
    }

    @Test
    fun theBrowserFindsTheWayBack() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("${context.packageName}://oauth/koofr?code=c")).addCategory(Intent.CATEGORY_BROWSABLE)
        val found = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(found.any { it.activityInfo.packageName == context.packageName })
    }
}

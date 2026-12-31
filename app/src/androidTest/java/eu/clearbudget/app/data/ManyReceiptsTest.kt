package eu.clearbudget.app.data

import android.net.Uri
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.clearbudget.app.core.Kind
import java.io.File
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random
import kotlin.system.measureTimeMillis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** A Backup of years, moved to a second phone. Uses folders and databases of its own. */
@RunWith(AndroidJUnit4::class)
class ManyReceiptsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val root = File(context.cacheDir, "many-receipts-test")

    private fun bytes(number: Int) = Random(number).nextBytes(300 * 1024)

    @Test fun fiveHundredReceiptsMoveToAnotherPhone() = runBlocking {
        assumeTrue("Needs 1 GB", context.cacheDir.usableSpace > 1L shl 30)
        val settings = Settings(context)
        val before = settings.forBackup()
        val names = List(500) { "${UUID(7, it.toLong())}.jpg" }
        val databases = listOf("many-receipts-old.db", "many-receipts-new.db")
        val opened = mutableListOf<BudgetDb>()
        root.deleteRecursively()
        fun phone(number: Int): Pair<BudgetDb, Backup> {
            ReceiptStore.testRoot = File(root, "phone$number").apply { mkdirs() }
            context.deleteDatabase(databases[number])
            val db = BudgetDb.create(context, databases[number]).also { opened += it }
            return db to Backup(context, db, settings, ReceiptStore(context, BudgetRepository(db)))
        }
        try {
            val file = Uri.fromFile(File(root, "backup"))
            val (old, writer) = phone(0)
            val category = BudgetRepository(old).categories.first().first { it.kind == Kind.EXPENSE }.id
            val receipts = File(ReceiptStore.testRoot, "receipts").apply { mkdirs() }
            names.forEachIndexed { number, name -> File(receipts, name).writeBytes(bytes(number)) }
            val today = LocalDate.now()
            old.dao().insertEntries(
                List(10_000) {
                    Entry(
                        kind = Kind.EXPENSE, amount = 100L + it, categoryId = category, date = today.minusDays(it / 5L),
                        receiptFile = names.getOrNull(it), createdAt = it.toLong(),
                    ).toEntity()
                },
            )
            val wanted = BackupSummary(today, 10_000, 500)
            val writing = measureTimeMillis { assertEquals(wanted, writer.write(file, "test-passwort", today)) }

            // Kept on request, so that it can be restored on another phone.
            if (InstrumentationRegistry.getArguments().getString("keep") == "true") {
                File(root, "backup").copyTo(File(context.cacheDir, "many-receipts.clearbudget"), overwrite = true)
            }

            val (new, reader) = phone(1)
            val opening = measureTimeMillis { assertEquals(OpenedBackup.Ready(wanted), reader.open(file, "test-passwort")) }
            val restoring = measureTimeMillis { reader.restore() }
            Log.i("ManyReceipts", "write $writing ms, open $opening ms, restore $restoring ms")

            assertEquals(old.dao().entries(), new.dao().entries())
            assertEquals(10_000, new.dao().entries().size)
            val restored = File(ReceiptStore.testRoot, "receipts")
            assertEquals(names.toSet(), restored.list().orEmpty().toSet())
            names.forEachIndexed { number, name -> assertArrayEquals(name, bytes(number), File(restored, name).readBytes()) }
        } finally {
            settings.restore(before)
            opened.forEach { it.close() }
            databases.forEach { context.deleteDatabase(it) }
            ReceiptStore.testRoot = null
            root.deleteRecursively()
        }
    }
}

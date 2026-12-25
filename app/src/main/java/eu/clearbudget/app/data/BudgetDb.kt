package eu.clearbudget.app.data

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.sqlite.db.SupportSQLiteDatabase
import eu.clearbudget.app.core.Interval
import eu.clearbudget.app.core.Kind
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** The one Account until several exist (ADR 0005). */
const val DEFAULT_ACCOUNT_ID = 1L

@Entity(tableName = "account")
data class AccountEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String?)

/** A category of the starter set has a [key] and no [name] until it is renamed. */
@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: Kind,
    val key: String?,
    val name: String?,
    val color: String,
    val symbol: String,
    val position: Int,
)

/** [amount] is in the smallest unit of the currency and never negative (ADR 0001). */
@Entity(
    tableName = "entry",
    foreignKeys = [
        ForeignKey(AccountEntity::class, ["id"], ["accountId"]),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"]),
    ],
    indices = [Index("accountId"), Index("categoryId"), Index("date")],
)
data class EntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = DEFAULT_ACCOUNT_ID,
    val kind: Kind,
    val amount: Long,
    val categoryId: Long,
    val date: LocalDate,
    val note: String?,
    val receiptFile: String?,
    val createdAt: Long,
)

@Entity(
    tableName = "recurring",
    foreignKeys = [
        ForeignKey(AccountEntity::class, ["id"], ["accountId"]),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"]),
    ],
    indices = [Index("accountId"), Index("categoryId")],
)
data class RecurringEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = DEFAULT_ACCOUNT_ID,
    val name: String,
    val kind: Kind,
    val amount: Long,
    val categoryId: Long,
    val interval: Interval,
    val anchor: LocalDate,
    val generatedThrough: LocalDate?,
)

@Entity(
    tableName = "due",
    foreignKeys = [
        ForeignKey(RecurringEntity::class, ["id"], ["recurringId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(AccountEntity::class, ["id"], ["accountId"]),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"]),
    ],
    indices = [Index("recurringId", "date", unique = true), Index("accountId"), Index("categoryId")],
)
data class DueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recurringId: Long?,
    val accountId: Long = DEFAULT_ACCOUNT_ID,
    val date: LocalDate,
    val name: String,
    val kind: Kind,
    val amount: Long,
    val categoryId: Long,
)

/** [categoryId] null = Total budget; [amount] null = no budget from [validFrom] on. */
@Entity(
    tableName = "budget",
    foreignKeys = [ForeignKey(CategoryEntity::class, ["id"], ["categoryId"])],
    indices = [Index("categoryId")],
)
data class BudgetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val categoryId: Long?,
    val amount: Long?,
    val validFrom: LocalDate,
)

/** Sum of the Entries of one category. */
data class CategorySum(val categoryId: Long, val kind: Kind, val amount: Long)

/** The days of the oldest and the newest Entry; both null without Entries. */
data class EntryDates(val oldest: LocalDate?, val newest: LocalDate?)

class Converters {
    @TypeConverter fun dateToString(date: LocalDate?): String? = date?.toString()
    @TypeConverter fun stringToDate(text: String?): LocalDate? = text?.let(LocalDate::parse)
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM category ORDER BY CASE kind WHEN 'EXPENSE' THEN 0 ELSE 1 END, position, id")
    fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM category WHERE id = :id") suspend fun category(id: Long): CategoryEntity?
    @Query("SELECT COUNT(*) FROM category WHERE kind = :kind") suspend fun categoryCount(kind: Kind): Int
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM category WHERE kind = :kind") suspend fun nextPosition(kind: Kind): Int
    @Insert suspend fun insertCategory(category: CategoryEntity): Long
    @Update suspend fun updateCategory(category: CategoryEntity)
    @Query("UPDATE category SET position = :position WHERE id = :id AND kind = :kind")
    suspend fun setPosition(kind: Kind, id: Long, position: Int)
    @Query("DELETE FROM category WHERE id = :id") suspend fun deleteCategory(id: Long)

    @Query("SELECT * FROM entry ORDER BY date DESC, createdAt DESC, id DESC") fun observeEntries(): Flow<List<EntryEntity>>
    @Query("SELECT * FROM entry WHERE categoryId = :categoryId AND date >= :from AND date < :until ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeEntriesOf(categoryId: Long, from: LocalDate, until: LocalDate): Flow<List<EntryEntity>>
    @Query("SELECT MIN(date) AS oldest, MAX(date) AS newest FROM entry") fun observeEntryDates(): Flow<EntryDates>
    @Query(
        "SELECT EXISTS(SELECT 1 FROM entry) OR EXISTS(SELECT 1 FROM budget WHERE amount IS NOT NULL) " +
            "OR EXISTS(SELECT 1 FROM recurring) OR EXISTS(SELECT 1 FROM due)",
    )
    fun observeHasAmounts(): Flow<Boolean>
    @Query("SELECT categoryId, kind, SUM(amount) AS amount FROM entry WHERE date >= :from AND date < :until GROUP BY categoryId, kind")
    fun observeSums(from: LocalDate, until: LocalDate): Flow<List<CategorySum>>
    @Query("SELECT COALESCE(SUM(amount), 0) FROM entry WHERE kind = 'EXPENSE' AND date >= :from AND date < :until")
    fun observeSpent(from: LocalDate, until: LocalDate): Flow<Long>
    @Query("SELECT * FROM entry WHERE id = :id") suspend fun entry(id: Long): EntryEntity?
    @Insert suspend fun insertEntry(entry: EntryEntity): Long
    @Insert suspend fun insertEntries(entries: List<EntryEntity>)
    @Query("SELECT DISTINCT receiptFile FROM entry WHERE receiptFile IS NOT NULL") suspend fun usedReceipts(): List<String>
    @Query("SELECT EXISTS(SELECT 1 FROM entry WHERE receiptFile = :name)") suspend fun isReceiptUsed(name: String): Boolean
    /** Returns how many rows were changed. */
    @Update suspend fun updateEntry(entry: EntryEntity): Int
    @Query("DELETE FROM entry WHERE id = :id") suspend fun deleteEntry(id: Long)

    @Insert suspend fun insertRecurring(recurring: RecurringEntity): Long
    @Update suspend fun updateRecurring(recurring: RecurringEntity)
    @Query("SELECT * FROM recurring") fun observeRecurring(): Flow<List<RecurringEntity>>
    @Query("SELECT * FROM recurring") suspend fun allRecurring(): List<RecurringEntity>
    @Query("SELECT * FROM recurring WHERE id = :id") suspend fun recurring(id: Long): RecurringEntity?
    /** Takes its Due entries along (foreign key). */
    @Query("DELETE FROM recurring WHERE id = :id") suspend fun deleteRecurring(id: Long)
    @Insert suspend fun insertDue(due: DueEntity): Long
    /** Leaves out dates of a Recurring entry that are open already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertNewDue(due: List<DueEntity>)
    @Query("SELECT * FROM due ORDER BY date, id") fun observeDue(): Flow<List<DueEntity>>
    @Query("SELECT * FROM due WHERE id = :id") suspend fun due(id: Long): DueEntity?
    @Query("SELECT * FROM due WHERE recurringId = :recurringId ORDER BY date, id") suspend fun dueOf(recurringId: Long): List<DueEntity>
    @Query("DELETE FROM due WHERE id = :id") suspend fun deleteDue(id: Long)
    @Insert suspend fun insertBudget(budget: BudgetEntity): Long
    @Query("SELECT * FROM budget") suspend fun budgets(): List<BudgetEntity>
    @Query("SELECT * FROM budget") fun observeBudgets(): Flow<List<BudgetEntity>>
    /** IS instead of =, because the Total budget has no category and "= NULL" never matches. */
    @Query("DELETE FROM budget WHERE categoryId IS :categoryId AND validFrom >= :from")
    suspend fun deleteBudgetsFrom(categoryId: Long?, from: LocalDate)

    // Everything, for a Backup.
    @Query("SELECT * FROM account ORDER BY id") suspend fun accounts(): List<AccountEntity>
    @Query("SELECT * FROM category ORDER BY id") suspend fun categories(): List<CategoryEntity>
    @Query("SELECT * FROM entry ORDER BY id") suspend fun entries(): List<EntryEntity>
    @Query("SELECT * FROM due ORDER BY id") suspend fun allDue(): List<DueEntity>
    @Insert suspend fun insertAccounts(accounts: List<AccountEntity>)
    @Insert suspend fun insertCategories(categories: List<CategoryEntity>)
    @Insert suspend fun insertAllRecurring(recurring: List<RecurringEntity>)
    @Insert suspend fun insertAllDue(due: List<DueEntity>)
    @Insert suspend fun insertBudgets(budgets: List<BudgetEntity>)
    @Query("DELETE FROM account") suspend fun clearAccounts()
    @Query("DELETE FROM category") suspend fun clearCategories()
    @Query("DELETE FROM entry") suspend fun clearEntries()
    @Query("DELETE FROM recurring") suspend fun clearRecurring()
    @Query("DELETE FROM due") suspend fun clearDue()
    @Query("DELETE FROM budget") suspend fun clearBudgets()

    @Query(
        "SELECT (SELECT COUNT(*) FROM entry WHERE categoryId = :id) + " +
            "(SELECT COUNT(*) FROM recurring WHERE categoryId = :id) + " +
            "(SELECT COUNT(*) FROM due WHERE categoryId = :id)",
    )
    suspend fun usageOf(id: Long): Int
    @Query("UPDATE entry SET categoryId = :to WHERE categoryId = :from") suspend fun moveEntries(from: Long, to: Long)
    @Query("UPDATE recurring SET categoryId = :to WHERE categoryId = :from") suspend fun moveRecurring(from: Long, to: Long)
    @Query("UPDATE due SET categoryId = :to WHERE categoryId = :from") suspend fun moveDue(from: Long, to: Long)
    @Query("DELETE FROM budget WHERE categoryId = :id") suspend fun deleteBudgetsOf(id: Long)
}

@Database(
    entities = [
        AccountEntity::class, CategoryEntity::class, EntryEntity::class,
        RecurringEntity::class, DueEntity::class, BudgetEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class BudgetDb : RoomDatabase() {
    abstract fun dao(): BudgetDao

    /** Fills a new database with the one Account and the starter categories. */
    object StarterSet : Callback() {
        private val expense = listOf(
            Triple("groceries", "green", "basket"),
            Triple("eating_out", "orange", "cutlery"),
            Triple("housing", "blue", "home"),
            Triple("transport", "teal", "bus"),
            Triple("shopping", "violet", "bag"),
            Triple("leisure", "pink", "ticket"),
            Triple("health", "red", "heart"),
            Triple("insurance", "indigo", "umbrella"),
            Triple("subscriptions", "ochre", "cycle"),
            Triple("expense_other", "grey", "dots"),
        )
        private val income = listOf(
            Triple("salary", "green", "banknote"),
            Triple("gift", "pink", "gift"),
            Triple("income_other", "grey", "dots"),
        )

        override fun onCreate(db: SupportSQLiteDatabase) {
            db.execSQL("INSERT INTO account (id, name) VALUES (?, NULL)", arrayOf<Any>(DEFAULT_ACCOUNT_ID))
            for ((kind, set) in listOf(Kind.EXPENSE to expense, Kind.INCOME to income)) {
                set.forEachIndexed { position, (key, color, symbol) ->
                    db.execSQL(
                        "INSERT INTO category (kind, `key`, color, symbol, position) VALUES (?, ?, ?, ?, ?)",
                        arrayOf<Any>(kind.name, key, color, symbol, position),
                    )
                }
            }
        }
    }

    companion object {
        /** Tests put a database in memory here, so they never touch the stored one. */
        @VisibleForTesting
        @Volatile internal var instance: BudgetDb? = null

        /** The one database of the process, so Room flows see every write. */
        fun shared(context: Context): BudgetDb =
            instance ?: synchronized(this) { instance ?: create(context, "budget.db").also { instance = it } }

        fun create(context: Context, name: String): BudgetDb =
            Room.databaseBuilder(context.applicationContext, BudgetDb::class.java, name).addCallback(StarterSet).build()
    }
}

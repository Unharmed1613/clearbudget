package eu.clearbudget.app.ui.categories

import eu.clearbudget.app.core.Kind
import eu.clearbudget.app.data.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CategoryRulesTest {
    private fun category(id: Long, kind: Kind = Kind.EXPENSE, key: String? = "groceries", name: String? = null) =
        Category(id, kind, key, name, "green", "basket", 0)

    @Test fun movedKeepsAllIds() {
        assertEquals(listOf(2L, 1L, 3L), moved(listOf(1, 2, 3), 1, 0))
        assertEquals(listOf(2L, 3L, 1L), moved(listOf(1, 2, 3), 0, 2))
    }

    @Test fun movingPastTheEndChangesNothing() {
        assertEquals(listOf(1L, 2L), moved(listOf(1, 2), 0, -1))
        assertEquals(listOf(1L, 2L), moved(listOf(1, 2), 1, 2))
    }

    @Test fun targetsAreSameKindWithoutSelf() {
        val all = listOf(category(1), category(2), category(3, Kind.INCOME))
        assertEquals(listOf(2L), deleteTargets(all, all[0]).map { it.id })
    }

    @Test fun renamingStandardCategoryDropsKey() {
        val renamed = renamed(category(1), "Groceries", " Food ")
        assertEquals("Food", renamed.name)
        assertNull(renamed.key)
    }

    @Test fun unchangedNameKeepsKey() = assertEquals(category(1), renamed(category(1), "Groceries", "Groceries "))

    @Test fun blankNameKeepsCategory() = assertEquals(category(1), renamed(category(1), "Groceries", "  "))
}

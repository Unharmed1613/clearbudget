package eu.clearbudget.app.ui.categories

import eu.clearbudget.app.data.Category

const val MAX_CATEGORY_NAME_LENGTH = 30

/** [ids] with the one at [from] moved to [to]; unchanged if either is outside the list. */
fun moved(ids: List<Long>, from: Int, to: Int): List<Long> =
    if (from !in ids.indices || to !in ids.indices) ids else ids.toMutableList().apply { add(to, removeAt(from)) }

/** Where the Entries of [category] can go when it is deleted. */
fun deleteTargets(all: List<Category>, category: Category): List<Category> =
    all.filter { it.kind == category.kind && it.id != category.id }

/**
 * [category] with the name [input]. A starter category gives up its key only when its name really
 * changes from [shownName]; until then it follows the language of the phone.
 */
fun renamed(category: Category, shownName: String, input: String): Category {
    val name = input.trim()
    return if (name.isEmpty() || name == shownName) category else category.copy(key = null, name = name)
}

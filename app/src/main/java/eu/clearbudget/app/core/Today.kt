package eu.clearbudget.app.core

import java.time.LocalDate

/** The date the screens work with. The pictures for the store set [fixed], so a month is always well filled. */
object Today {
    @Volatile var fixed: LocalDate? = null

    fun date(): LocalDate = fixed ?: LocalDate.now()
}

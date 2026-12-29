package moe.susil.sonora.ui.screens

import moe.susil.sonora.data.model.HomeLayout
import moe.susil.sonora.data.model.HomeSectionPref
import moe.susil.sonora.data.model.HomeShelf
import org.junit.Assert.*
import org.junit.Test

class HomeRowPlanTest {
    @Test fun duplicateLabelsCannotCreateDuplicateListKeys() {
        val first = HomeShelf("Mix", emptyList())
        val rows = listOf(first, HomeShelf(" mix ", emptyList()), HomeShelf("Recents", emptyList()))
        val plan = planHomeRows(rows, HomeLayout.Default, false, true, true)
        assertSame(first, plan.byKey[HomeLayout.shelfKey("mix")])
        assertEquals(4, plan.sections.size)
        assertEquals(HomeLayout.RECENTS, plan.sections.first().key)
    }

    @Test fun userCanHideRecentsWithoutLosingNewShelves() {
        val layout = HomeLayout(listOf(HomeSectionPref(HomeLayout.RECENTS, "Recents", visible = false)))
        val rows = listOf(HomeShelf("Recents", emptyList()), HomeShelf("New", emptyList()))
        val plan = planHomeRows(rows, layout, false, false, false)
        assertEquals(listOf("New"), plan.sections.map { it.title })
    }
}

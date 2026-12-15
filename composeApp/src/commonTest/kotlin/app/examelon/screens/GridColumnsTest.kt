package app.examelon.screens

import androidx.compose.ui.unit.dp
import app.examelon.ui.components.gridColumns
import kotlin.test.Test
import kotlin.test.assertEquals

class GridColumnsTest {
    private fun columns(width: Int, minCell: Int = 220, max: Int = 3) = gridColumns(width.dp, minCell.dp, 16.dp, max)

    @Test
    fun aNarrowCardGetsOneOrTwoColumnsNeverASliver() {
        // The level card of Home on an unfolded foldable is about 470dp wide: three columns made each skill name a thin strip.
        assertEquals(2, columns(466))
        assertEquals(1, columns(300))
        assertEquals(1, columns(0))
    }

    @Test
    fun aRoomyCardGetsUpToTheMaximum() {
        assertEquals(3, columns(700))
        assertEquals(3, columns(2000))
        assertEquals(2, columns(2000, max = 2))
    }
}

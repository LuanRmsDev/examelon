package app.examelon.ui.components

import androidx.compose.ui.unit.dp

/*
 * The page layout standard: every screen takes its widths, its breakpoints and its grid cells from here, never from a
 * number of its own. The rules are also in design-system/CLAUDE.md ("Page layout").
 *
 * Windows, by width (Android's window size classes, so phones, foldables, tablets and the browser behave alike):
 * - compact, below 600 dp: a phone, a foldable closed. Bottom bar, one column.
 * - medium, 600 to 839 dp: a foldable open in portrait, a small tablet. Bottom bar, one column.
 * - expanded, from [SidebarFrom]: a foldable open in landscape, a tablet in landscape, a computer. Left sidebar.
 *
 * Pages:
 * 1. A page has one frame (`ScreenScaffold` for a tab, [FeatureScaffold] for a full-screen feature), at most
 *    [PageWidth.Reading] or [PageWidth.Wide] wide, centered. Its header keeps that width for the whole flow.
 * 2. One column is the default: forms, introductions, settings, results, a question with nothing beside it. On a wide
 *    frame such a column is at most [PageWidth.Reading] wide and centered in the frame.
 * 3. Two columns only when the content has room ([TwoColumnsFrom] of the page's own width, not the window's) and the
 *    page has two kinds of content: material to read or look at (a passage, a picture, a prompt, a summary) beside
 *    what to do or the rest of the page. A clock, a progress bar or a line of instructions is not material.
 * 4. Lists of cards are a [Grid] with a [GridCell] size: as many columns as fit, never a fixed count by window.
 * 5. Below the breakpoint everything stacks in reading order: context first, then what to do.
 * 6. Small focused things (sign-in, an error, a dialog, a single button) are at most [PageWidth.Narrow], centered.
 */

/** From this window width the app shows the left sidebar instead of the bottom bar (Android's "expanded" class). */
val SidebarFrom = 840.dp

/** From this width of the page's content a page may be split into two columns (rule 3). */
val TwoColumnsFrom = 720.dp

/** The widths a page or a block may take. */
object PageWidth {
    /** Sign-in, an error, a dialog, a single button. Centered. */
    val Narrow = 420.dp

    /** One column of reading or answering: about 70 characters of body text. */
    val Reading = 560.dp

    /** A tab screen on a wide window, a two-column page, a grid of cards. */
    val Wide = 1040.dp
}

/** The smallest width of one card in a [Grid]; the grid fits as many as it can. */
object GridCell {
    /** A small figure, such as a level per skill. */
    val Stat = 220.dp

    /** An exam, a practice type. */
    val Card = 260.dp

    /** A card with a description and a button: an exercise set, a test. */
    val Wide = 300.dp

    /** A reviewed question with its answer and explanation (at most two per row). */
    val Review = 440.dp
}

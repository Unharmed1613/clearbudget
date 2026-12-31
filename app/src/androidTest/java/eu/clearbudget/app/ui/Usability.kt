package eu.clearbudget.app.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.unit.dp

/** What would stop someone with TalkBack or large fingers from using what is on screen now; empty if nothing. */
fun SemanticsNodeInteractionsProvider.usabilityProblems(): List<String> {
    val nodes = onAllNodes(hasClickAction()).fetchSemanticsNodes()
    val unnamed = nodes.filter { it.spoken().isBlank() }.map { "no label at ${it.boundsInRoot}" }
    // Compose stretches the touch area of anything small to 48 dp, so what is too close together overlaps.
    val crowded = nodes.withIndex().flatMap { (i, a) -> nodes.drop(i + 1).filter { b -> a.crowds(b) }.map { b -> "${a.spoken()} and ${b.spoken()} are too close" } }
    val covered = nodes.withIndex().flatMap { (i, a) -> nodes.drop(i + 1).filter { b -> a.coversPartOf(b) }.map { b -> "${a.spoken()} and ${b.spoken()} lie over each other" } }
    // What scrolls can be brought into view.
    val cutOff = nodes.filter { it.isCutOff() && !it.canBeScrolledTo() }.map { "${it.spoken()} is cut off" }
    // Per window: a dialog may repeat a button of the screen behind it.
    val alike = nodes.filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Button && it.spoken().isNotBlank() }
        .groupBy { node -> node.window() to node.spoken() }
        .filterValues { it.size > 1 }.keys.map { "${it.second} twice" }
    return unnamed + crowded + covered + cutOff + alike
}

private fun SemanticsNode.spoken(): String =
    config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        ?: (config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)).joinToString()

private fun SemanticsNode.window() = generateSequence(this) { it.parent }.last().id

private fun SemanticsNode.isInside(other: SemanticsNode) = generateSequence(this) { it.parent }.any { it.id == other.id }

private fun SemanticsNode.isCutOff() = boundsInRoot.width < size.width - 1 || boundsInRoot.height < size.height - 1

private fun SemanticsNode.canBeScrolledTo() = generateSequence(parent) { it.parent }.any {
    SemanticsProperties.VerticalScrollAxisRange in it.config || SemanticsProperties.HorizontalScrollAxisRange in it.config
}

/** Not if one holds the other completely, like what closes a sheet does with the sheet. */
private fun SemanticsNode.coversPartOf(other: SemanticsNode): Boolean {
    if (window() != other.window() || isInside(other) || other.isInside(this)) return false
    val both = boundsInRoot.intersect(other.boundsInRoot)
    // The parts of a segmented button share their border.
    val border = with(layoutInfo.density) { 2.dp.toPx() }
    return both.width > border && both.height > border && both != boundsInRoot && both != other.boundsInRoot
}

private fun SemanticsNode.crowds(other: SemanticsNode): Boolean {
    if (window() != other.window() || isInside(other) || other.isInside(this)) return false
    // At the edge of a list only a part is visible, and scrolling moves it away from its neighbour.
    if (isCutOff() || other.isCutOff()) return false
    // One lies on top of the other, like a sheet on what closes it.
    if (boundsInRoot.overlaps(other.boundsInRoot)) return false
    val both = touchBoundsInRoot.intersect(other.touchBoundsInRoot)
    val tolerance = with(layoutInfo.density) { 1.dp.toPx() }
    return both.width > tolerance && both.height > tolerance
}

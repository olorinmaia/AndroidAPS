package app.aaps.core.ui.compose

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateMeasurement
import androidx.compose.ui.unit.Constraints

/**
 * Personal build. For the value part of [ExpandableRowHeader].
 *
 * That header puts the plus and minus buttons beside the texts only when all texts fit there on one line. If they
 * do not fit, the buttons go under the texts. A part with this modifier takes the whole line, so it is always on a
 * line of its own, and it adds no width to that one line. Thus the buttons stay beside the texts.
 *
 * Use it for a line that is always there, such as "New IOB" of the bolus wizard. The row is then two lines high
 * all the time, and the buttons do not move.
 */
fun Modifier.onItsOwnLine(): Modifier = this then OneLineWidthElement(fillLine = true)

/**
 * Personal build. For the value part of [ExpandableRowHeader], see [onItsOwnLine] for the rule of that header.
 *
 * A part with this modifier keeps its own width, and adds no width to the one line of the header. It is on the
 * first line while it fits there. If it does not fit, only this part goes to the second line, and the buttons stay
 * beside the texts.
 *
 * Use it for a part that comes and goes, such as the alarm bell of carb time.
 */
fun Modifier.mayGoToTheNextLine(): Modifier = this then OneLineWidthElement(fillLine = false)

private data class OneLineWidthElement(val fillLine: Boolean) : ModifierNodeElement<OneLineWidthNode>() {

    override fun create() = OneLineWidthNode(fillLine)

    override fun update(node: OneLineWidthNode) {
        node.fillLine = fillLine
        node.invalidateMeasurement()
    }
}

private class OneLineWidthNode(var fillLine: Boolean) : Modifier.Node(), LayoutModifierNode {

    override fun MeasureScope.measure(measurable: Measurable, constraints: Constraints): MeasureResult {
        val placeable = measurable.measure(constraints)
        val width = if (fillLine && constraints.hasBoundedWidth) constraints.maxWidth else placeable.width
        return layout(width, placeable.height) { placeable.placeRelative(0, 0) }
    }

    // The header asks for the width of all parts on one line. This part does not count there.
    override fun IntrinsicMeasureScope.minIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = 0

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(measurable: IntrinsicMeasurable, height: Int) = 0
}

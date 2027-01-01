package io.github.jd2005l.budgetcopilot.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Line icons on a 24 grid, tinted where they are used. */
object Icons {
    private fun icon(name: String, vararg paths: String, width: Float = 2.2f) =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            for (p in paths) addPath(
                addPathNodes(p),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0z"
    private fun box(x: Float, y: Float, w: Float, h: Float, r: Float) =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    val settings = icon("settings", "M4 7h10M18 7h2M4 17h2M10 17h10", circle(16f, 7f, 2f), circle(8f, 17f, 2f), width = 2f)
    val check = icon("check", "M5 12.5l4.5 4.5L19 7.5", width = 3f)
    val phone = icon("phone", box(7f, 3f, 10f, 18f, 2.5f), "M11 17.5h2")
    val up = icon("up", "M12 19V5M6 11l6-6 6 6")
    val down = icon("down", "M12 5v14M6 13l6 6 6-6")
    val back = icon("back", "M19 12H5M11 6l-6 6 6 6")
    val close = icon("close", "M6 6l12 12M18 6L6 18")
    val next = icon("next", "M9 5l7 7-7 7")
    val home = icon("home", "M4 11l8-7 8 7v8a1 1 0 0 1-1 1h-4v-6h-6v6H5a1 1 0 0 1-1-1z")
    val bills = icon("bills", box(4f, 5f, 16f, 15f, 2.5f), "M4 10h16M9 3v4M15 3v4")
    val afford = icon("afford", "M4 5.5A1.5 1.5 0 0 1 5.5 4h6.4l8.1 8.1a1.5 1.5 0 0 1 0 2.1L14.2 20a1.5 1.5 0 0 1-2.1 0L4 11.9zM8.4 8.4h.01")
    val goals = icon("goals", circle(12f, 12f, 8f), circle(12f, 12f, 3.5f))
    val ask = icon("ask", "M5 6.5A2.5 2.5 0 0 1 7.5 4h9A2.5 2.5 0 0 1 19 6.5v7a2.5 2.5 0 0 1-2.5 2.5H11l-4.5 4V16A2.5 2.5 0 0 1 5 13.5z")
    val alert = icon("alert", "M12 4.5L21 19.5H3zM12 10.5v4M12 17h.01")
    val lock = icon("lock", box(5f, 10.5f, 14f, 10f, 2.5f), "M8 10.5V8a4 4 0 0 1 8 0v2.5M12 14.5v2")
    val bell = icon("bell", "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 20.5h4")
    val eye = icon("eye", "M2.5 12s3.5-6.5 9.5-6.5S21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z", circle(12f, 12f, 2.8f))
}

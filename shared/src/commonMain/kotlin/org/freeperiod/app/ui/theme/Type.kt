package org.freeperiod.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.freeperiod.shared.resources.*
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.FontResource

@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
@Composable
private fun variableFamily(resource: FontResource, display: Boolean) = FontFamily(
    listOf(400, 500, 600, 700).map { weight ->
        Font(resource, weight = FontWeight(weight), variationSettings = FontVariation.Settings(
            *if (display) arrayOf(FontVariation.weight(weight), FontVariation.Setting("opsz", 24f), FontVariation.Setting("wdth", 100f))
            else arrayOf(FontVariation.weight(weight), FontVariation.Setting("opsz", 14f))))
    }
)

val Bricolage: FontFamily @Composable get() = variableFamily(Res.font.bricolage_grotesque, true)
val DmSans: FontFamily @Composable get() = variableFamily(Res.font.dm_sans, false)
private fun heading(family: FontFamily, size: Int, height: Int, weight: FontWeight = FontWeight.SemiBold) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = height.sp, letterSpacing = (-0.4).sp,
        hyphens = Hyphens.Auto, lineBreak = LineBreak.Heading)
private fun body(family: FontFamily, size: Int, height: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = height.sp,
        hyphens = Hyphens.Auto, lineBreak = LineBreak.Paragraph)

/** Fonts are Compose resources, so the typography is built in composition. */
@Composable
fun fpTypography(): Typography {
    val h = Bricolage
    val b = DmSans
    return remember(h, b) {
        Typography(
            displayLarge = heading(h, 72, 76), displayMedium = heading(h, 40, 46), displaySmall = heading(h, 38, 44),
            headlineLarge = heading(h, 34, 40), headlineMedium = heading(h, 30, 36), headlineSmall = heading(h, 25, 32),
            // Readability first: body text 16–17 sp, nothing below 13 sp.
            titleLarge = heading(h, 22, 28), titleMedium = heading(h, 18, 24), titleSmall = heading(h, 16, 22),
            bodyLarge = body(b, 17, 24), bodyMedium = body(b, 16, 23), bodySmall = body(b, 14, 20),
            labelLarge = body(b, 16, 22, FontWeight.Medium), labelMedium = body(b, 14, 20, FontWeight.Medium),
            labelSmall = body(b, 13, 18, FontWeight.Medium),
        )
    }
}

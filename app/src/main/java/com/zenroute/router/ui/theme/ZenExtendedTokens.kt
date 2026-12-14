package com.zenroute.router.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Additive semantic color, typography, and vector icon tokens that unify ChatScreen,
 * MarkdownRenderer, ModelPickerDialog, and ProcessTextActivity with ZenRoute's
 * AMOLED + Liquid Glass visual system without modifying existing core theme files.
 */
object ZenExtendedColors {
    // Dedicated Favorites accent (cleanly separated from AccentAmber warnings/cooldowns)
    val FavoriteGold = Color(0xFFF5C451)
    val FavoriteGoldContainer = Color(0x26F5C451)
    val AccentBlueContainer = Color(0x247EB6FF)

    // Unified tonal dark surfaces for chat, code blocks, quotes, and tables
    val SurfaceUserBubble = Color(0xFF171B24)
    val SurfaceComposer = Color(0xFF131720)
    val SurfaceCodeBlock = Color(0xFF191E29)
    val SurfaceTableCanvas = Color(0xFF0D1017)
    val SurfaceTableHeader = Color(0xFF171C26)
    val SurfaceTableStripe = Color(0xFF11151E)
    val SurfaceQuote = Color(0xFF10141C)
    val SurfaceScrollFab = Color(0xEB1A1F2B)
    val SurfaceDisabledButton = Color(0xFF222632)

    // Reading foregrounds & subtle grid dividers
    val TextReadingPrimary = Color(0xFFECEFF6)
    val TextReadingItalic = Color(0xFFE2E6F0)
    val TableDividerVertical = Color(0x14FFFFFF)
}

object ZenExtendedType {
    val ChatBody = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.5.sp,
        lineHeight = 24.sp,
        color = ZenExtendedColors.TextReadingPrimary
    )

    val ChatUserBody = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = ZenColors.TextPrimary
    )

    val TableHeader = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.5.sp,
        lineHeight = 19.sp,
        color = ZenColors.TextPrimary
    )

    val TableCell = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.5.sp,
        color = ZenColors.TextSecondary
    )

    val ComposerInput = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = ZenColors.TextPrimary
    )

    val ComposerPlaceholder = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp,
        color = ZenColors.TextTertiary
    )
}

object ZenExtendedIcons {

    val Send: ImageVector by lazy {
        ImageVector.Builder(
            name = "ZenSend",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 19f)
                lineTo(12f, 5f)
                moveTo(6f, 11f)
                lineTo(12f, 5f)
                lineTo(18f, 11f)
            }
        }.build()
    }

    val Download: ImageVector by lazy {
        ImageVector.Builder(
            name = "ZenDownload",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                lineTo(12f, 15f)
                moveTo(7.5f, 10.5f)
                lineTo(12f, 15f)
                lineTo(16.5f, 10.5f)
                moveTo(5f, 19f)
                lineTo(19f, 19f)
            }
        }.build()
    }

    val Share: ImageVector by lazy {
        ImageVector.Builder(
            name = "ZenShare",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16f, 6f)
                lineTo(8f, 12f)
                lineTo(16f, 18f)
            }
            path(fill = SolidColor(Color.White)) {
                moveTo(18f, 4f)
                arcTo(2.5f, 2.5f, 0f, true, true, 17.99f, 4f)
                close()
                moveTo(6f, 10f)
                arcTo(2.5f, 2.5f, 0f, true, true, 5.99f, 10f)
                close()
                moveTo(18f, 16f)
                arcTo(2.5f, 2.5f, 0f, true, true, 17.99f, 16f)
                close()
            }
        }.build()
    }

    val Trash: ImageVector by lazy {
        ImageVector.Builder(
            name = "ZenTrash",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f)
                lineTo(20f, 7f)
                moveTo(9f, 4f)
                lineTo(15f, 4f)
                moveTo(6.5f, 7f)
                lineTo(7.5f, 19.5f)
                lineTo(16.5f, 19.5f)
                lineTo(17.5f, 7f)
                moveTo(10f, 11f)
                lineTo(10f, 16f)
                moveTo(14f, 11f)
                lineTo(14f, 16f)
            }
        }.build()
    }

    val ArrowBack: ImageVector by lazy {
        ImageVector.Builder(
            name = "ZenArrowBack",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(19f, 12f)
                lineTo(5f, 12f)
                moveTo(11f, 6f)
                lineTo(5f, 12f)
                lineTo(11f, 18f)
            }
        }.build()
    }

    val Replace: ImageVector by lazy {
        ImageVector.Builder(
            name = "ZenReplace",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 17f)
                lineTo(15f, 6f)
                lineTo(18f, 9f)
                lineTo(7f, 20f)
                lineTo(4f, 20f)
                close()
                moveTo(13f, 8f)
                lineTo(16f, 11f)
                moveTo(14f, 20f)
                lineTo(20f, 20f)
            }
        }.build()
    }

    val FileCode: ImageVector by lazy {
        ImageVector.Builder(
            name = "ZenFileCode",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 3f)
                lineTo(14f, 3f)
                lineTo(19f, 8f)
                lineTo(19f, 21f)
                lineTo(6f, 21f)
                close()
                moveTo(14f, 3f)
                lineTo(14f, 8f)
                lineTo(19f, 8f)
                moveTo(10f, 13f)
                lineTo(8.5f, 14.5f)
                lineTo(10f, 16f)
                moveTo(14f, 13f)
                lineTo(15.5f, 14.5f)
                lineTo(14f, 16f)
            }
        }.build()
    }
}

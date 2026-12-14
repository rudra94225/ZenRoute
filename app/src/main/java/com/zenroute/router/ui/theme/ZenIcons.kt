package com.zenroute.router.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object ZenIcons {

    private fun strokeIcon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector {
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply(block).build()
    }

    val Pulse: ImageVector by lazy {
        strokeIcon("Pulse") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3f, 12f)
                lineTo(7.5f, 12f)
                lineTo(10f, 5.5f)
                lineTo(14f, 18.5f)
                lineTo(16.5f, 12f)
                lineTo(21f, 12f)
            }
        }
    }

    val Key: ImageVector by lazy {
        strokeIcon("Key") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(15f, 9f)
                arcToRelative(4f, 4f, 0f, true, false, -8f, 0f)
                arcToRelative(4f, 4f, 0f, true, false, 8f, 0f)
                moveTo(11f, 13f)
                lineTo(11f, 20f)
                moveTo(11f, 17f)
                lineTo(14.5f, 17f)
                moveTo(11f, 20f)
                lineTo(13.5f, 20f)
            }
        }
    }

    val Chat: ImageVector by lazy {
        strokeIcon("Chat") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 18.5f)
                lineTo(4f, 21f)
                lineTo(7.5f, 19.5f)
                lineTo(18f, 19.5f)
                arcToRelative(2.5f, 2.5f, 0f, false, false, 2.5f, -2.5f)
                lineTo(20.5f, 7f)
                arcToRelative(2.5f, 2.5f, 0f, false, false, -2.5f, -2.5f)
                lineTo(6f, 4.5f)
                arcToRelative(2.5f, 2.5f, 0f, false, false, -2.5f, 2.5f)
                lineTo(3.5f, 16f)
                arcToRelative(2.5f, 2.5f, 0f, false, false, 1.5f, 2.5f)
            }
        }
    }

    val Link: ImageVector by lazy {
        strokeIcon("Link") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(10f, 14f)
                lineTo(14f, 10f)
                moveTo(12.5f, 7f)
                lineTo(14.5f, 5f)
                arcToRelative(3.5f, 3.5f, 0f, false, true, 5f, 5f)
                lineTo(17.5f, 12f)
                moveTo(11.5f, 17f)
                lineTo(9.5f, 19f)
                arcToRelative(3.5f, 3.5f, 0f, false, true, -5f, -5f)
                lineTo(6.5f, 12f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        strokeIcon("Shield") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(19.5f, 6.2f)
                lineTo(19.5f, 11.8f)
                curveTo(19.5f, 16.5f, 16.3f, 19.7f, 12f, 21f)
                curveTo(7.7f, 19.7f, 4.5f, 16.5f, 4.5f, 11.8f)
                lineTo(4.5f, 6.2f)
                close()
            }
        }
    }

    val Bell: ImageVector by lazy {
        strokeIcon("Bell") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(18f, 15.5f)
                lineTo(18f, 10f)
                arcToRelative(6f, 6f, 0f, true, false, -12f, 0f)
                lineTo(6f, 15.5f)
                lineTo(4f, 17.5f)
                lineTo(20f, 17.5f)
                close()
                moveTo(10f, 20f)
                arcToRelative(2.2f, 2.2f, 0f, false, false, 4f, 0f)
            }
        }
    }

    val BatteryBolt: ImageVector by lazy {
        strokeIcon("BatteryBolt") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(13f, 3f)
                lineTo(6f, 13.5f)
                lineTo(12f, 13.5f)
                lineTo(11f, 21f)
                lineTo(18f, 10.5f)
                lineTo(12f, 10.5f)
                close()
            }
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.4f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(5f, 12.5f)
                lineTo(9.5f, 17f)
                lineTo(19f, 7.5f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        strokeIcon("Copy") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 9f)
                lineTo(19f, 9f)
                lineTo(19f, 19f)
                lineTo(9f, 19f)
                close()
                moveTo(5f, 15f)
                lineTo(5f, 5f)
                lineTo(15f, 5f)
            }
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(5f, 12f)
                lineTo(19f, 12f)
            }
        }
    }

    val Send: ImageVector by lazy {
        strokeIcon("Send") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 12f)
                lineTo(20f, 4.5f)
                lineTo(16f, 20f)
                lineTo(11.5f, 14f)
                close()
            }
        }
    }

    val Stop: ImageVector by lazy {
        strokeIcon("Stop") {
            path(fill = SolidColor(Color.White)) {
                moveTo(7.5f, 7.5f)
                lineTo(16.5f, 7.5f)
                lineTo(16.5f, 16.5f)
                lineTo(7.5f, 16.5f)
                close()
            }
        }
    }

    val Block: ImageVector by lazy {
        strokeIcon("Block") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20.5f, 12f)
                arcToRelative(8.5f, 8.5f, 0f, true, false, -17f, 0f)
                arcToRelative(8.5f, 8.5f, 0f, true, false, 17f, 0f)
                moveTo(6.2f, 6.2f)
                lineTo(17.8f, 17.8f)
            }
        }
    }

    val History: ImageVector by lazy {
        strokeIcon("History") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 7f)
                lineTo(12f, 12f)
                lineTo(15.5f, 14f)
                moveTo(4f, 12f)
                arcToRelative(8f, 8f, 0f, true, true, 2.3f, 5.7f)
                moveTo(4f, 7.5f)
                lineTo(4f, 12f)
                lineTo(8.5f, 12f)
            }
        }
    }

    val Attach: ImageVector by lazy {
        strokeIcon("Attach") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16.5f, 7.5f)
                lineTo(9.2f, 14.8f)
                arcToRelative(2.2f, 2.2f, 0f, false, false, 3.1f, 3.1f)
                lineTo(19f, 11.2f)
                arcToRelative(4.2f, 4.2f, 0f, false, false, -5.9f, -5.9f)
                lineTo(6.3f, 12.1f)
                arcToRelative(6f, 6f, 0f, false, false, 8.5f, 8.5f)
                lineTo(20f, 15.4f)
            }
        }
    }

    val Download: ImageVector by lazy {
        strokeIcon("Download") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 4f)
                lineTo(12f, 15f)
                moveTo(7.5f, 10.8f)
                lineTo(12f, 15.3f)
                lineTo(16.5f, 10.8f)
                moveTo(5f, 19.5f)
                lineTo(19f, 19.5f)
            }
        }
    }

    val Share: ImageVector by lazy {
        strokeIcon("Share") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 15f)
                lineTo(12f, 4f)
                moveTo(8f, 8f)
                lineTo(12f, 4f)
                lineTo(16f, 8f)
                moveTo(5f, 14f)
                lineTo(5f, 19f)
                lineTo(19f, 19f)
                lineTo(19f, 14f)
            }
        }
    }

    val Trash: ImageVector by lazy {
        strokeIcon("Trash") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(4f, 7f)
                lineTo(20f, 7f)
                moveTo(9.5f, 4f)
                lineTo(14.5f, 4f)
                moveTo(6.5f, 7f)
                lineTo(7.5f, 19.5f)
                lineTo(16.5f, 19.5f)
                lineTo(17.5f, 7f)
            }
        }
    }

    val Spark: ImageVector by lazy {
        strokeIcon("Spark") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3f)
                lineTo(14.2f, 9.8f)
                lineTo(21f, 12f)
                lineTo(14.2f, 14.2f)
                lineTo(12f, 21f)
                lineTo(9.8f, 14.2f)
                lineTo(3f, 12f)
                lineTo(9.8f, 9.8f)
                close()
            }
        }
    }

    val StarOutline: ImageVector by lazy {
        strokeIcon("StarOutline") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.2f)
                lineTo(14.7f, 8.7f)
                lineTo(20.8f, 9.6f)
                lineTo(16.4f, 13.9f)
                lineTo(17.4f, 20f)
                lineTo(12f, 17.1f)
                lineTo(6.6f, 20f)
                lineTo(7.6f, 13.9f)
                lineTo(3.2f, 9.6f)
                lineTo(9.3f, 8.7f)
                close()
            }
        }
    }

    val StarFilled: ImageVector by lazy {
        strokeIcon("StarFilled") {
            path(fill = SolidColor(Color.White)) {
                moveTo(12f, 3.2f)
                lineTo(14.7f, 8.7f)
                lineTo(20.8f, 9.6f)
                lineTo(16.4f, 13.9f)
                lineTo(17.4f, 20f)
                lineTo(12f, 17.1f)
                lineTo(6.6f, 20f)
                lineTo(7.6f, 13.9f)
                lineTo(3.2f, 9.6f)
                lineTo(9.3f, 8.7f)
                close()
            }
        }
    }

    val Refresh: ImageVector by lazy {
        strokeIcon("Refresh") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(20f, 12f)
                arcToRelative(8f, 8f, 0f, true, true, -2.3f, -5.7f)
                moveTo(20f, 4f)
                lineTo(20f, 9.5f)
                lineTo(14.5f, 9.5f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(6f, 9f)
                lineTo(12f, 15f)
                lineTo(18f, 9f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(9f, 6f)
                lineTo(15f, 12f)
                lineTo(9f, 18f)
            }
        }
    }

    val ArrowDown: ImageVector by lazy {
        strokeIcon("ArrowDown") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 5f)
                lineTo(12f, 19f)
                moveTo(6.5f, 13.5f)
                lineTo(12f, 19f)
                lineTo(17.5f, 13.5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(6.5f, 6.5f)
                lineTo(17.5f, 17.5f)
                moveTo(17.5f, 6.5f)
                lineTo(6.5f, 17.5f)
            }
        }
    }

    val Compass: ImageVector by lazy {
        strokeIcon("Compass") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(21f, 12f)
                arcToRelative(9f, 9f, 0f, true, false, -18f, 0f)
                arcToRelative(9f, 9f, 0f, true, false, 18f, 0f)
                moveTo(15.2f, 8.8f)
                lineTo(13.4f, 13.4f)
                lineTo(8.8f, 15.2f)
                lineTo(10.6f, 10.6f)
                close()
            }
        }
    }

    val Power: ImageVector by lazy {
        strokeIcon("Power") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                lineTo(12f, 11.5f)
                moveTo(16.8f, 6.6f)
                arcToRelative(7.2f, 7.2f, 0f, true, true, -9.6f, 0f)
            }
        }
    }

    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(17.5f, 11f)
                arcToRelative(6.5f, 6.5f, 0f, true, false, -13f, 0f)
                arcToRelative(6.5f, 6.5f, 0f, true, false, 13f, 0f)
                moveTo(16f, 16f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    val Eye: ImageVector by lazy {
        strokeIcon("Eye") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2.5f, 12f)
                curveTo(5f, 7.5f, 8.3f, 5.5f, 12f, 5.5f)
                curveTo(15.7f, 5.5f, 19f, 7.5f, 21.5f, 12f)
                curveTo(19f, 16.5f, 15.7f, 18.5f, 12f, 18.5f)
                curveTo(8.3f, 18.5f, 5f, 16.5f, 2.5f, 12f)
                close()
                moveTo(14.5f, 12f)
                arcToRelative(2.5f, 2.5f, 0f, true, false, -5f, 0f)
                arcToRelative(2.5f, 2.5f, 0f, true, false, 5f, 0f)
            }
        }
    }

    val EyeOff: ImageVector by lazy {
        strokeIcon("EyeOff") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 3.5f)
                lineTo(20.5f, 20.5f)
                moveTo(9.5f, 5.9f)
                curveTo(10.3f, 5.6f, 11.1f, 5.5f, 12f, 5.5f)
                curveTo(15.7f, 5.5f, 19f, 7.5f, 21.5f, 12f)
                curveTo(20.5f, 13.8f, 19.2f, 15.3f, 17.7f, 16.3f)
                moveTo(6.3f, 7.7f)
                curveTo(4.8f, 8.7f, 3.5f, 10.2f, 2.5f, 12f)
                curveTo(5f, 16.5f, 8.3f, 18.5f, 12f, 18.5f)
                curveTo(13.2f, 18.5f, 14.3f, 18.3f, 15.4f, 17.8f)
            }
        }
    }

    val InstallPackage: ImageVector by lazy {
        strokeIcon("InstallPackage") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.5f)
                lineTo(19.5f, 7.5f)
                lineTo(19.5f, 16.5f)
                lineTo(12f, 20.5f)
                lineTo(4.5f, 16.5f)
                lineTo(4.5f, 7.5f)
                close()
                moveTo(12f, 9f)
                lineTo(12f, 15f)
                moveTo(9.5f, 12.8f)
                lineTo(12f, 15.3f)
                lineTo(14.5f, 12.8f)
            }
        }
    }

    val ArrowUpRight: ImageVector by lazy {
        strokeIcon("ArrowUpRight") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7f, 17f)
                lineTo(17f, 7f)
                moveTo(9f, 7f)
                lineTo(17f, 7f)
                lineTo(17f, 15f)
            }
        }
    }

    val Wifi: ImageVector by lazy {
        strokeIcon("Wifi") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(3.5f, 9.5f)
                curveTo(8.2f, 5.2f, 15.8f, 5.2f, 20.5f, 9.5f)
                moveTo(6.8f, 13f)
                curveTo(9.7f, 10.3f, 14.3f, 10.3f, 17.2f, 13f)
                moveTo(10.1f, 16.4f)
                curveTo(11.2f, 15.4f, 12.8f, 15.4f, 13.9f, 16.4f)
                moveTo(12f, 19.3f)
                lineTo(12.01f, 19.3f)
            }
        }
    }
    val Edit: ImageVector by lazy {
        strokeIcon("Edit") {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(16.5f, 4.5f)
                lineTo(19.5f, 7.5f)
                lineTo(8.5f, 18.5f)
                lineTo(4.5f, 19.5f)
                lineTo(5.5f, 15.5f)
                close()
                moveTo(14f, 7f)
                lineTo(17f, 10f)
            }
        }
    }
}

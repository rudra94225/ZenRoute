package com.zenroute.router.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.zenroute.router.ui.theme.ConcentricTokens

@Composable
fun QrCodeCanvas(
    payload: String,
    size: Dp = 188.dp,
    modifier: Modifier = Modifier
) {
    val matrix = remember(payload) {
        runCatching {
            val hints = mapOf(EncodeHintType.MARGIN to 1)
            QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 0, 0, hints)
        }.getOrNull()
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ConcentricTokens.InnerCardRadius + 4.dp))
            .background(Color.White)
            .padding(12.dp)
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val bitMatrix = matrix ?: return@Canvas
            val cols = bitMatrix.width
            val rows = bitMatrix.height
            if (cols == 0 || rows == 0) return@Canvas

            val cellW = this.size.width / cols
            val cellH = this.size.height / rows
            val radius = CornerRadius(cellW * 0.28f, cellH * 0.28f)

            for (y in 0 until rows) {
                for (x in 0 until cols) {
                    if (bitMatrix.get(x, y)) {
                        drawRoundRect(
                            color = Color(0xFF0A0B0E),
                            topLeft = Offset(x * cellW, y * cellH),
                            size = Size(cellW * 0.92f, cellH * 0.92f),
                            cornerRadius = radius
                        )
                    }
                }
            }
        }
    }
}

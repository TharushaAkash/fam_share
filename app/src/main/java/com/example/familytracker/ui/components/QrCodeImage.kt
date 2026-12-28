package com.example.familytracker.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

@Composable
fun QrCodeImage(
    payload: String,
    modifier: Modifier = Modifier,
    size: Dp = 212.dp,
    moduleColor: Color = Color(0xFF0F172A),
    contentDescriptionText: String = "Family invite QR code"
) {
    val matrix = remember(payload) {
        runCatching {
            val hints = mapOf(
                EncodeHintType.MARGIN to 1,
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M
            )
            QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, 33, 33, hints)
        }.getOrNull()
    }

    val cardShape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(cardShape)
            .background(Color.White)
            .border(1.5.dp, Color(0xFFE2E8F0), cardShape)
            .padding(16.dp)
            .semantics { contentDescription = contentDescriptionText },
        contentAlignment = Alignment.Center
    ) {
        if (matrix != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cols = matrix.width
                val rows = matrix.height
                val cellWidth = this.size.width / cols
                val cellHeight = this.size.height / rows
                val cellSize = minOf(cellWidth, cellHeight)
                val offsetX = (this.size.width - cellSize * cols) / 2f
                val offsetY = (this.size.height - cellSize * rows) / 2f
                val radius = cellSize * 0.28f

                for (y in 0 until rows) {
                    for (x in 0 until cols) {
                        if (matrix.get(x, y)) {
                            drawRoundRect(
                                color = moduleColor,
                                topLeft = Offset(offsetX + x * cellSize, offsetY + y * cellSize),
                                size = Size(cellSize * 0.94f, cellSize * 0.94f),
                                cornerRadius = CornerRadius(radius, radius)
                            )
                        }
                    }
                }
            }
        }
    }
}

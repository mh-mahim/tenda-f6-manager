package com.tendaf6.manager.engine

import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter

object QrCodeGenerator {

    fun buildWifiPayload(ssid: String, password: String, securityMode: String, hidden: Boolean = false): String {
        fun esc(s: String): String = s
            .replace("\\", "\\\\")
            .replace(";", "\\;")
            .replace(",", "\\,")
            .replace(":", "\\:")
        val auth = if (securityMode.equals("none", ignoreCase = true) || password.isEmpty()) "nopass" else "WPA"
        return buildString {
            append("WIFI:T:$auth;S:${esc(ssid)};")
            if (auth != "nopass") append("P:${esc(password)};")
            if (hidden) append("H:true;")
            append(";")
        }
    }

    fun generateBitmap(content: String, sizePx: Int = 512): Bitmap {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
            }
        }
        return bmp
    }
}

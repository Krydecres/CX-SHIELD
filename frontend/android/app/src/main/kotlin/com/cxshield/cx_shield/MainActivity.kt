package com.cxshield.cx_shield

import android.app.NotificationChannel
import android.app.NotificationManager
import android.media.AudioAttributes
import android.os.Build
import android.os.Bundle
import io.flutter.embedding.android.FlutterActivity

/**
 * E35.2 / X6-01 — tạo kênh thông báo trước khi FCM gửi tới.
 *
 * Ca khẩn đi kênh `cx_urgent`: mức ưu tiên cao, có âm thanh và rung, nên hiện
 * ngay cả khi máy đang ở chế độ yên tĩnh. Ca thường đi kênh `cx_default`.
 * Không có hai kênh này, Android rơi về kênh mặc định và mất phần "rung chuông
 * riêng cho ca khẩn".
 */
class MainActivity : FlutterActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return

        val urgent = NotificationChannel(
            URGENT_CHANNEL_ID,
            "Thông báo khẩn",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Góp ý dưới 4 sao và việc cần xử lý ngay"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 200, 400)
            enableLights(true)
            setShowBadge(true)
            val soundUri = android.provider.Settings.System.DEFAULT_NOTIFICATION_URI
            setSound(
                soundUri,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }

        val normal = NotificationChannel(
            DEFAULT_CHANNEL_ID,
            "Thông báo thường",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "Cập nhật chung về đánh giá và khiếu nại"
            setShowBadge(true)
        }

        manager.createNotificationChannel(urgent)
        manager.createNotificationChannel(normal)
    }

    private companion object {
        const val URGENT_CHANNEL_ID = "cx_urgent"
        const val DEFAULT_CHANNEL_ID = "cx_default"
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package app.tandem.plugins.status

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Inject
import javax.inject.Singleton

/** Posts "Laptop battery is low". Silent when notifications are not allowed. */
@Singleton
class AndroidLaptopAlertNotifier
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) : LaptopAlertNotifier {
        // The POST_NOTIFICATIONS check below covers the notify call, which lint cannot see through.
        @SuppressLint("MissingPermission")
        override fun lowBattery(
            deviceName: String,
            percent: Int,
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val manager = NotificationManagerCompat.from(context)
            if (!manager.areNotificationsEnabled()) return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Laptop battery", NotificationManager.IMPORTANCE_DEFAULT),
                )
            }
            val notification =
                NotificationCompat.Builder(context, CHANNEL_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_warning)
                    .setContentTitle("$deviceName battery is low")
                    .setContentText("$percent% left. Plug it in soon.")
                    .setAutoCancel(true)
                    .build()
            manager.notify(NOTIFICATION_ID, notification)
        }

        private companion object {
            const val CHANNEL_ID = "laptop_battery"
            const val NOTIFICATION_ID = 2004
            const val POST_NOTIFICATIONS = "android.permission.POST_NOTIFICATIONS"
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class LaptopAlertBindings {
    @Binds
    abstract fun notifier(impl: AndroidLaptopAlertNotifier): LaptopAlertNotifier
}

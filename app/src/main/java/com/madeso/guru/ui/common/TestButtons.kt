package com.madeso.guru.ui.common

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat

/** What a test button tries out: a notification or a sound (and speech). */
enum class TestKind(val icon: ImageVector) {
    NOTIFICATION(Icons.Filled.NotificationsActive),
    SOUND(Icons.Filled.PlayCircle),
}

/** A small button that tries a notification, sound or speech setting out, so the user hears or sees it. */
@Composable
fun TestIconButton(kind: TestKind, description: String, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, enabled = enabled) { Icon(kind.icon, contentDescription = description) }
}

/**
 * Returns a function that posts a test notification on [channelId]: it asks for the notification permission first
 * when needed, and says so when Android or the channel has notifications turned off.
 */
@Composable
fun rememberNotificationTester(channelId: String): (post: () -> Unit) -> Unit {
    val context = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val post = pending
        pending = null
        if (granted && post != null) postChecked(context, channelId, post) else toast(context, "Notifications aren't allowed for Guru")
    }
    return { post ->
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
            postChecked(context, channelId, post)
        } else {
            pending = post
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

private fun postChecked(context: Context, channelId: String, post: () -> Unit) {
    val manager = context.getSystemService(NotificationManager::class.java)
    val channel = manager.getNotificationChannel(channelId)
    when {
        !manager.areNotificationsEnabled() -> toast(context, "Notifications are turned off for Guru in Android's settings")
        channel != null && channel.importance == NotificationManager.IMPORTANCE_NONE ->
            toast(context, "\"${channel.name}\" notifications are turned off in Android's settings")
        else -> post()
    }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

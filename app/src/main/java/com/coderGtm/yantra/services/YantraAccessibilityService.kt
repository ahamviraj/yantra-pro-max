package com.coderGtm.yantra.services

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import com.coderGtm.yantra.activities.MainActivity

@SuppressLint("AccessibilityPolicy")
class YantraAccessibilityService : AccessibilityService() {

    companion object {
        private const val ACTION_REQUEST_LOCK_SCREEN = "com.coderGtm.yantra.action.REQUEST_LOCK_SCREEN"

        @Volatile
        var isDeviceLocked: Boolean = false

        fun requestLockScreen(context: Context) {
            context.sendBroadcast(
                Intent(ACTION_REQUEST_LOCK_SCREEN).setPackage(context.packageName),
            )
        }
    }

    private val lockScreenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_REQUEST_LOCK_SCREEN) {
                performLockScreenAction()
            }
        }
    }

    @SuppressLint("UnspecifiedRegisterReceiverFlag")
    override fun onServiceConnected() {
        super.onServiceConnected()
        val filter = IntentFilter(ACTION_REQUEST_LOCK_SCREEN)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(lockScreenReceiver, filter, RECEIVER_NOT_EXPORTED)
        }
        else {
            registerReceiver(lockScreenReceiver, filter)
        }
    }

    override fun onAccessibilityEvent(accessibilityEvent: AccessibilityEvent) {
        if (!isDeviceLocked) {
            return
        }
        val pkg = accessibilityEvent.packageName?.toString() ?: return
        if (pkg == "com.android.systemui" &&
            accessibilityEvent.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
            } else {
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            val bringToFront = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            }
            runCatching { startActivity(bringToFront) }
        }
    }

    private fun performLockScreenAction() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            }
            catch (_: Exception) {
                // Silently fail.
            }
        }
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(lockScreenReceiver)
        }
        catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onInterrupt() {}


}
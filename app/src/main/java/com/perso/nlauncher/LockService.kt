package com.perso.nlauncher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Build
import android.view.accessibility.AccessibilityEvent

class LockService : AccessibilityService() {
    override fun onServiceConnected() { inst = this }
    override fun onUnbind(intent: Intent?): Boolean { inst = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        private var inst: LockService? = null
        fun lock(): Boolean =
            if (Build.VERSION.SDK_INT >= 28) inst?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false else false
    }
}

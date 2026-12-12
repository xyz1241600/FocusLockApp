package com.focuslock.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

class FocusLockAccessibilityService : AccessibilityService() {

    private var lastBlockedPackage: String? = null
    private var lastBlockTimestamp: Long = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        if (!FocusLockManager.isLockActive(this)) return

        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString()
        if (FocusLockManager.isEventAllowed(this, pkg, cls)) return

        // Throttle rapid duplicate launches for the same package
        val now = System.currentTimeMillis()
        if (pkg == lastBlockedPackage && (now - lastBlockTimestamp) < 400L) {
            return
        }
        lastBlockedPackage = pkg
        lastBlockTimestamp = now

        val blockIntent = Intent(this, BlockerActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
            )
            putExtra(BlockerActivity.EXTRA_BLOCKED_PACKAGE, pkg)
        }
        startActivity(blockIntent)
    }

    override fun onInterrupt() {
        // No-op
    }
}

package com.focuslock.app

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent

class FocusDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
        return if (FocusLockManager.isLockActive(context)) {
            "FocusLock timer is still active! Deactivating Device Admin is restricted until your timer ends."
        } else {
            "Deactivating Device Admin will allow FocusLock to be uninstalled."
        }
    }
}

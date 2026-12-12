package com.focuslock.app

import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import android.text.TextUtils
import android.view.inputmethod.InputMethodManager
import androidx.core.content.ContextCompat

object FocusLockManager {
    private const val PREFS_NAME = "focus_lock_prefs"
    private const val KEY_IS_LOCKED = "is_locked"
    private const val KEY_END_TIME = "end_time_millis"
    private const val KEY_ALLOWED_APPS = "allowed_apps"
    private const val KEY_EMERGENCY_BREAKS = "emergency_breaks"

    const val NDA_VOCAB_PACKAGE = "com.ndavocab.app"
    val DEFAULT_ALLOWED_PACKAGES = setOf(NDA_VOCAB_PACKAGE)

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun startLock(context: Context, allowedPackages: Set<String>, durationMillis: Long) {
        val endTime = System.currentTimeMillis() + durationMillis
        val mergedAllowed = allowedPackages + DEFAULT_ALLOWED_PACKAGES
        prefs(context).edit()
            .putBoolean(KEY_IS_LOCKED, true)
            .putLong(KEY_END_TIME, endTime)
            .putStringSet(KEY_ALLOWED_APPS, mergedAllowed)
            .apply()
    }

    fun clearLock(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_IS_LOCKED, false)
            .putLong(KEY_END_TIME, 0L)
            .apply()
    }

    fun recordEmergencyBreak(context: Context): Int {
        val next = getEmergencyBreakCount(context) + 1
        prefs(context).edit().putInt(KEY_EMERGENCY_BREAKS, next).apply()
        clearLock(context)
        return next
    }

    fun getEmergencyBreakCount(context: Context): Int =
        prefs(context).getInt(KEY_EMERGENCY_BREAKS, 0)

    fun isLockActive(context: Context): Boolean {
        val p = prefs(context)
        if (!p.getBoolean(KEY_IS_LOCKED, false)) return false
        val endTime = p.getLong(KEY_END_TIME, 0L)
        if (System.currentTimeMillis() >= endTime) {
            clearLock(context)
            return false
        }
        return true
    }

    fun getRemainingMillis(context: Context): Long {
        if (!isLockActive(context)) return 0L
        val endTime = prefs(context).getLong(KEY_END_TIME, 0L)
        return (endTime - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun getAllowedPackages(context: Context): Set<String> {
        return prefs(context).getStringSet(KEY_ALLOWED_APPS, emptySet()) ?: emptySet()
    }

    fun isPackageAllowed(context: Context, packageName: String): Boolean {
        return isEventAllowed(context, packageName, null)
    }

    fun isEventAllowed(context: Context, packageName: String, className: String?): Boolean {
        // Allow OS App Lock, Biometric Prompt, Credential Confirmation, and Runtime Permission dialogs
        // so protected allowed apps (like WhatsApp/NDA Vocab locked with system App Lock) can open normally.
        if (isSystemAppLockOrAuthWindow(packageName, className)) {
            return true
        }

        // Never allow Settings or Package Installers while locked (blocks disabling Admin/Accessibility/Uninstall)
        val tamperPackages = setOf(
            "com.android.settings",
            "com.android.packageinstaller",
            "com.google.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.securitycenter",
            "com.coloros.safecenter",
            "com.oplus.safecenter",
            "com.vivo.permissionmanager",
            "com.iqoo.secure"
        )
        if (tamperPackages.contains(packageName)) return false

        // Always allow FocusLock, NDA Vocab (default), SystemUI, Launcher, Keyboard, Calls/Dialer, and SMS
        if (packageName == context.packageName) return true
        if (DEFAULT_ALLOWED_PACKAGES.contains(packageName)) return true
        if (packageName == "com.android.systemui") return true
        if (packageName == "com.android.incallui" || packageName == "com.android.server.telecom") return true
        if (packageName == getDefaultLauncherPackage(context)) return true
        if (packageName == getDefaultDialerPackage(context)) return true
        if (packageName == getDefaultSmsPackage(context)) return true
        if (isInputMethodPackage(context, packageName)) return true

        return getAllowedPackages(context).contains(packageName)
    }

    private fun isSystemAppLockOrAuthWindow(packageName: String, className: String?): Boolean {
        val dedicatedAuthPackages = setOf(
            "com.samsung.android.biometrics.app.setting",
            "com.android.biometrics",
            "com.oplus.biometrics",
            "com.coloros.lockassistant",
            "com.transsion.applock",
            "com.huawei.security.privacy",
            "com.oneplus.applock",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
        )
        if (dedicatedAuthPackages.contains(packageName)) return true

        if (className.isNullOrBlank()) return false
        val cls = className.lowercase()
        val authKeywords = listOf(
            "applock",
            "confirmaccesscontrol",
            "confirmlock",
            "confirmdevicecredential",
            "biometric",
            "fingerprint",
            "faceunlock",
            "patternlock",
            "pinlock",
            "passwordconfirm",
            "credential",
            "grantpermissionsactivity"
        )
        return authKeywords.any { cls.contains(it) }
    }

    private fun getDefaultLauncherPackage(context: Context): String? {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolveInfo = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolveInfo?.activityInfo?.packageName
    }

    private fun getDefaultDialerPackage(context: Context): String? {
        val tm = context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
        return tm?.defaultDialerPackage
    }

    private fun getDefaultSmsPackage(context: Context): String? {
        return Telephony.Sms.getDefaultSmsPackage(context)
    }

    private fun isInputMethodPackage(context: Context, packageName: String): Boolean {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        return imm.enabledInputMethodList.any { it.packageName == packageName }
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val expectedComponent = ComponentName(context, FocusLockAccessibilityService::class.java)
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false

        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val componentName = ComponentName.unflattenFromString(splitter.next())
            if (componentName == expectedComponent) return true
        }
        return false
    }

    fun isOverlayGranted(context: Context): Boolean {
        return Settings.canDrawOverlays(context)
    }

    fun isUsageStatsGranted(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val admin = ComponentName(context, FocusDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(admin)
    }

    fun isNotificationGranted(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun areAllPermissionsGranted(context: Context): Boolean {
        return isAccessibilityEnabled(context) &&
            isOverlayGranted(context) &&
            isUsageStatsGranted(context) &&
            isDeviceAdminActive(context) &&
            isNotificationGranted(context)
    }

    fun formatDuration(millis: Long): String {
        val totalSeconds = (millis / 1000).coerceAtLeast(0)
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d:%02d", hours, minutes, seconds)
    }
}

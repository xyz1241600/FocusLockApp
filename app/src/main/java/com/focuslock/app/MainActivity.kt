package com.focuslock.app

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.focuslock.app.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var appAdapter: AppAdapter
    private var appNamesByPackage: Map<String, String> = emptyMap()
    private val uiHandler = Handler(Looper.getMainLooper())

    private enum class Step { PERMISSIONS, PICK_APPS, SET_TIMER, ACTIVE_LOCK }
    private var currentStep = Step.PERMISSIONS

    private val notificationLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { refreshPermissionUI() }

    private val countdownRunnable = object : Runnable {
        override fun run() {
            if (FocusLockManager.isLockActive(this@MainActivity)) {
                val remaining = FocusLockManager.getRemainingMillis(this@MainActivity)
                binding.tvCountdownMain.text = FocusLockManager.formatDuration(remaining)
                uiHandler.postDelayed(this, 500L)
            } else if (currentStep == Step.ACTIVE_LOCK) {
                currentStep = Step.PERMISSIONS
                renderStep()
                refreshPermissionUI()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupPermissionButtons()
        setupAppPicker()
        setupTimerPicker()
        binding.btnOpenArenaHome.setOnClickListener {
            startActivity(Intent(this, BrainArenaActivity::class.java))
        }
        binding.btnOpenArenaActive.setOnClickListener {
            startActivity(Intent(this, BrainArenaActivity::class.java))
        }
        binding.btnEmergencyExitMain.setOnClickListener {
            EmergencyExitDialog.show(this) {
                uiHandler.removeCallbacks(countdownRunnable)
                currentStep = Step.PERMISSIONS
                renderStep()
                refreshPermissionUI()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (FocusLockManager.isLockActive(this)) {
            currentStep = Step.ACTIVE_LOCK
            renderStep()
            uiHandler.removeCallbacks(countdownRunnable)
            uiHandler.post(countdownRunnable)
        } else {
            if (currentStep == Step.ACTIVE_LOCK) {
                currentStep = Step.PERMISSIONS
            }
            renderStep()
            refreshPermissionUI()
        }
    }

    override fun onPause() {
        super.onPause()
        uiHandler.removeCallbacks(countdownRunnable)
    }

    private fun renderStep() {
        binding.layoutPermissions.visibility =
            if (currentStep == Step.PERMISSIONS) View.VISIBLE else View.GONE
        binding.layoutAppPicker.visibility =
            if (currentStep == Step.PICK_APPS) View.VISIBLE else View.GONE
        binding.layoutTimerSetup.visibility =
            if (currentStep == Step.SET_TIMER) View.VISIBLE else View.GONE
        binding.layoutActiveLock.visibility =
            if (currentStep == Step.ACTIVE_LOCK) View.VISIBLE else View.GONE

        if (currentStep == Step.ACTIVE_LOCK) {
            val allowedPkgs = FocusLockManager.getAllowedPackages(this) + FocusLockManager.DEFAULT_ALLOWED_PACKAGES
            val allowedNames = allowedPkgs.map { pkg ->
                val baseName = appNamesByPackage[pkg] ?: if (pkg == FocusLockManager.NDA_VOCAB_PACKAGE) "NDA Vocab" else pkg
                if (pkg == FocusLockManager.NDA_VOCAB_PACKAGE) "$baseName (Default)" else baseName
            }
            binding.tvActiveAllowedList.text =
                "Allowed Apps (${allowedNames.size}):\n• " + allowedNames.joinToString("\n• ")
        }
    }

    private fun setupPermissionButtons() {
        binding.btnGrantAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnGrantOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        binding.btnGrantUsage.setOnClickListener {
            startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
        }

        binding.btnGrantAdmin.setOnClickListener {
            val adminComponent = ComponentName(this, FocusDeviceAdminReceiver::class.java)
            val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adminComponent)
                putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    "Required so FocusLock cannot be uninstalled during an active lock session."
                )
            }
            startActivity(intent)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            binding.btnGrantNotifications.setOnClickListener {
                notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            binding.cardNotifications.visibility = View.GONE
        }

        binding.btnTurnOnFocus.setOnClickListener {
            currentStep = Step.PICK_APPS
            renderStep()
        }
    }

    private fun refreshPermissionUI() {
        val accOk = FocusLockManager.isAccessibilityEnabled(this)
        val overlayOk = FocusLockManager.isOverlayGranted(this)
        val usageOk = FocusLockManager.isUsageStatsGranted(this)
        val adminOk = FocusLockManager.isDeviceAdminActive(this)
        val notifOk = FocusLockManager.isNotificationGranted(this)

        updateStatusLabel(binding.tvStatusAccessibility, accOk, "Granted", "Required to block other apps")
        updateStatusLabel(binding.tvStatusOverlay, overlayOk, "Granted", "Required to show lock screen")
        updateStatusLabel(binding.tvStatusUsage, usageOk, "Granted", "Required for app monitoring")
        updateStatusLabel(binding.tvStatusAdmin, adminOk, "Active (Anti-Uninstall ON)", "Prevents uninstalling FocusLock")
        updateStatusLabel(binding.tvStatusNotifications, notifOk, "Granted", "Required for live countdown timer")

        binding.btnTurnOnFocus.isEnabled = FocusLockManager.areAllPermissionsGranted(this)
    }

    private fun updateStatusLabel(
        view: android.widget.TextView,
        granted: Boolean,
        okText: String,
        missingText: String
    ) {
        view.text = if (granted) okText else missingText
        view.setTextColor(
            ContextCompat.getColor(this, if (granted) R.color.success else R.color.danger)
        )
    }

    private fun setupAppPicker() {
        appAdapter = AppAdapter(maxSelection = Int.MAX_VALUE) { selected ->
            val hasNda = selected.contains(FocusLockManager.NDA_VOCAB_PACKAGE)
            val note = if (hasNda) " • NDA Vocab default" else " • NDA Vocab stays allowed"
            binding.tvSelectionCount.text =
                "Step 2: Select Allowed Apps (${selected.size} selected$note)"
            binding.btnNextToTimer.isEnabled = true
        }

        binding.rvApps.layoutManager = LinearLayoutManager(this)
        binding.rvApps.adapter = appAdapter

        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_ALL)
        val entries = resolved
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != packageName }
            .map { info ->
                AppEntry(
                    name = info.loadLabel(packageManager).toString(),
                    packageName = info.packageName,
                    icon = info.loadIcon(packageManager)
                )
            }
            .sortedBy { it.name.lowercase() }

        appNamesByPackage = entries.associate { it.packageName to it.name }
        appAdapter.submitList(entries, FocusLockManager.DEFAULT_ALLOWED_PACKAGES)

        binding.etSearchApps.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                appAdapter.filter(s?.toString() ?: "")
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        binding.btnNextToTimer.setOnClickListener {
            val effective = appAdapter.getSelectedPackages() + FocusLockManager.DEFAULT_ALLOWED_PACKAGES
            val selectedNames = effective.map { pkg ->
                val baseName = appNamesByPackage[pkg] ?: if (pkg == FocusLockManager.NDA_VOCAB_PACKAGE) "NDA Vocab" else pkg
                if (pkg == FocusLockManager.NDA_VOCAB_PACKAGE) "$baseName (Default)" else baseName
            }
            binding.tvAllowedSummary.text =
                "Allowed Apps (${selectedNames.size}):\n• " + selectedNames.joinToString("\n• ")
            currentStep = Step.SET_TIMER
            renderStep()
        }
    }

    private fun setupTimerPicker() {
        binding.npHours.minValue = 0
        binding.npHours.maxValue = 23
        binding.npHours.value = 0

        binding.npMinutes.minValue = 0
        binding.npMinutes.maxValue = 59
        binding.npMinutes.value = 30

        binding.btnBackToApps.setOnClickListener {
            currentStep = Step.PICK_APPS
            renderStep()
        }

        binding.btnConfirmLock.setOnClickListener {
            val hours = binding.npHours.value
            val minutes = binding.npMinutes.value
            val totalMillis = ((hours * 60L) + minutes) * 60_000L

            if (totalMillis <= 0L) {
                Toast.makeText(this, "Please choose at least 1 minute.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            val selectedPackages = appAdapter.getSelectedPackages() + FocusLockManager.DEFAULT_ALLOWED_PACKAGES
            val selectedNames = selectedPackages.map { pkg ->
                val baseName = appNamesByPackage[pkg] ?: if (pkg == FocusLockManager.NDA_VOCAB_PACKAGE) "NDA Vocab" else pkg
                if (pkg == FocusLockManager.NDA_VOCAB_PACKAGE) "$baseName (Default)" else baseName
            }

            AlertDialog.Builder(this)
                .setTitle("Confirm Lockdown")
                .setMessage(
                    "Only these ${selectedNames.size} app(s) will open:\n• ${selectedNames.joinToString("\n• ")}\n\n" +
                        "Duration: ${hours}h ${minutes}m\n\n" +
                        "All other apps and Settings/Uninstall will be locked until the timer ends."
                )
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Lock Now") { _, _ ->
                    FocusLockManager.startLock(this, selectedPackages, totalMillis)
                    FocusTimerService.start(this)
                    currentStep = Step.ACTIVE_LOCK
                    renderStep()
                    uiHandler.post(countdownRunnable)
                }
                .show()
        }
    }
}

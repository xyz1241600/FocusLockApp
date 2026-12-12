package com.focuslock.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Button
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import com.focuslock.app.databinding.ActivityBlockerBinding

class BlockerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_BLOCKED_PACKAGE = "extra_blocked_package"
    }

    private lateinit var binding: ActivityBlockerBinding
    private val handler = Handler(Looper.getMainLooper())

    private val ticker = object : Runnable {
        override fun run() {
            if (!FocusLockManager.isLockActive(this@BlockerActivity)) {
                finish()
                return
            }
            val remaining = FocusLockManager.getRemainingMillis(this@BlockerActivity)
            binding.tvBlockerCountdown.text = FocusLockManager.formatDuration(remaining)
            handler.postDelayed(this, 500L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBlockerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                goHome()
            }
        })

        val blockedPkg = intent.getStringExtra(EXTRA_BLOCKED_PACKAGE)
        if (!blockedPkg.isNullOrEmpty()) {
            val label = try {
                val appInfo = packageManager.getApplicationInfo(blockedPkg, 0)
                packageManager.getApplicationLabel(appInfo).toString()
            } catch (_: Exception) {
                blockedPkg
            }
            binding.tvBlockedInfo.text =
                "$label is frozen until your FocusLock timer ends."
        }

        populateAllowedButtons()

        binding.btnOpenArenaBlocker.setOnClickListener {
            startActivity(Intent(this, BrainArenaActivity::class.java))
        }
        binding.btnGoHome.setOnClickListener { goHome() }
        binding.btnEmergencyExitBlocker.setOnClickListener {
            EmergencyExitDialog.show(this) {
                finish()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        super.onPause()
        handler.removeCallbacks(ticker)
    }

    private fun populateAllowedButtons() {
        binding.containerAllowedButtons.removeAllViews()
        val allowed = FocusLockManager.getAllowedPackages(this) + FocusLockManager.DEFAULT_ALLOWED_PACKAGES
        for (pkg in allowed) {
            val launch = packageManager.getLaunchIntentForPackage(pkg) ?: continue
            val label = try {
                val info = packageManager.getApplicationInfo(pkg, 0)
                packageManager.getApplicationLabel(info).toString()
            } catch (_: Exception) {
                pkg
            }
            val btn = Button(this).apply {
                text = "Open $label"
                setOnClickListener {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    startActivity(launch)
                }
            }
            binding.containerAllowedButtons.addView(btn)
        }
    }

    private fun goHome() {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }
}

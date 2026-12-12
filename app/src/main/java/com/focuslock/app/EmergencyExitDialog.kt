package com.focuslock.app

import android.app.Activity
import android.content.Intent
import android.os.CountDownTimer
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog

object EmergencyExitDialog {
    private const val PLEDGE =
        "I am breaking my focus promise early only because of a genuine emergency."

    fun show(activity: Activity, onUnlocked: () -> Unit) {
        val breaksSoFar = FocusLockManager.getEmergencyBreakCount(activity)

        val container = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }

        val tvWarning = TextView(activity).apply {
            text = "Only use this if a real emergency hits.\n" +
                "Past emergency breaks: $breaksSoFar\n\n" +
                "Step 1: Wait 20 seconds to confirm this is not an impulse."
            textSize = 14f
        }
        container.addView(tvWarning)

        val tvCountdown = TextView(activity).apply {
            text = "Cooldown: 20s remaining..."
            textSize = 15f
            setPadding(0, 20, 0, 12)
        }
        container.addView(tvCountdown)

        val tvPrompt = TextView(activity).apply {
            text = "Step 2: Type this exact sentence manually (paste disabled):\n\"$PLEDGE\""
            textSize = 13f
            visibility = View.GONE
            setPadding(0, 8, 0, 8)
        }
        container.addView(tvPrompt)

        val etPledge = EditText(activity).apply {
            hint = "Type exact pledge here..."
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            isLongClickable = false
            setTextIsSelectable(false)
            visibility = View.GONE
            customSelectionActionModeCallback = object : ActionMode.Callback {
                override fun onCreateActionMode(mode: ActionMode?, menu: Menu?) = false
                override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?) = false
                override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?) = false
                override fun onDestroyActionMode(mode: ActionMode?) {}
            }
        }
        container.addView(etPledge)

        val tvMatchStatus = TextView(activity).apply {
            text = "0 / ${PLEDGE.length} characters"
            textSize = 12f
            visibility = View.GONE
        }
        container.addView(tvMatchStatus)

        val dialog = AlertDialog.Builder(activity)
            .setTitle("Emergency Exit (High-Friction)")
            .setView(container)
            .setNegativeButton("Stay Focused", null)
            .setPositiveButton("Break Focus Lock", null)
            .create()

        var timer: CountDownTimer? = null
        dialog.setOnShowListener {
            val btnUnlock = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnUnlock.isEnabled = false

            var cooldownDone = false
            var reverting = false
            var lastText = ""

            etPledge.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    if (reverting) return
                    val current = s?.toString() ?: ""
                    // Block bulk paste (>2 chars inserted in one edit)
                    if (current.length - lastText.length > 2) {
                        reverting = true
                        etPledge.setText(lastText)
                        etPledge.setSelection(lastText.length)
                        reverting = false
                        Toast.makeText(activity, "Paste is disabled. Type it manually.", Toast.LENGTH_SHORT).show()
                        return
                    }
                    lastText = current
                    tvMatchStatus.text = "${current.length} / ${PLEDGE.length} characters"
                    btnUnlock.isEnabled = cooldownDone && current == PLEDGE
                }
            })

            timer = object : CountDownTimer(20_000L, 1_000L) {
                override fun onTick(millisUntilFinished: Long) {
                    val secs = ((millisUntilFinished + 999L) / 1000L).toInt()
                    tvCountdown.text = "Cooldown: ${secs}s remaining..."
                }

                override fun onFinish() {
                    cooldownDone = true
                    tvCountdown.text = "Cooldown complete. Type the pledge below:"
                    tvPrompt.visibility = View.VISIBLE
                    etPledge.visibility = View.VISIBLE
                    tvMatchStatus.visibility = View.VISIBLE
                }
            }.start()

            btnUnlock.setOnClickListener {
                if (cooldownDone && etPledge.text.toString() == PLEDGE) {
                    val count = FocusLockManager.recordEmergencyBreak(activity)
                    activity.stopService(Intent(activity, FocusTimerService::class.java))
                    dialog.dismiss()
                    Toast.makeText(
                        activity,
                        "Emergency exit completed (total breaks: $count).",
                        Toast.LENGTH_LONG
                    ).show()
                    onUnlocked()
                }
            }
        }

        dialog.setOnDismissListener { timer?.cancel() }
        dialog.show()
    }
}

package com.christophe.insomnia

import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.christophe.insomnia.databinding.ActivityMainBinding
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private var updatingSwitch = false

    private val stateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshStatus(SettingsStore.get(this@MainActivity))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.switchEnabled.setOnCheckedChangeListener { _, isChecked ->
            if (!updatingSwitch) {
                onMasterSwitchChanged(isChecked)
            }
        }
        binding.buttonApply.setOnClickListener {
            applySettingsFromInputs(showToast = true)
        }
        binding.buttonBattery.setOnClickListener { openBatterySettings() }
        binding.buttonAdmin.setOnClickListener { onAdminButton() }
        binding.buttonOverlay.setOnClickListener { openOverlaySettings() }
        binding.buttonTest.setOnClickListener { onTestClicked() }

        bindSettingsToInputs(SettingsStore.get(this))
        refreshStatus(SettingsStore.get(this))
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this,
            stateReceiver,
            IntentFilter(WakeNotifier.ACTION_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onResume() {
        super.onResume()
        disableIfAdminWasRemoved()
        refreshStatus(SettingsStore.get(this))
    }

    override fun onStop() {
        unregisterReceiver(stateReceiver)
        super.onStop()
    }

    private fun bindSettingsToInputs(settings: AppSettings) {
        binding.radioGroupMode.check(
            if (settings.mode == WakeMode.SCREEN) R.id.radioScreen else R.id.radioCpu
        )
        binding.intervalInput.setText(
            String.format(Locale.getDefault(), "%d", settings.intervalMinutes)
        )
        binding.pulseInput.setText(
            String.format(Locale.getDefault(), "%d", settings.pulseSeconds)
        )
        binding.intervalInput.error = null
        binding.pulseInput.error = null
    }

    private fun refreshStatus(settings: AppSettings) {
        setSwitchChecked(settings.enabled)

        binding.textStatusSummary.text = when {
            !settings.enabled -> getString(R.string.status_summary_off)
            settings.mode == WakeMode.SCREEN -> getString(
                R.string.status_summary_on_screen,
                settings.intervalMinutes,
                settings.pulseSeconds
            )
            else -> getString(
                R.string.status_summary_on_cpu,
                settings.intervalMinutes,
                settings.pulseSeconds
            )
        }

        binding.textNextPulse.text = when {
            !settings.enabled -> getString(R.string.next_pulse_off)
            settings.nextTriggerAt > 0L -> getString(
                R.string.next_pulse,
                TimeText.dateTime(this, settings.nextTriggerAt)
            )
            else -> getString(R.string.next_pulse_scheduling)
        }

        binding.textLastPulse.text = if (settings.lastPulseAt > 0L) {
            getString(R.string.last_pulse, TimeText.dateTime(this, settings.lastPulseAt))
        } else {
            getString(R.string.last_pulse_none)
        }

        binding.textLastResult.text = if (settings.lastResult.isNotBlank()) {
            getString(R.string.last_result, settings.lastResult)
        } else {
            getString(R.string.last_result_none)
        }

        val batteryExempt = WakeManager.isIgnoringBatteryOptimizations(this)
        binding.textBatteryStatus.text = getString(
            if (batteryExempt) R.string.setup_battery_ok else R.string.setup_battery_missing
        )
        binding.buttonBattery.text = getString(
            if (batteryExempt) R.string.action_settings else R.string.action_request
        )

        val adminActive = AdminReceiver.isActive(this)
        binding.textAdminStatus.text = getString(
            if (adminActive) R.string.setup_admin_ok else R.string.setup_admin_missing
        )
        binding.buttonAdmin.text = getString(
            if (adminActive) R.string.action_deactivate else R.string.action_activate
        )

        val overlayGranted = Settings.canDrawOverlays(this)
        binding.textOverlayStatus.text = getString(
            if (overlayGranted) R.string.setup_overlay_ok else R.string.setup_overlay_missing
        )
        binding.buttonOverlay.text = getString(
            if (overlayGranted) R.string.action_settings else R.string.action_grant
        )
    }

    private fun setSwitchChecked(checked: Boolean) {
        updatingSwitch = true
        binding.switchEnabled.isChecked = checked
        updatingSwitch = false
    }

    private fun selectedMode(): WakeMode =
        if (binding.radioCpu.isChecked) WakeMode.CPU else WakeMode.SCREEN

    private fun applySettingsFromInputs(showToast: Boolean): Boolean {
        val interval = ConfigRules.parseInterval(binding.intervalInput.text?.toString().orEmpty())
        val pulse = ConfigRules.parsePulseSeconds(binding.pulseInput.text?.toString().orEmpty())

        binding.intervalInput.error = if (interval == null) getString(R.string.error_interval) else null
        binding.pulseInput.error = if (pulse == null) getString(R.string.error_pulse) else null
        if (interval == null || pulse == null) return false

        val mode = selectedMode()
        val old = SettingsStore.get(this)

        if (old.enabled && mode == WakeMode.SCREEN && !AdminReceiver.isActive(this)) {
            binding.radioGroupMode.check(
                if (old.mode == WakeMode.SCREEN) R.id.radioScreen else R.id.radioCpu
            )
            Toast.makeText(this, R.string.toast_admin_required_before_switch, Toast.LENGTH_LONG).show()
            return false
        }

        val configChanged = old.mode != mode ||
            old.intervalMinutes != interval ||
            old.pulseSeconds != pulse

        if (configChanged) {
            SettingsStore.saveConfig(this, mode, interval, pulse)
            if (old.enabled && (old.mode != mode || old.intervalMinutes != interval)) {
                WakeManager.reschedule(this)
            }
        }

        if (showToast) {
            Toast.makeText(this, R.string.toast_settings_applied, Toast.LENGTH_SHORT).show()
        }
        refreshStatus(SettingsStore.get(this))
        return true
    }

    private fun onMasterSwitchChanged(checked: Boolean) {
        if (!checked) {
            WakeManager.disable(this)
            refreshStatus(SettingsStore.get(this))
            return
        }

        if (!applySettingsFromInputs(showToast = false)) {
            setSwitchChecked(false)
            return
        }

        val settings = SettingsStore.get(this)
        val issues = WakeManager.setupIssues(this, settings)
        if (issues.isNotEmpty()) {
            setSwitchChecked(false)
            Toast.makeText(
                this,
                getString(R.string.toast_setup_needed, formatSetupIssues(issues)),
                Toast.LENGTH_LONG
            ).show()
            refreshStatus(settings)
            return
        }

        if (!WakeManager.enable(this)) {
            setSwitchChecked(false)
            Toast.makeText(this, R.string.toast_enable_failed, Toast.LENGTH_LONG).show()
            refreshStatus(SettingsStore.get(this))
            return
        }

        refreshStatus(SettingsStore.get(this))
    }

    private fun formatSetupIssues(issues: List<SetupIssue>): String =
        issues.joinToString(" / ") { issue ->
            when (issue) {
                SetupIssue.BATTERY_OPTIMIZATION -> getString(R.string.setup_issue_battery)
                SetupIssue.DEVICE_ADMIN -> getString(R.string.setup_issue_admin)
            }
        }

    @SuppressLint("BatteryLife")
    private fun openBatterySettings() {
        if (WakeManager.isIgnoringBatteryOptimizations(this)) {
            startSettingsIntent(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            return
        }

        val directIntent = Intent(
            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(directIntent)
        } catch (_: ActivityNotFoundException) {
            startSettingsIntent(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    private fun onAdminButton() {
        if (AdminReceiver.isActive(this)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.dialog_deactivate_admin_title)
                .setMessage(R.string.dialog_deactivate_admin_message)
                .setPositiveButton(R.string.action_deactivate) { _, _ ->
                    val settings = SettingsStore.get(this)
                    if (settings.enabled && settings.mode == WakeMode.SCREEN) {
                        WakeManager.disable(this)
                    }
                    val deactivated = AdminReceiver.deactivate(this)
                    Toast.makeText(
                        this,
                        if (deactivated) R.string.toast_admin_deactivated else R.string.toast_admin_deactivate_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                    refreshStatus(SettingsStore.get(this))
                }
                .setNegativeButton(android.R.string.cancel, null)
                .show()
            return
        }

        val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.componentName(this))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                getString(R.string.admin_add_explanation)
            )
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.toast_admin_settings_missing, Toast.LENGTH_LONG).show()
        }
    }

    private fun openOverlaySettings() {
        val packageIntent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        try {
            startActivity(packageIntent)
        } catch (_: ActivityNotFoundException) {
            startSettingsIntent(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
        }
    }

    private fun startSettingsIntent(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.toast_settings_unavailable, Toast.LENGTH_LONG).show()
        }
    }

    private fun onTestClicked() {
        if (!applySettingsFromInputs(showToast = false)) return

        val settings = SettingsStore.get(this)
        if (settings.mode == WakeMode.SCREEN && !AdminReceiver.isActive(this)) {
            Toast.makeText(this, R.string.toast_admin_required_for_test, Toast.LENGTH_LONG).show()
            return
        }

        WakeScheduler.cancelTest(this)
        WakeScheduler.scheduleTest(this)
        Toast.makeText(this, R.string.toast_test_scheduled, Toast.LENGTH_LONG).show()
    }

    private fun disableIfAdminWasRemoved() {
        val settings = SettingsStore.get(this)
        if (settings.enabled &&
            settings.mode == WakeMode.SCREEN &&
            !AdminReceiver.isActive(this)
        ) {
            WakeManager.disable(this)
            Toast.makeText(this, R.string.toast_admin_lost, Toast.LENGTH_LONG).show()
        }
    }
}

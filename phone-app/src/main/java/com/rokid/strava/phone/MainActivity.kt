package com.rokid.strava.phone

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "StravaPhoneMainActivity"
        const val ACTION_STATUS_UPDATE = "com.rokid.health.STATUS_UPDATE"
        const val EXTRA_STATUS = "status"
    }

    private lateinit var deviceSpinner: Spinner
    private lateinit var streamButton: Button
    private lateinit var statusText: TextView
    private lateinit var mockModeSwitch: SwitchCompat
    private lateinit var grantNotificationButton: Button
    private lateinit var grantBluetoothButton: Button
    private lateinit var notificationPermissionLabel: TextView
    private lateinit var bluetoothPermissionLabel: TextView

    private val deviceList = ArrayList<BluetoothDevice>()
    private var isStreaming = false

    private val statusReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val status = intent?.getStringExtra(EXTRA_STATUS)
            status?.let {
                statusText.text = it
            }
        }
    }

    // Bluetooth Permission Launcher
    private val requestBluetoothPermissionsLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val connectGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            permissions[Manifest.permission.BLUETOOTH_CONNECT] ?: false
        } else {
            true
        }
        
        if (connectGranted) {
            populateDevices()
            updatePermissionStatus()
        } else {
            Toast.makeText(this, "Bluetooth Connect permission is required to stream to glasses", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        deviceSpinner = findViewById(R.id.device_spinner)
        streamButton = findViewById(R.id.stream_button)
        statusText = findViewById(R.id.status_text)
        mockModeSwitch = findViewById(R.id.mock_mode_switch)
        grantNotificationButton = findViewById(R.id.grant_notification_button)
        grantBluetoothButton = findViewById(R.id.grant_bluetooth_button)
        notificationPermissionLabel = findViewById(R.id.notification_permission_label)
        bluetoothPermissionLabel = findViewById(R.id.bluetooth_permission_label)

        streamButton.setOnClickListener {
            if (StravaService.getActiveInstance() != null) {
                stopStreamService()
            } else {
                startStreamFlow()
            }
        }

        grantNotificationButton.setOnClickListener {
            startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
        }

        grantBluetoothButton.setOnClickListener {
            checkAndRequestBluetoothPermissions()
        }

        // Initialize state
        checkServiceState()
    }

    override fun onResume() {
        super.onResume()
        
        // Register Status updates receiver
        val filter = IntentFilter(ACTION_STATUS_UPDATE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(statusReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(statusReceiver, filter)
        }

        // Refresh permissions checks
        updatePermissionStatus()
        
        if (hasBluetoothPermission()) {
            populateDevices()
        }

        checkServiceState()
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(statusReceiver)
    }

    private fun checkServiceState() {
        val serviceInstance = StravaService.getActiveInstance()
        if (serviceInstance != null) {
            isStreaming = true
            streamButton.text = getString(R.string.stop_stream)
            statusText.text = getString(R.string.status_connected)
            mockModeSwitch.isEnabled = false
            deviceSpinner.isEnabled = false
        } else {
            isStreaming = false
            streamButton.text = getString(R.string.start_stream)
            statusText.text = getString(R.string.status_idle)
            mockModeSwitch.isEnabled = true
            deviceSpinner.isEnabled = true
        }
    }

    private fun isNotificationAccessGranted(): Boolean {
        val enabledListeners = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        return enabledListeners != null && enabledListeners.contains(packageName)
    }

    private fun hasBluetoothPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun updatePermissionStatus() {
        // Notification Permission Label Status
        if (isNotificationAccessGranted()) {
            notificationPermissionLabel.text = "Notification Access: GRANTED"
            notificationPermissionLabel.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark))
            grantNotificationButton.visibility = View.GONE
        } else {
            notificationPermissionLabel.text = "Notification Access: NOT GRANTED"
            notificationPermissionLabel.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark))
            grantNotificationButton.visibility = View.VISIBLE
        }

        // Bluetooth Permission Label Status
        if (hasBluetoothPermission()) {
            bluetoothPermissionLabel.text = "Bluetooth Connect: GRANTED"
            bluetoothPermissionLabel.setTextColor(ContextCompat.getColor(this, android.R.color.holo_green_dark))
            grantBluetoothButton.visibility = View.GONE
        } else {
            bluetoothPermissionLabel.text = "Bluetooth Connect: NOT GRANTED"
            bluetoothPermissionLabel.setTextColor(ContextCompat.getColor(this, android.R.color.holo_red_dark))
            grantBluetoothButton.visibility = View.VISIBLE
        }
    }

    private fun checkAndRequestBluetoothPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val permissions = arrayOf(
                Manifest.permission.BLUETOOTH_CONNECT,
                Manifest.permission.BLUETOOTH_SCAN
            )
            requestBluetoothPermissionsLauncher.launch(permissions)
        } else {
            populateDevices()
            updatePermissionStatus()
        }
    }

    private fun populateDevices() {
        val bluetoothManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val bluetoothAdapter = bluetoothManager.adapter

        if (bluetoothAdapter == null) {
            Toast.makeText(this, "Bluetooth not supported on this device", Toast.LENGTH_SHORT).show()
            return
        }

        if (!bluetoothAdapter.isEnabled) {
            Toast.makeText(this, "Please enable Bluetooth to connect to glasses", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val bondedDevices = bluetoothAdapter.bondedDevices.toList()
            deviceList.clear()
            deviceList.addAll(bondedDevices)

            val deviceNames = bondedDevices.map { device ->
                device.name ?: device.address
            }

            val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, deviceNames)
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
            deviceSpinner.adapter = adapter

            // Auto-select first device containing "Rokid"
            for (i in deviceNames.indices) {
                if (deviceNames[i].contains("Rokid", ignoreCase = true)) {
                    deviceSpinner.setSelection(i)
                    break
                }
            }
        } catch (e: SecurityException) {
            Log.e(TAG, "Bluetooth permission error inside populateDevices()", e)
        }
    }

    private fun startStreamFlow() {
        if (!hasBluetoothPermission()) {
            checkAndRequestBluetoothPermissions()
            return
        }

        if (!isNotificationAccessGranted() && !mockModeSwitch.isChecked) {
            Toast.makeText(this, "Please grant Notification Access first, or enable Mock Run Simulator Mode to test", Toast.LENGTH_LONG).show()
            return
        }

        val selectedPosition = deviceSpinner.selectedItemPosition
        if (selectedPosition < 0 || selectedPosition >= deviceList.size) {
            Toast.makeText(this, "Please select your paired Rokid Glasses", Toast.LENGTH_SHORT).show()
            return
        }

        val device = deviceList[selectedPosition]
        isStreaming = true
        streamButton.text = getString(R.string.stop_stream)
        statusText.text = getString(R.string.status_connecting)
        mockModeSwitch.isEnabled = false
        deviceSpinner.isEnabled = false

        val serviceIntent = Intent(this, StravaService::class.java).apply {
            putExtra(StravaService.EXTRA_DEVICE_ADDRESS, device.address)
            putExtra(StravaService.EXTRA_MOCK_MODE, mockModeSwitch.isChecked)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent)
        } else {
            startService(serviceIntent)
        }
    }

    private fun stopStreamService() {
        stopService(Intent(this, StravaService::class.java))
        isStreaming = false
        streamButton.text = getString(R.string.start_stream)
        statusText.text = getString(R.string.status_idle)
        mockModeSwitch.isEnabled = true
        deviceSpinner.isEnabled = true
    }
}

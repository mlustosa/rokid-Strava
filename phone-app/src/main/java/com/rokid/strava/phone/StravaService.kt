package com.rokid.strava.phone

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import java.io.IOException
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class StravaService : Service() {

    companion object {
        private const val TAG = "StravaService"
        private const val CHANNEL_ID = "StravaServiceChannel"
        private const val NOTIFICATION_ID = 301

        const val EXTRA_DEVICE_ADDRESS = "device_address"
        const val EXTRA_MOCK_MODE = "mock_mode"

        // Unique UUID matching the glasses server socket
        private val CUSTOM_UUID = UUID.fromString("8c3e672b-c435-4f06-9a52-cc012f4c3f6b")

        private var activeInstance: StravaService? = null
        fun getActiveInstance(): StravaService? = activeInstance
    }

    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    
    private var connectionThread: Thread? = null
    private val writeExecutor = java.util.concurrent.Executors.newSingleThreadExecutor()
    
    private val isRunning = AtomicBoolean(false)
    private var isMockMode = false
    
    // Mock simulation variables
    private var mockSeconds = 0
    private var mockDistance = 0.0f
    private val mockHandler = Handler(Looper.getMainLooper())
    private val mockRunnable = object : Runnable {
        override fun run() {
            if (isRunning.get() && isMockMode) {
                mockSeconds++
                // Increment distance: ~3 meters per second (approx 5:33 /km running pace)
                mockDistance += 0.003f 
                
                val hours = mockSeconds / 3600
                val minutes = (mockSeconds % 3600) / 60
                val seconds = mockSeconds % 60
                val timeStr = if (hours > 0) {
                    String.format("%d:%02d:%02d", hours, minutes, seconds)
                } else {
                    String.format("%02d:%02d", minutes, seconds)
                }

                val metrics = StravaMetrics(
                    distance = mockDistance,
                    distanceUnit = "km",
                    time = timeStr,
                    paceOrSpeed = "5:33",
                    paceOrSpeedUnit = "/km",
                    isRunning = true
                )
                sendMetricsToSocket(metrics)
                mockHandler.postDelayed(this, 1000)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.d(TAG, "onStartCommand called")
        createNotificationChannel()
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                createNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
            )
        } else {
            startForeground(NOTIFICATION_ID, createNotification())
        }

        val deviceAddress = intent?.getStringExtra(EXTRA_DEVICE_ADDRESS)
        isMockMode = intent?.getBooleanExtra(EXTRA_MOCK_MODE, false) ?: false

        if (deviceAddress == null) {
            Log.e(TAG, "Missing device MAC address. Stopping service.")
            stopSelf()
            return START_NOT_STICKY
        }

        isRunning.set(true)
        updateStatus("Status: Connecting to glasses...")

        // Start connection thread
        startConnectionThread(deviceAddress)

        // If mock mode is active, trigger simulation
        if (isMockMode) {
            mockSeconds = 0
            mockDistance = 0.0f
            mockHandler.post(mockRunnable)
        }

        return START_NOT_STICKY
    }

    private fun startConnectionThread(address: String) {
        connectionThread = Thread {
            val adapter = BluetoothAdapter.getDefaultAdapter()
            if (adapter == null) {
                updateStatus("Status: Bluetooth not supported")
                return@Thread
            }

            while (isRunning.get()) {
                try {
                    Log.d(TAG, "Attempting Bluetooth connection to glasses: $address")
                    val tempSocket = deviceAddressConnect(adapter, address)
                    synchronized(this) {
                        socket = tempSocket
                        outputStream = tempSocket.outputStream
                    }
                    
                    updateStatus("Status: Connected to glasses")
                    Log.d(TAG, "Bluetooth Connected! Streaming metrics...")
                    
                    // Connected socket keep-alive read loop (notifies us of disconnect)
                    val inputStream = tempSocket.inputStream
                    val buffer = ByteArray(128)
                    while (isRunning.get()) {
                        val read = inputStream.read(buffer)
                        if (read == -1) break
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Connection failed or lost. Retrying in 3 seconds...", e)
                    updateStatus("Status: Reconnecting...")
                    cleanupSocket()
                    try {
                        Thread.sleep(3000)
                    } catch (ie: InterruptedException) {
                        break
                    }
                }
            }
        }
        connectionThread?.start()
    }

    @SuppressLint("MissingPermission")
    private fun deviceAddressConnect(adapter: BluetoothAdapter, address: String): BluetoothSocket {
        val device = adapter.getRemoteDevice(address)
        adapter.cancelDiscovery() // Cancel discovery for optimal connection speed
        val tempSocket = device.createInsecureRfcommSocketToServiceRecord(CUSTOM_UUID)
        tempSocket.connect()
        return tempSocket
    }

    fun sendMetrics(metrics: StravaMetrics) {
        if (!isMockMode) { // Ignore external notifications if in simulator mode
            sendMetricsToSocket(metrics)
        }
    }

    private fun sendMetricsToSocket(metrics: StravaMetrics) {
        writeExecutor.execute {
            synchronized(this) {
                try {
                    val stream = outputStream
                    if (stream != null) {
                        val jsonPayload = String.format(
                            java.util.Locale.US,
                            "{\"distance\":%.2f,\"distanceUnit\":\"%s\",\"time\":\"%s\",\"paceOrSpeed\":\"%s\",\"paceOrSpeedUnit\":\"%s\",\"isRunning\":%b}\n",
                            metrics.distance, metrics.distanceUnit, metrics.time, 
                            metrics.paceOrSpeed, metrics.paceOrSpeedUnit, metrics.isRunning
                        )
                        stream.write(jsonPayload.toByteArray(Charsets.UTF_8))
                        stream.flush()
                        Log.d(TAG, "Sent payload: ${jsonPayload.trim()}")
                    } else {
                        Log.w(TAG, "Cannot send metrics, outputStream is null")
                    }
                } catch (e: IOException) {
                    Log.e(TAG, "Failed to send metrics over Bluetooth", e)
                }
            }
        }
    }

    private fun updateStatus(status: String) {
        val intent = Intent(MainActivity.ACTION_STATUS_UPDATE).apply {
            putExtra(MainActivity.EXTRA_STATUS, status)
        }
        sendBroadcast(intent)
    }

    private fun cleanupSocket() {
        try {
            outputStream?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Error closing output stream", e)
        }
        try {
            socket?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Error closing socket", e)
        }
        outputStream = null
        socket = null
    }

    private fun cleanup() {
        Log.d(TAG, "Cleaning up StravaService resources")
        isRunning.set(false)
        activeInstance = null
        
        mockHandler.removeCallbacks(mockRunnable)
        cleanupSocket()
        
        try {
            connectionThread?.interrupt()
        } catch (e: Exception) {
            Log.w(TAG, "Error interrupting connection thread", e)
        }
        connectionThread = null
        
        try {
            writeExecutor.shutdownNow()
        } catch (e: Exception) {
            Log.w(TAG, "Error shutting down write executor", e)
        }
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy called")
        cleanup()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                CHANNEL_ID,
                "Rokid Strava HUD Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(serviceChannel)
        }
    }

    private fun createNotification(): Notification {
        val notificationIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, notificationIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Rokid Strava HUD")
            .setContentText(if (isMockMode) "Simulating mock Strava workout..." else "Streaming Strava workout metrics to glasses...")
            .setSmallIcon(android.R.drawable.ic_menu_my_calendar)
            .setContentIntent(pendingIntent)
            .build()
    }
}

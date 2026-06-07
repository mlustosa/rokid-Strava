package com.rokid.strava.glasses

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.os.Bundle
import android.util.Log
import androidx.appcompat.app.AppCompatActivity
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStreamReader
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {

    companion object {
        private const val TAG = "StravaGlassesMainActivity"
        // Unique UUID for Strava RFCOMM channel
        private val CUSTOM_UUID = UUID.fromString("8c3e672b-c435-4f06-9a52-cc012f4c3f6b")
    }

    private lateinit var dashboardCanvasView: DashboardCanvasView

    private var serverSocket: BluetoothServerSocket? = null
    private var socket: BluetoothSocket? = null
    
    private var serverThread: Thread? = null
    private val isRunning = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        dashboardCanvasView = findViewById(R.id.dashboard_canvas_view)

        // Initialize display with waiting state
        dashboardCanvasView.updateMetrics(0f, "km", "--:--", "--:--", "", true, false)

        // Start standard Bluetooth server socket thread
        startServerThread()
    }

    private fun startServerThread() {
        isRunning.set(true)
        serverThread = Thread {
            val adapter = BluetoothAdapter.getDefaultAdapter()
            if (adapter == null) {
                Log.e(TAG, "Bluetooth not supported on this device")
                return@Thread
            }

            while (isRunning.get()) {
                try {
                    Log.d(TAG, "Starting Bluetooth server socket on custom UUID...")
                    val tempServerSocket = deviceListen(adapter)
                    serverSocket = tempServerSocket

                    Log.d(TAG, "Waiting for phone to connect...")
                    val activeSocket = tempServerSocket.accept()
                    socket = activeSocket

                    Log.d(TAG, "Phone connected successfully!")
                    updateConnected(true)
                    
                    val reader = BufferedReader(InputStreamReader(activeSocket.inputStream, Charsets.UTF_8))
                    
                    while (isRunning.get()) {
                        val line = reader.readLine() ?: break // Connection closed (EOF)
                        if (line.isNotBlank()) {
                            parseAndDisplayJson(line)
                        }
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "Connection lost or server error. Restarting socket...", e)
                } finally {
                    updateConnected(false)
                    cleanupSockets()
                    try {
                        Thread.sleep(1000)
                    } catch (ie: InterruptedException) {
                        break
                    }
                }
            }
        }
        serverThread?.start()
    }

    @SuppressLint("MissingPermission")
    private fun deviceListen(adapter: BluetoothAdapter): BluetoothServerSocket {
        return adapter.listenUsingInsecureRfcommWithServiceRecord("RokidStravaHUD", CUSTOM_UUID)
    }

    private fun parseAndDisplayJson(jsonStr: String) {
        try {
            val json = org.json.JSONObject(jsonStr)
            val distance = json.getDouble("distance").toFloat()
            val distanceUnit = json.optString("distanceUnit", "km")
            val time = json.getString("time")
            val paceOrSpeed = json.getString("paceOrSpeed")
            val paceOrSpeedUnit = json.optString("paceOrSpeedUnit", "")
            val isRunningActivity = json.optBoolean("isRunning", true)

            runOnUiThread {
                dashboardCanvasView.updateMetrics(
                    distance,
                    distanceUnit,
                    time,
                    paceOrSpeed,
                    paceOrSpeedUnit,
                    isRunningActivity,
                    true
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse JSON string: $jsonStr", e)
        }
    }

    private fun updateConnected(connected: Boolean) {
        runOnUiThread {
            if (!connected) {
                dashboardCanvasView.updateMetrics(0f, "km", "--:--", "--:--", "", true, false)
            } else {
                dashboardCanvasView.updateMetrics(0f, "km", "--:--", "--:--", "", true, true)
            }
        }
    }

    private fun cleanupSockets() {
        try {
            socket?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Error closing client socket", e)
        }
        try {
            serverSocket?.close()
        } catch (e: IOException) {
            Log.w(TAG, "Error closing server socket", e)
        }
        socket = null
        serverSocket = null
    }

    private fun cleanup() {
        isRunning.set(false)
        cleanupSockets()
        try {
            serverThread?.interrupt()
        } catch (e: Exception) {
            Log.w(TAG, "Error interrupting server thread", e)
        }
        serverThread = null
    }

    override fun onDestroy() {
        Log.d(TAG, "onDestroy called")
        cleanup()
        super.onDestroy()
    }
}

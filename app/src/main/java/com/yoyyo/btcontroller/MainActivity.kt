package com.yoyyo.btcontroller

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private val btAdapter: BluetoothAdapter? = BluetoothAdapter.getDefaultAdapter()
    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private lateinit var txtStatus: TextView
    private lateinit var spnDevices: Spinner
    private lateinit var btnRefresh: Button
    private lateinit var btnConnect: Button
    private lateinit var btnDisconnect: Button

    private lateinit var btnModeLine: Button
    private lateinit var btnModeMaze: Button
    private lateinit var btnModeRemote: Button

    private lateinit var btnSpeedMinus: Button
    private lateinit var btnSpeedPlus: Button

    private lateinit var btnForward: Button
    private lateinit var btnBack: Button
    private lateinit var btnLeft: Button
    private lateinit var btnRight: Button
    private lateinit var btnStop: Button

    private val executor = Executors.newSingleThreadExecutor()

    private var devices: List<BluetoothDevice> = emptyList()
    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupActions()

        if (btAdapter == null) {
            toast("Bluetooth no disponible")
            return
        }

        ensurePermissions()
        loadPairedDevices()
    }

    private fun bindViews() {
        txtStatus = findViewById(R.id.txtStatus)
        spnDevices = findViewById(R.id.spnDevices)
        btnRefresh = findViewById(R.id.btnRefresh)
        btnConnect = findViewById(R.id.btnConnect)
        btnDisconnect = findViewById(R.id.btnDisconnect)

        btnModeLine = findViewById(R.id.btnModeLine)
        btnModeMaze = findViewById(R.id.btnModeMaze)
        btnModeRemote = findViewById(R.id.btnModeRemote)

        btnSpeedMinus = findViewById(R.id.btnSpeedMinus)
        btnSpeedPlus = findViewById(R.id.btnSpeedPlus)

        btnForward = findViewById(R.id.btnForward)
        btnBack = findViewById(R.id.btnBack)
        btnLeft = findViewById(R.id.btnLeft)
        btnRight = findViewById(R.id.btnRight)
        btnStop = findViewById(R.id.btnStop)
    }

    private fun setupActions() {
        btnRefresh.setOnClickListener { loadPairedDevices() }
        btnConnect.setOnClickListener { connectSelectedDevice() }
        btnDisconnect.setOnClickListener { disconnect() }

        btnModeLine.setOnClickListener { sendCommand('1') }
        btnModeMaze.setOnClickListener { sendCommand('2') }
        btnModeRemote.setOnClickListener { sendCommand('3') }

        btnSpeedMinus.setOnClickListener { sendCommand('-') }
        btnSpeedPlus.setOnClickListener { sendCommand('+') }

        btnForward.setOnClickListener { sendCommand('F') }
        btnBack.setOnClickListener { sendCommand('B') }
        btnLeft.setOnClickListener { sendCommand('L') }
        btnRight.setOnClickListener { sendCommand('R') }
        btnStop.setOnClickListener { sendCommand('S') }
    }

    private fun ensurePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val connectGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.BLUETOOTH_CONNECT
            ) == PackageManager.PERMISSION_GRANTED
            val scanGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.BLUETOOTH_SCAN
            ) == PackageManager.PERMISSION_GRANTED

            if (!connectGranted || !scanGranted) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(
                        Manifest.permission.BLUETOOTH_CONNECT,
                        Manifest.permission.BLUETOOTH_SCAN
                    ),
                    100
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun loadPairedDevices() {
        if (!isBluetoothEnabled()) return

        devices = btAdapter?.bondedDevices?.toList().orEmpty()
        val names = devices.map { "${it.name} (${it.address})" }

        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            if (names.isNotEmpty()) names else listOf("Sin dispositivos")
        )
        spnDevices.adapter = adapter
    }

    private fun connectSelectedDevice() {
        if (!isBluetoothEnabled()) return
        if (devices.isEmpty()) {
            toast("No hay dispositivos emparejados")
            return
        }

        val index = spnDevices.selectedItemPosition
        val device = devices.getOrNull(index) ?: return

        executor.execute {
            try {
                socket?.close()
                socket = null

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    ContextCompat.checkSelfPermission(
                        this, Manifest.permission.BLUETOOTH_CONNECT
                    ) != PackageManager.PERMISSION_GRANTED
                ) {
                    runOnUiThread { toast("Permiso Bluetooth requerido") }
                    return@execute
                }

                btAdapter?.cancelDiscovery()
                val tmpSocket = device.createRfcommSocketToServiceRecord(sppUuid)
                tmpSocket.connect()

                socket = tmpSocket
                outputStream = tmpSocket.outputStream

                runOnUiThread { setStatusConnected(true) }
            } catch (e: Exception) {
                runOnUiThread {
                    setStatusConnected(false)
                    toast("Error al conectar: ${e.message}")
                }
            }
        }
    }

    private fun disconnect() {
        executor.execute {
            try {
                outputStream?.close()
                socket?.close()
            } catch (_: Exception) {
            } finally {
                outputStream = null
                socket = null
                runOnUiThread { setStatusConnected(false) }
            }
        }
    }

    private fun sendCommand(cmd: Char) {
        if (outputStream == null) {
            toast("No conectado")
            return
        }

        executor.execute {
            try {
                outputStream?.write(cmd.code)
            } catch (e: Exception) {
                runOnUiThread {
                    toast("Error al enviar: ${e.message}")
                    setStatusConnected(false)
                }
            }
        }
    }

    private fun setStatusConnected(connected: Boolean) {
        txtStatus.text = if (connected) {
            getString(R.string.status_connected)
        } else {
            getString(R.string.status_disconnected)
        }
    }

    private fun isBluetoothEnabled(): Boolean {
        if (btAdapter == null) return false
        if (!btAdapter.isEnabled) {
            val enableBt = Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)
            startActivity(enableBt)
            return false
        }
        return true
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}

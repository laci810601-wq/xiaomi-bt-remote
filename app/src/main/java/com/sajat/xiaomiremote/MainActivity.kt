package com.sajat.xiaomiremote

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private var btAdapter: BluetoothAdapter? = null
    private var hidDevice: BluetoothHidDevice? = null
    private var connectedDevice: BluetoothDevice? = null

    private lateinit var tvStatus: TextView
    private lateinit var btnConnect: Button

    // Standard HID Descriptor: Keyboard (ID 1) + Consumer Control (ID 2)
    private val hidDescriptor = byteArrayOf(
        // Report ID 1: Keyboard
        0x05, 0x01, 0x09, 0x06, 0xA1.toByte(), 0x01,
        0x85.toByte(), 0x01,
        0x05, 0x07, 0x19, 0xE0.toByte(), 0x29, 0xE7.toByte(),
        0x15, 0x00, 0x25, 0x01, 0x75, 0x01, 0x95.toByte(), 0x08, 0x81.toByte(), 0x02,
        0x95.toByte(), 0x01, 0x75, 0x08, 0x81.toByte(), 0x01,
        0x95.toByte(), 0x06, 0x75, 0x08, 0x15, 0x00, 0x25, 0x65,
        0x05, 0x07, 0x19, 0x00, 0x29, 0x65, 0x81.toByte(), 0x00,
        0xC0.toByte(),
        // Report ID 2: Consumer Control (TV Remote keys)
        0x05, 0x0C, 0x09, 0x01, 0xA1.toByte(), 0x01,
        0x85.toByte(), 0x02,
        0x15, 0x00, 0x26, 0xFF.toByte(), 0x03,
        0x19, 0x00, 0x2A, 0xFF.toByte(), 0x03,
        0x75, 0x10, 0x95.toByte(), 0x01, 0x81.toByte(), 0x00,
        0xC0.toByte()
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvStatus = findViewById(R.id.tvStatus)
        btnConnect = findViewById(R.id.btnConnect)

        val btManager = getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        btAdapter = btManager.adapter

        checkPermissionsAndInit()
        setupButtons()
    }

    private fun checkPermissionsAndInit() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_ADVERTISE),
                    100
                )
                return
            }
        }
        initHidProfile()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 100 && grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            initHidProfile()
        }
    }

    @SuppressLint("MissingPermission")
    private fun initHidProfile() {
        btAdapter?.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                if (profile == BluetoothProfile.HID_DEVICE) {
                    hidDevice = proxy as BluetoothHidDevice
                    val sdp = BluetoothHidDeviceAppSdpSettings(
                        "Xiaomi Remote",
                        "Custom BT TV Remote",
                        "Sajat",
                        BluetoothHidDevice.SUBCLASS1_COMBO,
                        hidDescriptor
                    )
                    hidDevice?.registerApp(sdp, null, null, Executors.newSingleThreadExecutor(), hidCallback)
                }
            }

            override fun onServiceDisconnected(profile: Int) {
                hidDevice = null
            }
        }, BluetoothProfile.HID_DEVICE)
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            runOnUiThread {
                if (state == BluetoothProfile.STATE_CONNECTED) {
                    connectedDevice = device
                    tvStatus.text = "Csatlakozva: ${device.name ?: "TV"}"
                    tvStatus.setTextColor(Color.parseColor("#69F0AE"))
                    btnConnect.text = "Lecsatlakozás"
                } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                    connectedDevice = null
                    tvStatus.text = "Nincs csatlakoztatva"
                    tvStatus.setTextColor(Color.parseColor("#FF5252"))
                    btnConnect.text = "Csatlakozás"
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun setupButtons() {
        btnConnect.setOnClickListener {
            if (connectedDevice != null) {
                hidDevice?.disconnect(connectedDevice)
                return@setOnClickListener
            }
            val bonded = btAdapter?.bondedDevices?.toList() ?: emptyList()
            if (bonded.isEmpty()) {
                Toast.makeText(this, "Előbb párosítsd a TV-t a telefon Bluetooth menüjében!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            val names = bonded.map { it.name ?: it.address }.toTypedArray()
            AlertDialog.Builder(this)
                .setTitle("Válaszd ki a TV-t")
                .setItems(names) { _, which ->
                    hidDevice?.connect(bonded[which])
                }
                .show()
        }

        // Navigáció (Keyboard HID codes)
        findViewById<Button>(R.id.btnUp).setOnClickListener { sendKey(0x52) }
        findViewById<Button>(R.id.btnDown).setOnClickListener { sendKey(0x51) }
        findViewById<Button>(R.id.btnLeft).setOnClickListener { sendKey(0x50) }
        findViewById<Button>(R.id.btnRight).setOnClickListener { sendKey(0x4F) }
        findViewById<Button>(R.id.btnOk).setOnClickListener { sendKey(0x28) }

        // Consumer Control (TV vezérlő kódok)
        findViewById<Button>(R.id.btnPower).setOnClickListener { sendConsumer(0x0030) }
        findViewById<Button>(R.id.btnHome).setOnClickListener { sendConsumer(0x0223) }
        findViewById<Button>(R.id.btnBack).setOnClickListener { sendConsumer(0x0224) }
        findViewById<Button>(R.id.btnInput).setOnClickListener { sendConsumer(0x01BB) }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { sendConsumer(0x0065) }

        // Netflix és YouTube gyorsindítás (Android TV billentyűkombinációk)
        findViewById<Button>(R.id.btnNetflix).setOnClickListener { sendKeyWithMod(0x04, 0x11) } // Alt+N / App launch
        findViewById<Button>(R.id.btnYoutube).setOnClickListener { sendKeyWithMod(0x04, 0x1C) } // Alt+Y / App launch
    }

    @SuppressLint("MissingPermission")
    private fun sendKey(keyCode: Int) {
        val dev = connectedDevice ?: return
        hidDevice?.sendReport(dev, 1, byteArrayOf(0, 0, keyCode.toByte(), 0, 0, 0, 0, 0))
        hidDevice?.sendReport(dev, 1, byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0))
    }

    @SuppressLint("MissingPermission")
    private fun sendKeyWithMod(modifier: Int, keyCode: Int) {
        val dev = connectedDevice ?: return
        hidDevice?.sendReport(dev, 1, byteArrayOf(modifier.toByte(), 0, keyCode.toByte(), 0, 0, 0, 0, 0))
        hidDevice?.sendReport(dev, 1, byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0))
    }

    @SuppressLint("MissingPermission")
    private fun sendConsumer(usageId: Int) {
        val dev = connectedDevice ?: return
        val low = (usageId and 0xFF).toByte()
        val high = ((usageId shr 8) and 0xFF).toByte()
        hidDevice?.sendReport(dev, 2, byteArrayOf(low, high))
        hidDevice?.sendReport(dev, 2, byteArrayOf(0, 0))
    }
}

package com.example.phonepad

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Dialog
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.bluetooth.BluetoothDevice
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView

class MainActivity : Activity() {

    private lateinit var pad: HidGamepad
    private lateinit var status: TextView
    private lateinit var statusDot: GradientDrawable

    // Mode kursor
    private lateinit var root: ViewGroup
    private lateinit var trackpad: TrackpadView
    private lateinit var exitButton: PadButtonView
    private var cursorMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContentView(R.layout.activity_main)

        // Status: teks + titik berwarna (hijau = terhubung, kuning = siap/proses, merah = masalah)
        status = findViewById(R.id.status)
        statusDot = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(dp(9), dp(9))
        }
        status.compoundDrawablePadding = dp(8)
        status.setCompoundDrawablesRelativeWithIntrinsicBounds(statusDot, null, null, null)
        showStatus("Starting Bluetooth…")

        pad = HidGamepad(this) { text -> runOnUiThread { showStatus(text) } }

        // Tombol bulat berwarna (A/B/X/Y mengikuti tata letak dan warna Xbox)
        bind(R.id.btnA, "A", HidGamepad.Btn.A, accent = Palette.GREEN)
        bind(R.id.btnB, "B", HidGamepad.Btn.B, accent = Palette.RED)
        bind(R.id.btnX, "X", HidGamepad.Btn.X, accent = Palette.BLUE)
        bind(R.id.btnY, "Y", HidGamepad.Btn.Y, accent = Palette.YELLOW)

        // Tombol pil
        bind(R.id.btnL1, "L1", HidGamepad.Btn.L1, round = false)
        bind(R.id.btnL2, "L2", HidGamepad.Btn.L2, round = false)
        bind(R.id.btnR1, "R1", HidGamepad.Btn.R1, round = false)
        bind(R.id.btnR2, "R2", HidGamepad.Btn.R2, round = false)
        bind(R.id.btnSelect, "Select", HidGamepad.Btn.SELECT, round = false)
        bind(R.id.btnStart, "Start", HidGamepad.Btn.START, round = false)

        findViewById<JoystickView>(R.id.stickLeft).onMove = { x, y -> pad.setLeftStick(x, y) }
        val dpad = findViewById<DpadView>(R.id.dpad)
        dpad.onHat = { pad.setHat(it) }

        // Mode kursor: seluruh layar jadi trackpad, tombol disembunyikan sampai kamu menekan "Keluar"
        root = findViewById(R.id.root)
        trackpad = findViewById(R.id.trackpad)
        findViewById<PadButtonView>(R.id.btnCursor).apply {
            label = "Kursor"
            round = false
            onChange = { pressed -> if (!pressed) enterCursorMode() } // masuk saat jari dilepas
        }
        exitButton = findViewById<PadButtonView>(R.id.btnExitCursor).apply {
            label = "Keluar"
            round = false
            accent = Palette.RED
            onChange = { pressed -> if (!pressed) exitCursorMode() }
        }
        trackpad.onMove = { dx, dy -> pad.moveMouse(dx, dy) }
        trackpad.onMouseClick = { button -> pad.clickMouse(button) }
        trackpad.onHold = { pressed -> pad.setMouseButton(0, pressed) }

        findViewById<Button>(R.id.btnConnect).setOnClickListener { showDeviceDialog() }
        findViewById<Button>(R.id.btnVisible).setOnClickListener {
            val intent = Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, 120)
            startActivity(intent)
        }

        ensurePermissionThenStart()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun showStatus(text: String) {
        status.text = text
        statusDot.setColor(statusColor(text))
    }

    /** Warna titik status, ditebak dari awal kalimat status. */
    private fun statusColor(text: String): Int = when {
        text.startsWith("Connected") -> Palette.GREEN
        text.startsWith("Disconnected") -> Palette.TEXT_DIM
        text.startsWith("Connect to") ||
                text.startsWith("Connecting") ||
                text.startsWith("Starting") ||
                text.startsWith("Not ready") -> Palette.YELLOW
        else -> Palette.RED
    }

    private fun bind(id: Int, label: String, bit: Int, round: Boolean = true, accent: Int = 0) {
        findViewById<PadButtonView>(id).apply {
            this.label = label
            this.round = round
            this.accent = accent
            onChange = { pressed -> pad.setButton(bit, pressed) }
        }
    }

    private fun enterCursorMode() {
        if (cursorMode) return
        cursorMode = true
        pad.setHat(0)
        pad.setLeftStick(0f, 0f)
        setControlsVisible(false)
        trackpad.visibility = View.VISIBLE
        exitButton.visibility = View.VISIBLE
    }

    private fun exitCursorMode() {
        if (!cursorMode) return
        cursorMode = false
        pad.setMouseButton(0, false)
        pad.setMouseButton(1, false)
        exitButton.visibility = View.GONE
        trackpad.visibility = View.GONE
        setControlsVisible(true)
    }

    /** Tampilkan atau sembunyikan semua kontrol, kecuali trackpad layar penuh dan tombol Keluar. */
    private fun setControlsVisible(visible: Boolean) {
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            if (child !== trackpad && child !== exitButton) {
                child.visibility = if (visible) View.VISIBLE else View.INVISIBLE
            }
        }
    }

    private fun ensurePermissionThenStart() {
        val needsRuntimePermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        if (needsRuntimePermission) {
            requestPermissions(arrayOf(Manifest.permission.BLUETOOTH_CONNECT), REQUEST_BT)
        } else {
            pad.start()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_BT) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                pad.start()
            } else {
                showStatus("Bluetooth permission denied")
            }
        }
    }

    /** Popup pilih tablet: kartu gelap bersudut bulat, satu baris per perangkat yang sudah di-pairing. */
    @SuppressLint("MissingPermission")
    private fun showDeviceDialog() {
        val devices = pad.bondedDevices()
        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (device in devices) {
            val rowParams = LinearLayout.LayoutParams(MATCH, WRAP).apply { bottomMargin = dp(8) }
            list.addView(deviceRow(device) {
                dialog.dismiss()
                pad.connect(device)
            }, rowParams)
        }
        val scroll = ScrollView(this).apply {
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(list)
        }

        val cancel = label("Batal", 13f, Palette.TEXT).apply {
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(9), dp(22), dp(9))
            background = ripple(rounded(Palette.SURFACE_LO, 18, Palette.OUTLINE))
            isClickable = true
            setOnClickListener { dialog.dismiss() }
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(16))
            background = rounded(Palette.SURFACE, 22, Palette.OUTLINE)

            addView(label("Pilih tablet", 18f, Palette.TEXT, bold = true))
            addView(
                label("Perangkat yang sudah di-pairing", 12f, Palette.TEXT_DIM),
                LinearLayout.LayoutParams(WRAP, WRAP).apply {
                    topMargin = dp(2)
                    bottomMargin = dp(14)
                }
            )
            if (devices.isEmpty()) {
                addView(
                    label(
                        "Belum ada perangkat yang di-pairing.\nTekan Pairing, lalu pasangkan dari tablet.",
                        13f, Palette.TEXT_DIM
                    ).apply {
                        gravity = Gravity.CENTER
                        setPadding(dp(8), dp(12), dp(8), dp(20))
                    }
                )
            } else {
                // Lebih dari 3 perangkat: daftar bisa digulir
                addView(scroll, LinearLayout.LayoutParams(MATCH, if (devices.size > 3) dp(236) else WRAP))
            }
            addView(cancel, LinearLayout.LayoutParams(WRAP, WRAP).apply {
                gravity = Gravity.END
                topMargin = dp(8)
            })
        }

        dialog.setContentView(card)
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setLayout(dp(360), WRAP)
        }
        dialog.show()
    }

    /** Satu baris perangkat: lingkaran berisi huruf pertama, nama, alamat, dan tanda panah. */
    @SuppressLint("MissingPermission")
    private fun deviceRow(device: BluetoothDevice, onPick: () -> Unit): View {
        val name = device.name ?: device.address
        val avatar = label(name.firstOrNull()?.uppercase() ?: "?", 16f, Palette.ON_ACCENT, bold = true).apply {
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Palette.ACCENT)
            }
        }
        val texts = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(label(name, 15f, Palette.TEXT).apply {
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            })
            addView(label(device.address, 11f, Palette.TEXT_DIM))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(14), dp(10))
            background = ripple(rounded(Palette.SURFACE_HI, 14, Palette.OUTLINE))
            isClickable = true
            setOnClickListener { onPick() }
            addView(avatar, LinearLayout.LayoutParams(dp(38), dp(38)))
            addView(texts, LinearLayout.LayoutParams(0, WRAP, 1f).apply { marginStart = dp(12) })
            addView(label("\u203A", 22f, Palette.TEXT_DIM))
        }
    }

    private fun label(content: String, sizeSp: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = content
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
            setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        }

    private fun rounded(color: Int, radiusDp: Int, strokeColor: Int = 0): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (strokeColor != 0) setStroke(dp(1), strokeColor)
        }

    private fun ripple(content: GradientDrawable): RippleDrawable =
        RippleDrawable(ColorStateList.valueOf(Color.argb(0x44, 255, 255, 255)), content, null)

    @Suppress("DEPRECATION")
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        }
    }

    override fun onDestroy() {
        pad.stop()
        super.onDestroy()
    }

    private companion object {
        const val REQUEST_BT = 1
        const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
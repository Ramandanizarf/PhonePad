package com.example.phonepad

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHidDevice
import android.bluetooth.BluetoothHidDeviceAppSdpSettings
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import android.os.Looper
import kotlin.math.roundToInt

/**
 * Membuat HP ini terdaftar sebagai perangkat Bluetooth HID bertipe "Gamepad".
 * Tablet akan melihatnya sebagai gamepad sungguhan, jadi tidak perlu app di tablet.
 *
 * Alur singkat:
 *  1. start()    -> minta layanan HID Device dari Android, lalu registerApp()
 *  2. connect()  -> sambungkan ke tablet yang sudah di-pairing
 *  3. setButton / setHat / setLeftStick -> ubah state, lalu laporan (report) dikirim ke tablet
 */
@SuppressLint("MissingPermission") // izin BLUETOOTH_CONNECT sudah diminta di MainActivity
class HidGamepad(
    private val context: Context,
    private val onStatus: (String) -> Unit
) {

    /**
     * Nomor tombol (urutan bit) di laporan HID.
     *
     * Urutan ini mengikuti aturan pemetaan Android untuk HID gamepad generik:
     * tombol ke-1 = A, ke-2 = B, ke-4 = X, ke-5 = Y, dst. Bit 2 dan 5 sengaja
     * dikosongkan karena Android tidak memakainya. Kalau di tablet ada tombol yang
     * tertukar, ubah angka di sini.
     */
    object Btn {
        const val A = 0
        const val B = 1
        const val X = 3
        const val Y = 4
        const val L1 = 6
        const val R1 = 7
        const val L2 = 8
        const val R2 = 9
        const val SELECT = 10
        const val START = 11
        const val MODE = 12
        const val THUMBL = 13
        const val THUMBR = 14
    }

    private val adapter: BluetoothAdapter? =
        context.getSystemService(BluetoothManager::class.java)?.adapter

    private var hid: BluetoothHidDevice? = null
    private var host: BluetoothDevice? = null
    private var registered = false

    // State gamepad saat ini
    private var buttons = 0   // bit 0..14 = tombol 1..15
    private var hat = 0       // 0 = netral, 1..8 = utara, timur laut, timur, ... (searah jarum jam)
    private var lx = 128      // stik kiri X (0..255, tengah = 128)
    private var ly = 128      // stik kiri Y
    private var rx = 128      // stik kanan X (belum dipakai di layar, tetap di tengah)
    private var ry = 128      // stik kanan Y

    // State mouse (mode kursor)
    private var mouseButtons = 0 // bit 0 = kiri, 1 = kanan, 2 = tengah
    private var mouseDx = 0
    private var mouseDy = 0
    private var accX = 0f        // sisa pecahan piksel supaya gerakan halus tidak hilang
    private var accY = 0f
    private var padDirty = false
    private var mouseDirty = false

    // Gabungkan banyak perubahan jadi satu kiriman (maks ~120x per detik)
    private val handler = Handler(Looper.getMainLooper())
    private var sendPending = false
    private val flush = Runnable {
        sendPending = false
        sendNow()
    }

    private val hidCallback = object : BluetoothHidDevice.Callback() {
        override fun onAppStatusChanged(pluggedDevice: BluetoothDevice?, registered: Boolean) {
            this@HidGamepad.registered = registered
            if (registered) {
                onStatus("Connect to device")
            } else {
                onStatus("Gamepad unregistered")
            }
        }

        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            when (state) {
                BluetoothProfile.STATE_CONNECTING -> onStatus("Connecting…")
                BluetoothProfile.STATE_CONNECTED -> {
                    host = device
                    onStatus("Connected to ${device.name ?: device.address}")
                    push()
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    if (host == device) host = null
                    onStatus("Disconnected")
                }
            }
        }
    }

    private val serviceListener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hid = proxy as BluetoothHidDevice
                register()
            }
        }

        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.HID_DEVICE) {
                hid = null
                registered = false
                host = null
                onStatus("HID service lost")
            }
        }
    }

    // ---------------------------------------------------------------- siklus hidup

    fun start() {
        val a = adapter
        if (a == null) {
            onStatus("No Bluetooth on this device")
            return
        }
        if (!a.isEnabled) {
            onStatus("Bluetooth is off. Turn it on and reopen the app")
            return
        }
        val ok = a.getProfileProxy(context, serviceListener, BluetoothProfile.HID_DEVICE)
        if (!ok) onStatus("This phone does not support HID Device")
    }

    fun stop() {
        handler.removeCallbacks(flush)
        try {
            host?.let { hid?.disconnect(it) }
            hid?.unregisterApp()
        } catch (_: Exception) {
        }
        hid?.let { adapter?.closeProfileProxy(BluetoothProfile.HID_DEVICE, it) }
        hid = null
        host = null
        registered = false
    }

    private fun register() {
        val sdp = BluetoothHidDeviceAppSdpSettings(
            "PhonePad",
            "Phone as gamepad",
            "PhonePad",
            BluetoothHidDevice.SUBCLASS2_GAMEPAD,
            DESCRIPTOR
        )
        val ok = hid?.registerApp(sdp, null, null, context.mainExecutor, hidCallback) ?: false
        if (!ok) {
            onStatus("Registration failed. Close other HID apps")
        }
    }

    // ---------------------------------------------------------------- koneksi

    fun bondedDevices(): List<BluetoothDevice> = adapter?.bondedDevices?.toList() ?: emptyList()

    fun connect(device: BluetoothDevice) {
        if (!registered) {
            onStatus("Not ready yet, try again")
            return
        }
        val ok = hid?.connect(device) ?: false
        if (!ok) onStatus("Couldn't connect to ${device.name ?: device.address}")
    }

    // ---------------------------------------------------------------- input

    fun setButton(bit: Int, pressed: Boolean) {
        buttons = if (pressed) buttons or (1 shl bit) else buttons and (1 shl bit).inv()
        push()
    }

    /** value: 0 = netral, 1..8 = arah (1 = atas, 3 = kanan, 5 = bawah, 7 = kiri). */
    fun setHat(value: Int) {
        hat = value
        push()
    }

    /** x, y dalam rentang -1..1 (y positif = ke bawah). */
    fun setLeftStick(x: Float, y: Float) {
        lx = toAxis(x)
        ly = toAxis(y)
        push()
    }

    /** Tombol mouse: 0 = kiri, 1 = kanan, 2 = tengah. */
    fun setMouseButton(bit: Int, pressed: Boolean) {
        mouseButtons = if (pressed) mouseButtons or (1 shl bit) else mouseButtons and (1 shl bit).inv()
        pushMouse()
    }

    /** Klik singkat (tekan lalu lepas). */
    fun clickMouse(bit: Int) {
        setMouseButton(bit, true)
        handler.postDelayed({ setMouseButton(bit, false) }, 50)
    }

    /** Gerak kursor relatif, dalam piksel layar HP (dikali MOUSE_SENSITIVITY). */
    fun moveMouse(dx: Float, dy: Float) {
        if (host == null) return
        accX += dx * MOUSE_SENSITIVITY
        accY += dy * MOUSE_SENSITIVITY
        val ix = accX.toInt()
        val iy = accY.toInt()
        if (ix == 0 && iy == 0) return
        accX -= ix
        accY -= iy
        mouseDx += ix
        mouseDy += iy
        pushMouse()
    }

    private fun toAxis(v: Float): Int =
        ((v.coerceIn(-1f, 1f) + 1f) * 127.5f).roundToInt().coerceIn(0, 255)

    private fun push() {
        padDirty = true
        schedule()
    }

    private fun pushMouse() {
        mouseDirty = true
        schedule()
    }

    private fun schedule() {
        if (sendPending) return
        sendPending = true
        handler.postDelayed(flush, 8)
    }

    private fun sendNow() {
        val device = host ?: return
        val h = hid ?: return
        if (padDirty) {
            padDirty = false
            h.sendReport(device, REPORT_ID, buildReport())
        }
        if (mouseDirty) {
            // Satu laporan mouse hanya bisa membawa gerak -127..127
            val dx = mouseDx.coerceIn(-127, 127)
            val dy = mouseDy.coerceIn(-127, 127)
            mouseDx -= dx
            mouseDy -= dy
            h.sendReport(
                device,
                REPORT_ID_MOUSE,
                byteArrayOf(mouseButtons.toByte(), dx.toByte(), dy.toByte())
            )
            // Kalau masih ada sisa gerakan, kirim di putaran berikutnya
            if (mouseDx != 0 || mouseDy != 0) schedule() else mouseDirty = false
        }
    }

    /** 7 byte: [tombol 0-7][tombol 8-14 + pad][hat + pad][X][Y][Z][Rz] */
    private fun buildReport(): ByteArray = byteArrayOf(
        (buttons and 0xFF).toByte(),
        ((buttons shr 8) and 0x7F).toByte(),
        (hat and 0x0F).toByte(),
        lx.toByte(),
        ly.toByte(),
        rx.toByte(),
        ry.toByte()
    )

    companion object {
        private const val REPORT_ID = 1
        private const val REPORT_ID_MOUSE = 2

        /** Makin besar, makin jauh kursor bergerak untuk geseran jari yang sama. */
        private const val MOUSE_SENSITIVITY = 1.8f

        private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

        /**
         * Report descriptor: "kamus" yang memberi tahu tablet bentuk data gamepad ini.
         * Isinya dua perangkat dalam satu:
         *  - Gamepad (report 1): 15 tombol, 1 hat switch (D-pad), 4 sumbu (stik kiri X/Y, kanan Z/Rz).
         *  - Mouse   (report 2): 3 tombol + gerak relatif X/Y, dipakai untuk mode kursor.
         */
        private val DESCRIPTOR = bytes(
            0x05, 0x01,             // Usage Page (Generic Desktop)
            0x09, 0x05,             // Usage (Game Pad)
            0xA1, 0x01,             // Collection (Application)
            0x85, REPORT_ID,        //   Report ID

            // --- 15 tombol + 1 bit pengisi
            0x05, 0x09,             //   Usage Page (Button)
            0x19, 0x01,             //   Usage Minimum (1)
            0x29, 0x0F,             //   Usage Maximum (15)
            0x15, 0x00,             //   Logical Minimum (0)
            0x25, 0x01,             //   Logical Maximum (1)
            0x75, 0x01,             //   Report Size (1)
            0x95, 0x0F,             //   Report Count (15)
            0x81, 0x02,             //   Input (Data, Variable, Absolute)
            0x75, 0x01,             //   Report Size (1)
            0x95, 0x01,             //   Report Count (1)
            0x81, 0x03,             //   Input (Constant) -> pengisi

            // --- D-pad (hat switch), 4 bit + 4 bit pengisi
            0x05, 0x01,             //   Usage Page (Generic Desktop)
            0x09, 0x39,             //   Usage (Hat switch)
            0x15, 0x01,             //   Logical Minimum (1)
            0x25, 0x08,             //   Logical Maximum (8)
            0x35, 0x00,             //   Physical Minimum (0)
            0x46, 0x3B, 0x01,       //   Physical Maximum (315)
            0x65, 0x14,             //   Unit (derajat)
            0x75, 0x04,             //   Report Size (4)
            0x95, 0x01,             //   Report Count (1)
            0x81, 0x42,             //   Input (Data, Variable, Absolute, Null state)
            0x65, 0x00,             //   Unit (none)
            0x75, 0x04,             //   Report Size (4)
            0x95, 0x01,             //   Report Count (1)
            0x81, 0x03,             //   Input (Constant) -> pengisi

            // --- 4 sumbu analog, masing-masing 8 bit (0..255)
            0x05, 0x01,             //   Usage Page (Generic Desktop)
            0x09, 0x01,             //   Usage (Pointer)
            0xA1, 0x00,             //   Collection (Physical)
            0x09, 0x30,             //     Usage (X)
            0x09, 0x31,             //     Usage (Y)
            0x09, 0x32,             //     Usage (Z)
            0x09, 0x35,             //     Usage (Rz)
            0x15, 0x00,             //     Logical Minimum (0)
            0x26, 0xFF, 0x00,       //     Logical Maximum (255)
            0x75, 0x08,             //     Report Size (8)
            0x95, 0x04,             //     Report Count (4)
            0x81, 0x02,             //     Input (Data, Variable, Absolute)
            0xC0,                   //   End Collection (Physical)

            0xC0,                   // End Collection (Application)

            // --- Mouse relatif (mode kursor): 3 tombol + gerak X/Y
            0x05, 0x01,             // Usage Page (Generic Desktop)
            0x09, 0x02,             // Usage (Mouse)
            0xA1, 0x01,             // Collection (Application)
            0x85, REPORT_ID_MOUSE,  //   Report ID
            0x09, 0x01,             //   Usage (Pointer)
            0xA1, 0x00,             //   Collection (Physical)
            0x05, 0x09,             //     Usage Page (Button)
            0x19, 0x01,             //     Usage Minimum (1)
            0x29, 0x03,             //     Usage Maximum (3)
            0x15, 0x00,             //     Logical Minimum (0)
            0x25, 0x01,             //     Logical Maximum (1)
            0x75, 0x01,             //     Report Size (1)
            0x95, 0x03,             //     Report Count (3)
            0x81, 0x02,             //     Input (Data, Variable, Absolute)
            0x75, 0x05,             //     Report Size (5)
            0x95, 0x01,             //     Report Count (1)
            0x81, 0x03,             //     Input (Constant) -> pengisi
            0x05, 0x01,             //     Usage Page (Generic Desktop)
            0x09, 0x30,             //     Usage (X)
            0x09, 0x31,             //     Usage (Y)
            0x15, 0x81,             //     Logical Minimum (-127)
            0x25, 0x7F,             //     Logical Maximum (127)
            0x75, 0x08,             //     Report Size (8)
            0x95, 0x02,             //     Report Count (2)
            0x81, 0x06,             //     Input (Data, Variable, Relative)
            0xC0,                   //   End Collection (Physical)
            0xC0                    // End Collection (Application)
        )
    }
}
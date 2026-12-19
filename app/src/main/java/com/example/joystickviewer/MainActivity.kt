package com.example.joystickviewer

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.CheckBox
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private val shizukuPermCode = 7421

    private lateinit var shizukuStatus: TextView
    private lateinit var overlayStatus: TextView
    private lateinit var calibrationView: CalibrationView

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == shizukuPermCode) refreshShizukuStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        shizukuStatus = findViewById(R.id.shizukuStatus)
        overlayStatus = findViewById(R.id.overlayStatus)
        calibrationView = findViewById(R.id.calibrationView)

        val metrics = resources.displayMetrics
        calibrationView.screenW = metrics.widthPixels
        calibrationView.screenH = metrics.heightPixels
        calibrationView.centerX = if (Prefs.getCenterX(this) >= 0) Prefs.getCenterX(this).toFloat() else metrics.widthPixels * 0.15f
        calibrationView.centerY = if (Prefs.getCenterY(this) >= 0) Prefs.getCenterY(this).toFloat() else metrics.heightPixels * 0.75f
        calibrationView.radius = Prefs.getRadius(this).toFloat()
        calibrationView.highlightPct = Prefs.getHighlightPct(this)
        calibrationView.onCenterChanged = { x, y -> Prefs.setCenter(this, x.toInt(), y.toInt()) }

        findViewById<Button>(R.id.btnRequestShizuku).setOnClickListener { requestShizuku() }
        findViewById<Button>(R.id.btnRequestOverlay).setOnClickListener { requestOverlayPermission() }
        findViewById<Button>(R.id.btnCalibrate).setOnClickListener { startOverlay(calibrate = true) }
        findViewById<Button>(R.id.btnStart).setOnClickListener { startOverlay(calibrate = false) }
        findViewById<Button>(R.id.btnStop).setOnClickListener { stopOverlay() }

        val seekRadius = findViewById<SeekBar>(R.id.seekRadius)
        seekRadius.progress = Prefs.getRadius(this)
        seekRadius.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                val r = progress.coerceAtLeast(10)
                Prefs.setRadius(this@MainActivity, r)
                calibrationView.radius = r.toFloat()
                calibrationView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        val seekHighlight = findViewById<SeekBar>(R.id.seekHighlight)
        seekHighlight.progress = Prefs.getHighlightPct(this)
        seekHighlight.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                Prefs.setHighlightPct(this@MainActivity, progress)
                calibrationView.highlightPct = progress
                calibrationView.invalidate()
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })

        findViewById<CheckBox>(R.id.chkSwap).apply {
            isChecked = Prefs.getSwapAxes(this@MainActivity)
            setOnCheckedChangeListener { _, checked -> Prefs.setSwapAxes(this@MainActivity, checked) }
        }
        findViewById<CheckBox>(R.id.chkInvertX).apply {
            isChecked = Prefs.getInvertX(this@MainActivity)
            setOnCheckedChangeListener { _, checked -> Prefs.setInvertX(this@MainActivity, checked) }
        }
        findViewById<CheckBox>(R.id.chkInvertY).apply {
            isChecked = Prefs.getInvertY(this@MainActivity)
            setOnCheckedChangeListener { _, checked -> Prefs.setInvertY(this@MainActivity, checked) }
        }

        Shizuku.addRequestPermissionResultListener(permissionListener)
    }

    override fun onResume() {
        super.onResume()
        refreshShizukuStatus()
        refreshOverlayStatus()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    @SuppressLint("SetTextI18n")
    private fun refreshShizukuStatus() {
        val text: String
        if (!Shizuku.pingBinder()) {
            text = "Shizuku: not running. Install/start the Shizuku app first."
        } else {
            val granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            text = if (granted) "Shizuku: permission granted" else "Shizuku: running, permission not granted yet"
        }
        shizukuStatus.text = text
    }

    private fun requestShizuku() {
        if (!Shizuku.pingBinder()) {
            Toast.makeText(this, "Shizuku isn't running. Open the Shizuku app and start its service first.", Toast.LENGTH_LONG).show()
            return
        }
        if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
            refreshShizukuStatus()
            return
        }
        Shizuku.requestPermission(shizukuPermCode)
    }

    @SuppressLint("SetTextI18n")
    private fun refreshOverlayStatus() {
        val granted = Settings.canDrawOverlays(this)
        overlayStatus.text = if (granted) "Overlay permission: granted" else "Overlay permission: not granted"
    }

    private fun requestOverlayPermission() {
        if (Settings.canDrawOverlays(this)) {
            refreshOverlayStatus()
            return
        }
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        startActivity(intent)
    }

    private fun startOverlay(calibrate: Boolean) {
        if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Grant Shizuku permission first.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Grant overlay permission first.", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(this, OverlayService::class.java)
            .putExtra(OverlayService.EXTRA_CALIBRATE, calibrate)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        val msg = if (calibrate)
            "Switch to eFootball — drag the ring onto its joystick, then tap \"Done positioning\"."
        else
            "Overlay started — switch to eFootball now."
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
    }

    private fun stopOverlay() {
        stopService(Intent(this, OverlayService::class.java))
    }
}

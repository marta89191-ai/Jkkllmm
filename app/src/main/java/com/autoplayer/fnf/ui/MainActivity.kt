package com.autoplayer.fnf.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.autoplayer.fnf.Prefs
import com.autoplayer.fnf.databinding.ActivityMainBinding
import com.autoplayer.fnf.service.AutoTapService
import com.autoplayer.fnf.service.CalibrationOverlayService
import com.autoplayer.fnf.service.ScreenCaptureService

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
            if (res.resultCode != RESULT_OK || res.data == null) {
                toast("Permiso de captura denegado")
                return@registerForActivityResult
            }
            val intent = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, res.resultCode)
                putExtra(ScreenCaptureService.EXTRA_DATA, res.data)
            }
            ContextCompat.startForegroundService(this, intent)
            updateStatus()
        }

    private val notifLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.btnAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        binding.btnOverlay.setOnClickListener { requestOverlay() }
        binding.btnCalibrate.setOnClickListener { startCalibration() }
        binding.btnStart.setOnClickListener { startAutoPlay() }
        binding.btnStop.setOnClickListener { stopAutoPlay() }

        maybeRequestNotifications()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun requestOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName"),
                )
            )
        } else {
            toast("Permiso de overlay ya concedido")
        }
    }

    private fun startCalibration() {
        if (!Settings.canDrawOverlays(this)) {
            toast("Primero concede el permiso de overlay (paso 2)")
            return
        }
        startService(Intent(this, CalibrationOverlayService::class.java))
        toast("Abre FNF y alinea los 4 puntos sobre tus flechas")
        moveTaskToBack(true)
    }

    private fun startAutoPlay() {
        if (!AutoTapService.isRunning) {
            toast("Activa el servicio de accesibilidad (paso 1)")
            return
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    private fun stopAutoPlay() {
        startService(
            Intent(this, ScreenCaptureService::class.java)
                .setAction(ScreenCaptureService.ACTION_STOP)
        )
        updateStatus()
    }

    private fun updateStatus() {
        val acc = if (AutoTapService.isRunning) "ON" else "OFF"
        val overlay = if (Settings.canDrawOverlays(this)) "ON" else "OFF"
        val cal = if (Prefs.isCalibrated(this)) "sí" else "no (usando valores por defecto)"
        val run = if (ScreenCaptureService.running) "ACTIVO" else "detenido"
        binding.status.text = buildString {
            append("Accesibilidad: ").append(acc).append('\n')
            append("Overlay: ").append(overlay).append('\n')
            append("Calibrado: ").append(cal).append('\n')
            append("Auto-juego: ").append(run)
        }
    }

    private fun maybeRequestNotifications() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

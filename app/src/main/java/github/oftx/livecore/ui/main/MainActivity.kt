package github.oftx.livecore.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.SurfaceHolder
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.R as MaterialR
import com.pedro.encoder.input.video.CameraHelper
import com.pedro.library.rtmp.RtmpCamera2
import github.oftx.livecore.R
import github.oftx.livecore.databinding.ActivityMainBinding
import github.oftx.livecore.streaming.abstraction.ConnectionState
import github.oftx.livecore.ui.settings.SettingsActivity
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), SurfaceHolder.Callback {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private var rtmpCamera2: RtmpCamera2? = null
    private val tag = "MainActivity"

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.CAMERA] != true ||
            permissions[Manifest.permission.RECORD_AUDIO] != true) {
            Toast.makeText(this, "需要相机和麦克风权限", Toast.LENGTH_SHORT).show()
        } else {
            if (binding.openGlView.holder.surface.isValid) {
                startPreview()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        rtmpCamera2 = RtmpCamera2(binding.openGlView, viewModel)
        binding.openGlView.holder.addCallback(this)

        setupStatusBar()
        handleWindowInsets()
        requestPermissions()
        setupClickListeners()
        observeUiState()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 这个回调现在只在屏幕旋转时触发
        stopPreview()
        startPreview()
        setupStatusBar()
    }

    override fun onResume() {
        super.onResume()
        if (!hasPermissions()) {
            requestPermissions()
        }
    }

    override fun onPause() {
        super.onPause()
        stopPreview()
        if (rtmpCamera2?.isStreaming == true) {
            rtmpCamera2?.stopStream()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        binding.openGlView.holder.removeCallback(this)
        if (rtmpCamera2?.isStreaming == true) rtmpCamera2?.stopStream()
        if (rtmpCamera2?.isOnPreview == true) rtmpCamera2?.stopPreview()
    }

    private fun startPreview() {
        if (rtmpCamera2?.isOnPreview == false && hasPermissions()) {
            val facing = rtmpCamera2?.cameraFacing ?: CameraHelper.Facing.BACK
            rtmpCamera2?.startPreview(facing, 1280, 720)
        }
    }

    private fun stopPreview() {
        if (rtmpCamera2?.isOnPreview == true) {
            rtmpCamera2?.stopPreview()
        }
    }

    private fun toggleStreaming() {
        viewModel.onStreamingToggled(rtmpCamera2?.isStreaming == true)
        if (rtmpCamera2?.isStreaming == true) {
            rtmpCamera2?.stopStream()
        } else {
            lifecycleScope.launch {
                val params = viewModel.getStreamingParameters() ?: return@launch
                val (url, resolution, bitrates) = params
                val (width, height) = resolution
                val (videoBitrate, audioBitrate) = bitrates
                val orientation = CameraHelper.getCameraOrientation(this@MainActivity)

                rtmpCamera2?.prepareVideo(width, height, 30, videoBitrate, orientation)
                rtmpCamera2?.prepareAudio(audioBitrate, 44100, true)
                rtmpCamera2?.startStream(url)
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        Log.d(tag, "Surface created")
        startPreview()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Log.d(tag, "Surface destroyed")
        stopPreview()
    }

    private fun hasPermissions(): Boolean = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun requestPermissions() {
        if (!hasPermissions()) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
        }
    }

    private fun setupStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            isAppearanceLightStatusBars = !isNightMode
        }
    }

    private fun handleWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { _, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.toolbar.updatePadding(top = insets.top)
            binding.root.updatePadding(bottom = insets.bottom)
            WindowInsetsCompat.CONSUMED
        }
    }

    private fun setupClickListeners() {
        binding.buttonStreamControl.setOnClickListener { toggleStreaming() }
        binding.buttonMic.setOnClickListener {
            val isMuted = rtmpCamera2?.isAudioMuted ?: true
            if (isMuted) rtmpCamera2?.enableAudio() else rtmpCamera2?.disableAudio()
            viewModel.onMicToggled(!isMuted)
        }
        binding.buttonFlash.setOnClickListener {
            try {
                if (rtmpCamera2?.isLanternEnabled == true) rtmpCamera2?.disableLantern()
                else rtmpCamera2?.enableLantern()
                viewModel.onFlashToggled(rtmpCamera2?.isLanternEnabled == true)
            } catch (e: Exception) {
                Log.e(tag, "Failed to toggle flash", e)
                viewModel.onFlashToggled(false)
                Toast.makeText(this, R.string.error_flash_unavailable, Toast.LENGTH_SHORT).show()
            }
        }
        binding.buttonSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.groupCameraSelection.addOnButtonCheckedListener { _, _, _ ->
            rtmpCamera2?.switchCamera()
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                updateStreamControlButton(state.connectionState)
                updateCommonUi(state)
                updateUiInteractivity(state.connectionState)
            }
        }
    }

    private fun updateCommonUi(state: MainUiState) {
        binding.buttonMic.setImageResource(if (state.isMicOn) R.drawable.ic_mic_on else R.drawable.ic_mic_off)
        binding.buttonFlash.setImageResource(if (state.isFlashOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off)
        binding.textStatusPrimary.text = state.primaryStatusText
        binding.textStatusSecondary.text = state.secondaryStatusText
    }

    private fun updateStreamControlButton(state: ConnectionState) {
        binding.buttonStreamControl.isEnabled = state != ConnectionState.CONNECTING
        when (state) {
            ConnectionState.CONNECTED -> {
                binding.buttonStreamControl.text = getString(R.string.stream_button_stop)
                binding.buttonStreamControl.setIconResource(android.R.drawable.ic_media_pause)
                binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorError))
            }
            ConnectionState.CONNECTING -> {
                binding.buttonStreamControl.text = getString(R.string.stream_button_connecting)
                binding.buttonStreamControl.icon = null
            }
            else -> {
                binding.buttonStreamControl.text = getString(R.string.stream_button_start)
                binding.buttonStreamControl.setIconResource(android.R.drawable.ic_media_play)
                binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorPrimary))
            }
        }
    }

    private fun updateUiInteractivity(state: ConnectionState) {
        val isInteractable = state != ConnectionState.CONNECTING
        binding.buttonSettings.isEnabled = isInteractable
        for (i in 0 until binding.groupCameraSelection.childCount) {
            binding.groupCameraSelection.getChildAt(i).isEnabled = isInteractable
        }
    }

    private fun resolveAttributeColor(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return ContextCompat.getColor(this, typedValue.resourceId)
    }
}
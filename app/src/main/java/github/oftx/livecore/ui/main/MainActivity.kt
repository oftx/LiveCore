package github.oftx.livecore.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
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
import github.oftx.livecore.R
import github.oftx.livecore.databinding.ActivityMainBinding
import github.oftx.livecore.streaming.CameraManager
import github.oftx.livecore.streaming.abstraction.ConnectionState
import github.oftx.livecore.ui.settings.SettingsActivity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private var cameraManager: CameraManager? = null

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.CAMERA] != true ||
            permissions[Manifest.permission.RECORD_AUDIO] != true) {
            Toast.makeText(this, "Camera and Microphone permissions are required to stream.", Toast.LENGTH_SHORT).show()
        } else {
            initializeCamera()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupStatusBar()
        handleWindowInsets()
        requestPermissions()
        setupClickListeners()
        observeUiState()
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

    override fun onDestroy() {
        super.onDestroy()
        cameraManager?.shutdown()
    }

    private fun requestPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.CAMERA)
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)
        }
        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        } else {
            initializeCamera()
        }
    }

    private fun initializeCamera() {
        if (cameraManager == null) {
            cameraManager = CameraManager(this, binding.previewView, this)
            // MODIFIED: Connect CameraManager output to ViewModel input
            cameraManager?.onFrameAvailable = viewModel::onNewVideoFrame
        }
        cameraManager?.startCamera(viewModel.uiState.value.selectedCamera.lensFacing)
    }

    private fun setupClickListeners() {
        binding.buttonStreamControl.setOnClickListener {
            viewModel.toggleStreaming()
        }
        binding.buttonMic.setOnClickListener {
            viewModel.toggleMicrophone()
        }
        binding.buttonFlash.setOnClickListener {
            viewModel.toggleFlash()
        }
        binding.buttonSettings.setOnClickListener {
            val intent = Intent(this, SettingsActivity::class.java)
            startActivity(intent)
        }
        binding.groupCameraSelection.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            when (checkedId) {
                R.id.button_camera_front -> viewModel.selectCamera(CameraSelection.FRONT)
                R.id.button_camera_wide, R.id.button_camera_tele -> viewModel.selectCamera(CameraSelection.BACK)
            }
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                updateStreamControlButton(state.connectionState)
                updateCommonUi(state)
            }
        }
        lifecycleScope.launch {
            viewModel.uiState.map { it.selectedCamera }.distinctUntilChanged().collect { selection ->
                Log.d("MainActivity", "Camera selection changed to: ${selection.name}")
                cameraManager?.startCamera(selection.lensFacing)
            }
        }
        lifecycleScope.launch {
            viewModel.uiState.map { it.isFlashOn }.distinctUntilChanged().collect { isFlashOn ->
                cameraManager?.toggleFlash(isFlashOn)
            }
        }
    }

    private fun updateCommonUi(state: MainUiState) {
        binding.buttonMic.setImageResource(if (state.isMicOn) R.drawable.ic_mic_on else R.drawable.ic_mic_off)
        binding.buttonFlash.setImageResource(if (state.isFlashOn) R.drawable.ic_flash_on else R.drawable.ic_flash_off)
        binding.textStatusPrimary.text = state.primaryStatusText
        binding.textStatusSecondary.text = state.secondaryStatusText
    }

    // MODIFIED: Updated to handle the new ConnectionState enum for more detailed UI feedback
    private fun updateStreamControlButton(state: ConnectionState) {
        when (state) {
            ConnectionState.IDLE, ConnectionState.DISCONNECTED, ConnectionState.FAILED -> {
                binding.buttonStreamControl.text = "Start Streaming"
                binding.buttonStreamControl.setIconResource(android.R.drawable.ic_media_play)
                binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorPrimary))
            }
            ConnectionState.CONNECTING -> {
                binding.buttonStreamControl.text = "Connecting..."
                binding.buttonStreamControl.icon = null // Hide icon while connecting
                binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorSecondary))
            }
            ConnectionState.CONNECTED -> {
                binding.buttonStreamControl.text = "Stop Streaming"
                binding.buttonStreamControl.setIconResource(android.R.drawable.ic_media_pause)
                binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorError))
            }
        }
    }

    private fun resolveAttributeColor(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return ContextCompat.getColor(this, typedValue.resourceId)
    }
}
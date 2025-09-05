package github.oftx.livecore.ui.main

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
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
import github.oftx.livecore.R
import github.oftx.livecore.databinding.ActivityMainBinding
import github.oftx.livecore.streaming.abstraction.ConnectionState
import github.oftx.livecore.ui.settings.SettingsActivity
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity(), SurfaceHolder.Callback {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private val tag = "MainActivity"

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] == true
        val audioGranted = permissions[Manifest.permission.RECORD_AUDIO] == true
        val notificationsGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permissions[Manifest.permission.POST_NOTIFICATIONS] == true
        } else {
            true
        }

        if (!cameraGranted || !audioGranted) {
            Toast.makeText(this, "需要相机和麦克风权限", Toast.LENGTH_SHORT).show()
        }
        if (!notificationsGranted) {
            Toast.makeText(this, "需要通知权限以运行直播服务", Toast.LENGTH_SHORT).show()
        }

        if (cameraGranted && audioGranted && binding.openGlView.holder.surface.isValid) {
            viewModel.attachView(binding.openGlView)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.openGlView.holder.addCallback(this)

        setupStatusBar()
        handleWindowInsets()
        requestPermissions()
        setupClickListeners()
        observeUiState()
    }

    /**
     * 【核心修改】
     * 重写 onConfigurationChanged 方法。
     * 由于在 Manifest 中设置了 configChanges，当主题、屏幕方向等改变时，
     * Activity 不会重建，而是会调用此方法。
     */
    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 手动更新状态栏图标颜色以适应新的主题（深色/浅色）
        setupStatusBar()
        Log.d(tag, "Configuration changed. UI Mode: ${newConfig.uiMode}")
    }

    override fun onDestroy() {
        super.onDestroy()
        binding.openGlView.holder.removeCallback(this)
    }

    private fun hasPermissions(): Boolean {
        val cameraPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        val audioPermission = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val notificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return cameraPermission && audioPermission && notificationPermission
    }

    private fun requestPermissions() {
        val requiredPermissions = mutableListOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requiredPermissions.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (!hasPermissions()) {
            permissionLauncher.launch(requiredPermissions.toTypedArray())
        }
    }

    // --- SurfaceHolder.Callback 实现 ---

    override fun surfaceCreated(holder: SurfaceHolder) {
        Log.d(tag, "Surface created")
        if (hasPermissions()) {
            viewModel.attachView(binding.openGlView)
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) { /* 无操作 */ }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Log.d(tag, "Surface destroyed")
        viewModel.detachView()
    }

    // --- UI 设置与观察 ---

    private fun setupStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            // 这段逻辑现在会在 onCreate 和 onConfigurationChanged 时都被调用，确保主题正确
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
        binding.buttonStreamControl.setOnClickListener { viewModel.toggleStreaming() }
        binding.buttonMic.setOnClickListener { viewModel.toggleMic() }
        binding.buttonFlash.setOnClickListener { viewModel.toggleFlash() }
        binding.buttonSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        binding.groupCameraSelection.addOnButtonCheckedListener { _, _, _ ->
            viewModel.switchCamera()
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
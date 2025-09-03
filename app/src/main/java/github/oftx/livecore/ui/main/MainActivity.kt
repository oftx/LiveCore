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
import github.oftx.livecore.R
import github.oftx.livecore.databinding.ActivityMainBinding
import github.oftx.livecore.streaming.abstraction.ConnectionState
import github.oftx.livecore.ui.settings.SettingsActivity
import kotlinx.coroutines.launch

// 实现 SurfaceHolder.Callback 来正确管理预览的生命周期
class MainActivity : AppCompatActivity(), SurfaceHolder.Callback {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        if (permissions[Manifest.permission.CAMERA] != true ||
            permissions[Manifest.permission.RECORD_AUDIO] != true) {
            Toast.makeText(this, "需要相机和麦克风权限", Toast.LENGTH_SHORT).show()
        } else {
            // 权限已授予。预览将在 surfaceCreated 回调中自动启动。
            viewModel.startPreview()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        viewModel.setupStreamer(binding.openGlView)
        // 注册回调以监听 Surface 的创建和销毁
        binding.openGlView.holder.addCallback(this)

        setupStatusBar()
        handleWindowInsets()
        requestPermissions()
        setupClickListeners()
        observeUiState()
    }

    override fun onResume() {
        super.onResume()
        // onResume 时不需要启动预览，由 surfaceCreated 负责。
        // 只需检查权限是否在应用暂停期间被撤销。
        if (!hasPermissions()) {
            requestPermissions()
        }
    }

    override fun onPause() {
        super.onPause()
        // 如果 Activity 正在关闭，则停止预览。
        if (isFinishing) {
            viewModel.stopPreview()
        }
    }

    // --- SurfaceHolder.Callback 实现 ---

    override fun surfaceCreated(holder: SurfaceHolder) {
        Log.d("MainActivity", "Surface created")
        // Surface 已经准备好。如果权限已授予，则启动预览。
        if (hasPermissions()) {
            viewModel.startPreview()
        }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        // MODIFIED: 将此方法留空。
        // OpenGlView 组件会自行处理尺寸变化，我们不需要从外部调用任何方法。
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        Log.d("MainActivity", "Surface destroyed")
        // Surface 正在被销毁。停止预览以释放相机资源。
        viewModel.stopPreview()
    }

    // --- 结束 SurfaceHolder.Callback 实现 ---

    private fun hasPermissions(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestPermissions() {
        val permissionsToRequest = mutableListOf<String>()
        if (!hasPermissions()) {
            permissionsToRequest.add(Manifest.permission.CAMERA)
            permissionsToRequest.add(Manifest.permission.RECORD_AUDIO)
        }

        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
        // 不需要 else 块，因为预览的启动逻辑在 surfaceCreated 中。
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
        binding.groupCameraSelection.addOnButtonCheckedListener { _, _, _ ->
            viewModel.switchCamera()
        }
    }

    private fun observeUiState() {
        lifecycleScope.launch {
            viewModel.uiState.collect { state ->
                updateStreamControlButton(state.connectionState)
                updateCommonUi(state)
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
        val isStreaming = state == ConnectionState.CONNECTED
        val isConnecting = state == ConnectionState.CONNECTING

        binding.buttonStreamControl.text = when {
            isStreaming -> "Stop Streaming"
            isConnecting -> "Connecting..."
            else -> "Start Streaming"
        }

        if (isStreaming) {
            binding.buttonStreamControl.setIconResource(android.R.drawable.ic_media_pause)
            binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorError))
        } else if (isConnecting) {
            binding.buttonStreamControl.icon = null
            binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorSecondary))
        } else {
            binding.buttonStreamControl.setIconResource(android.R.drawable.ic_media_play)
            binding.buttonStreamControl.setBackgroundColor(resolveAttributeColor(MaterialR.attr.colorPrimary))
        }
    }

    private fun resolveAttributeColor(attr: Int): Int {
        val typedValue = TypedValue()
        theme.resolveAttribute(attr, typedValue, true)
        return ContextCompat.getColor(this, typedValue.resourceId)
    }
}
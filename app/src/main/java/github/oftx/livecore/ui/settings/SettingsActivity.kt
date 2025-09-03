package github.oftx.livecore.ui.settings

import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import github.oftx.livecore.databinding.ActivitySettingsBinding

class SettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        // 启用 Edge-to-Edge, 必须在 setContentView 之前调用
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // 像 MainActivity 一样处理状态栏
        setupStatusBar()
        handleWindowInsets()

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(binding.settingsContainer.id, SettingsFragment())
                .commit()
        }

        binding.toolbarSettings.setNavigationOnClickListener {
            finish()
        }
    }

    private fun setupStatusBar() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            // 根据当前主题（浅色/深色）动态设置状态栏图标的颜色
            val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            isAppearanceLightStatusBars = !isNightMode
        }
    }

    private fun handleWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.settingsRoot) { view, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())

            // 将状态栏的高度应用为 AppBarLayout 的顶部内边距
            binding.appBarLayout.updatePadding(top = insets.top)

            // 将导航栏的高度应用为根布局的底部内边距，防止列表滚动到底部时被遮挡
            view.updatePadding(bottom = insets.bottom)

            WindowInsetsCompat.CONSUMED
        }
    }
}
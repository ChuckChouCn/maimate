package com.maimai.favpoc

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.maimai.favpoc.platform.LegacyMigration
import com.maimai.favpoc.ui.MaiMateApp
import com.maimai.favpoc.ui.components.LocalActivity
import com.maimai.favpoc.ui.components.LocalStartSyncVpn
import com.maimai.favpoc.ui.theme.MaiMateTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: AppViewModel by viewModels {
        viewModelFactory {
            initializer {
                AppViewModel(application)
            }
        }
    }

    private val vpnLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            startVpnServiceNow()
        } else {
            SyncCoordinator.onVpnDenied()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )
        setContent {
            MaiMateTheme {
                CompositionLocalProvider(
                    LocalActivity provides this,
                    LocalStartSyncVpn provides { startSyncVpn() },
                ) {
                    MaiMateApp(viewModel)
                }
            }
        }
        lifecycleScope.launch {
            val repo = viewModel.repo
            if (repo.shouldTryLegacyMigration()) {
                repo.setInitMessage("正在检查旧版数据…")
                val legacy = LegacyMigration.export(this@MainActivity)
                if (legacy != null) {
                    repo.setInitMessage("正在迁移旧版数据…")
                    val imported = repo.importLegacy(legacy)
                    if (imported.isFailure) {
                        LogBus.log("[migration] 旧版数据导入失败: ${imported.exceptionOrNull()?.message}")
                    }
                } else {
                    LogBus.log("[migration] 未发现可迁移的旧版数据")
                }
                repo.markLegacyMigrationChecked()
            }
            repo.init()
        }
    }

    fun startSyncVpn() {
        try {
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                vpnLauncher.launch(prepareIntent)
            } else {
                startVpnServiceNow()
            }
        } catch (e: Exception) {
            SyncCoordinator.onVpnStartFailed("准备 VPN 失败: ${e.message}")
        }
    }

    private fun startVpnServiceNow() {
        try {
            val intent = Intent(this, WahlapVpnService::class.java).apply {
                action = WahlapVpnService.ACTION_START
            }
            ContextCompat.startForegroundService(this, intent)
        } catch (e: Exception) {
            SyncCoordinator.onVpnStartFailed("启动 VPN 服务失败: ${e.message}")
        }
    }
}

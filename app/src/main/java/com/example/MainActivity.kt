package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ai.configureAppCheck
import com.example.call.IncomingCallerOverlayManager
import com.example.data.remote.ManagerSupabaseConfig
import com.example.ui.screens.MainManagerScreen
import com.example.ui.theme.ZomorrodManagerTheme
import com.example.ui.viewmodel.ManagerViewModel
import com.example.utils.SettlementEntryAlertManager
import com.example.utils.WashingEntryAlertManager

class MainActivity : ComponentActivity() {

    private val managerViewModel: ManagerViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val uiState by managerViewModel.uiState.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (uiState.themeMode) {
                ManagerSupabaseConfig.AppThemeMode.SYSTEM -> systemDark
                ManagerSupabaseConfig.AppThemeMode.LIGHT -> false
                ManagerSupabaseConfig.AppThemeMode.DARK -> true
            }
            ZomorrodManagerTheme(
                darkTheme = useDarkTheme,
                lightStatusBar = !useDarkTheme && !uiState.isLoggedIn
            ) {
                MainManagerScreen(viewModel = managerViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        configureAppCheck(this, intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            WashingEntryAlertManager.ACTION_OPEN_WASHING_MENU -> {
                managerViewModel.queueOpenWashingMenu()
            }
            SettlementEntryAlertManager.ACTION_OPEN_SETTLEMENT_MENU -> {
                managerViewModel.queueOpenSettlementMenu()
            }
            IncomingCallerOverlayManager.ACTION_NEW_ORDER_FOR_CALLER -> {
                IncomingCallerOverlayManager.extractOrderPrefill(intent)?.let { prefill ->
                    managerViewModel.queueNewOrderForCaller(prefill)
                }
            }
            IncomingCallerOverlayManager.ACTION_VIEW_CUSTOMER_ORDERS -> {
                IncomingCallerOverlayManager.extractCustomerOrdersSearchPhone(intent)?.let { phone ->
                    managerViewModel.queueCustomerOrdersFilter(phone)
                }
            }
        }
    }
}

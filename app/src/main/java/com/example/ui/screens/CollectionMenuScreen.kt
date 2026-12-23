package com.example.ui.screens

import androidx.compose.runtime.Composable
import com.example.data.model.Driver
import com.example.data.model.NeshanCandidate
import com.example.data.model.Order

/**
 * منوی جمع‌آوری — هم‌شکل «مرکز مسیریابی (ستون دریافت)» پنل وب.
 * سفارش‌های ثبت‌شده در «در انتظار ارسال» می‌مانند و پس از ارسال به راننده به «ارسال شده‌ها» می‌روند.
 */
@Composable
fun CollectionMenuScreen(
    orders: List<Order>,
    drivers: List<Driver>,
    neshanApiKey: String? = null,
    workshopLat: Double = 35.7219,
    workshopLng: Double = 51.3347,
    isAppOffline: Boolean = false,
    onAssignDriver: (Order, Driver) -> Unit,
    onBatchAssignDrivers: (List<Order>, Driver) -> Unit,
    onUnassignDriver: (Order) -> Unit,
    onMarkCollected: (Order) -> Unit,
    onDeleteOrder: ((Order) -> Unit)? = null,
    onSendChat: ((Driver, String) -> Unit)? = null,
    onUpdateOrderLocation: ((Order, Double, Double) -> Unit)? = null,
    neshanCandidates: List<NeshanCandidate> = emptyList(),
    isSearchingNeshan: Boolean = false,
    neshanSearchError: String? = null,
    onSearchNeshan: (String, Double, Double) -> Unit = { _, _, _ -> },
    onClearNeshanSearch: () -> Unit = {},
    onReverseGeocode: suspend (Double, Double) -> String? = { _, _ -> null }
) {
    RouteDispatchScreen(
        mode = RouteMode.PICKUP,
        orders = orders,
        drivers = drivers,
        neshanApiKey = neshanApiKey,
        workshopLat = workshopLat,
        workshopLng = workshopLng,
        isAppOffline = isAppOffline,
        onAssign = onAssignDriver,
        onBatchAssign = onBatchAssignDrivers,
        onUnassign = onUnassignDriver,
        onAdvance = onMarkCollected,
        onDeleteOrder = onDeleteOrder,
        onSendChat = onSendChat,
        onUpdateOrderLocation = onUpdateOrderLocation,
        neshanCandidates = neshanCandidates,
        isSearchingNeshan = isSearchingNeshan,
        neshanSearchError = neshanSearchError,
        onSearchNeshan = onSearchNeshan,
        onClearNeshanSearch = onClearNeshanSearch,
        onReverseGeocode = onReverseGeocode
    )
}

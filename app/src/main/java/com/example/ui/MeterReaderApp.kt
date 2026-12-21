package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.data.InputMethod
import com.example.ui.components.AddEditSubscriberSheet
import com.example.ui.components.AddPaymentSheet
import com.example.ui.components.SubscriberPickerDialog
import com.example.ui.screens.CameraScanScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SubscriberDetailScreen
import com.example.ui.theme.MeterReaderTheme
import com.example.util.PdfReportGenerator

private enum class TopTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(R.string.nav_home, Icons.Rounded.Home, Icons.Outlined.Home),
    REPORTS(R.string.nav_reports, Icons.Rounded.Description, Icons.Outlined.Description),
    SETTINGS(R.string.nav_settings, Icons.Rounded.Settings, Icons.Outlined.Settings)
}

private sealed class AppRoute {
    data class Tab(val tab: TopTab) : AppRoute()
    data class SubscriberDetail(val subscriberId: Long) : AppRoute()
    data class CameraScan(val subscriberId: Long, val returnToDetail: Boolean) : AppRoute()
}

@Composable
fun MeterReaderApp(viewModel: MeterViewModel = viewModel()) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val homeUiState by viewModel.homeUiState.collectAsStateWithLifecycle()
    val allSummaries by viewModel.allSummaries.collectAsStateWithLifecycle()
    val allPayments by viewModel.paymentsWithSubscribers.collectAsStateWithLifecycle()
    val isExportingPdf by viewModel.isExportingPdf.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is UiEvent.Snackbar -> snackbarHostState.showSnackbar(event.message)
                is UiEvent.PdfReady -> {
                    if (event.printImmediately) {
                        PdfReportGenerator.printPdf(context, event.file, event.title)
                    } else {
                        PdfReportGenerator.sharePdf(context, event.file, event.title)
                    }
                    snackbarHostState.showSnackbar("تم إنشاء كشف PDF بنجاح")
                }
            }
        }
    }

    var currentRoute by remember { mutableStateOf<AppRoute>(AppRoute.Tab(TopTab.HOME)) }
    var showAddSubscriberSheet by remember { mutableStateOf(false) }
    var showScanPickerDialog by remember { mutableStateOf(false) }
    var showGlobalPaymentSheet by remember { mutableStateOf(false) }

    MeterReaderTheme(themeMode = settings.themeMode) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            when (val route = currentRoute) {
                is AppRoute.CameraScan -> {
                    val subscriberFlow = remember(route.subscriberId) { viewModel.observeSubscriber(route.subscriberId) }
                    val readingsFlow = remember(route.subscriberId) { viewModel.observeReadingsForSubscriber(route.subscriberId) }
                    val subscriber by subscriberFlow.collectAsStateWithLifecycle(initialValue = null)
                    val readings by readingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

                    val sub = subscriber
                    if (sub != null) {
                        CameraScanScreen(
                            subscriber = sub,
                            previousReading = readings.firstOrNull()?.readingValue,
                            settings = settings,
                            onBack = {
                                currentRoute = if (route.returnToDetail) {
                                    AppRoute.SubscriberDetail(route.subscriberId)
                                } else {
                                    AppRoute.Tab(TopTab.HOME)
                                }
                            },
                            onSaveReading = { value, rate, fee, dateMillis, photoPath, method, notes ->
                                viewModel.addReading(
                                    subscriberId = sub.id,
                                    readingValue = value,
                                    ratePerKwh = rate,
                                    fixedFee = fee,
                                    readingDate = dateMillis,
                                    photoPath = photoPath,
                                    inputMethod = method,
                                    notes = notes,
                                    onSaved = {
                                        currentRoute = AppRoute.SubscriberDetail(sub.id)
                                    }
                                )
                            }
                        )
                    } else {
                        LaunchedEffect(Unit) { currentRoute = AppRoute.Tab(TopTab.HOME) }
                    }
                }

                is AppRoute.SubscriberDetail -> {
                    val subscriberFlow = remember(route.subscriberId) { viewModel.observeSubscriber(route.subscriberId) }
                    val readingsFlow = remember(route.subscriberId) { viewModel.observeReadingsForSubscriber(route.subscriberId) }
                    val paymentsFlow = remember(route.subscriberId) { viewModel.observePaymentsForSubscriber(route.subscriberId) }

                    val subscriber by subscriberFlow.collectAsStateWithLifecycle(initialValue = null)
                    val readings by readingsFlow.collectAsStateWithLifecycle(initialValue = emptyList())
                    val payments by paymentsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

                    val sub = subscriber
                    if (sub != null) {
                        SubscriberDetailScreen(
                            subscriber = sub,
                            readingsDesc = readings,
                            paymentsDesc = payments,
                            settings = settings,
                            isExportingPdf = isExportingPdf,
                            snackbarHostState = snackbarHostState,
                            onBack = { currentRoute = AppRoute.Tab(TopTab.HOME) },
                            onOpenCameraScan = {
                                currentRoute = AppRoute.CameraScan(sub.id, returnToDetail = true)
                            },
                            onUpdateSubscriber = { name, meter, phone, address, rate, fee, notes ->
                                viewModel.saveSubscriber(
                                    id = sub.id,
                                    name = name,
                                    meterNumber = meter,
                                    phone = phone,
                                    address = address,
                                    customRate = rate,
                                    customFee = fee,
                                    notes = notes
                                )
                            },
                            onDeleteSubscriber = {
                                viewModel.deleteSubscriber(sub) {
                                    currentRoute = AppRoute.Tab(TopTab.HOME)
                                }
                            },
                            onAddManualReading = { value, rate, fee, date, notes ->
                                viewModel.addReading(
                                    subscriberId = sub.id,
                                    readingValue = value,
                                    ratePerKwh = rate,
                                    fixedFee = fee,
                                    readingDate = date,
                                    photoPath = null,
                                    inputMethod = InputMethod.MANUAL,
                                    notes = notes
                                )
                            },
                            onUpdateReading = { viewModel.updateReading(it) },
                            onDeleteReading = { viewModel.deleteReading(it) },
                            onSavePayment = { id, amount, date, method, ref, notes ->
                                viewModel.savePayment(
                                    id = id,
                                    subscriberId = sub.id,
                                    amount = amount,
                                    paymentDate = date,
                                    method = method,
                                    referenceNote = ref,
                                    notes = notes
                                )
                            },
                            onDeletePayment = { viewModel.deletePayment(it) },
                            onExportPdf = { printNow ->
                                viewModel.exportSubscriberPdf(sub.id, printImmediately = printNow, includePhoto = true)
                            }
                        )
                    }
                }

                is AppRoute.Tab -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val useRail = maxWidth >= 840.dp

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            floatingActionButton = {
                                if (route.tab == TopTab.HOME) {
                                    FloatingActionButton(
                                        onClick = { showAddSubscriberSheet = true },
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.testTag("fab_add_subscriber")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = stringResource(R.string.action_add_subscriber)
                                        )
                                    }
                                }
                            },
                            bottomBar = {
                                if (!useRail) {
                                    NavigationBar(
                                        windowInsets = WindowInsets.navigationBars
                                    ) {
                                        TopTab.entries.forEach { tab ->
                                            val selected = route.tab == tab
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { currentRoute = AppRoute.Tab(tab) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = stringResource(tab.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(tab.labelRes)) },
                                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        ) { innerPadding ->
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                            ) {
                                if (useRail) {
                                    NavigationRail(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .windowInsetsPadding(WindowInsets.navigationBars)
                                    ) {
                                        TopTab.entries.forEach { tab ->
                                            val selected = route.tab == tab
                                            NavigationRailItem(
                                                selected = selected,
                                                onClick = { currentRoute = AppRoute.Tab(tab) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                        contentDescription = stringResource(tab.labelRes)
                                                    )
                                                },
                                                label = { Text(stringResource(tab.labelRes)) }
                                            )
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier.weight(1f),
                                    contentAlignment = Alignment.TopCenter
                                ) {
                                    when (route.tab) {
                                        TopTab.HOME -> HomeScreen(
                                            uiState = homeUiState,
                                            onSearchChange = viewModel::onSearchQueryChange,
                                            onFilterChange = viewModel::onFilterChange,
                                            onAddSubscriberClick = { showAddSubscriberSheet = true },
                                            onQuickScanClick = {
                                                if (allSummaries.isEmpty()) {
                                                    showAddSubscriberSheet = true
                                                } else if (allSummaries.size == 1) {
                                                    currentRoute = AppRoute.CameraScan(
                                                        allSummaries.first().subscriber.id,
                                                        returnToDetail = false
                                                    )
                                                } else {
                                                    showScanPickerDialog = true
                                                }
                                            },
                                            onExportAllPdfClick = {
                                                viewModel.exportAllSubscribersPdf(printImmediately = false)
                                            },
                                            onSubscriberClick = { summary ->
                                                currentRoute = AppRoute.SubscriberDetail(summary.subscriber.id)
                                            },
                                            onSubscriberScanClick = { summary ->
                                                currentRoute = AppRoute.CameraScan(summary.subscriber.id, returnToDetail = false)
                                            }
                                        )

                                        TopTab.REPORTS -> ReportsScreen(
                                            summaries = allSummaries,
                                            payments = allPayments,
                                            settings = settings,
                                            isExportingPdf = isExportingPdf,
                                            onExportAllPdf = { printNow ->
                                                viewModel.exportAllSubscribersPdf(printImmediately = printNow)
                                            },
                                            onExportSubscriberPdf = { id, printNow ->
                                                viewModel.exportSubscriberPdf(id, printImmediately = printNow, includePhoto = true)
                                            },
                                            onLogPaymentClick = { showGlobalPaymentSheet = true }
                                        )

                                        TopTab.SETTINGS -> SettingsScreen(
                                            settings = settings,
                                            onSaveSettings = viewModel::updateSettings,
                                            onThemeModeChange = viewModel::updateThemeMode
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (showAddSubscriberSheet) {
                AddEditSubscriberSheet(
                    settings = settings,
                    onDismiss = { showAddSubscriberSheet = false },
                    onSave = { name, meter, phone, address, rate, fee, notes ->
                        viewModel.saveSubscriber(
                            name = name,
                            meterNumber = meter,
                            phone = phone,
                            address = address,
                            customRate = rate,
                            customFee = fee,
                            notes = notes
                        ) { newId ->
                            showAddSubscriberSheet = false
                            currentRoute = AppRoute.SubscriberDetail(newId)
                        }
                    }
                )
            }

            if (showScanPickerDialog) {
                SubscriberPickerDialog(
                    title = "اختر العداد للمسح بالكاميرا",
                    subscribers = allSummaries,
                    onSelect = { summary ->
                        showScanPickerDialog = false
                        currentRoute = AppRoute.CameraScan(summary.subscriber.id, returnToDetail = false)
                    },
                    onDismiss = { showScanPickerDialog = false }
                )
            }

            if (showGlobalPaymentSheet) {
                AddPaymentSheet(
                    subscribers = allSummaries,
                    currency = settings.currency,
                    onDismiss = { showGlobalPaymentSheet = false },
                    onSave = { subId, amount, date, method, ref, notes ->
                        viewModel.savePayment(
                            subscriberId = subId,
                            amount = amount,
                            paymentDate = date,
                            method = method,
                            referenceNote = ref,
                            notes = notes
                        )
                        showGlobalPaymentSheet = false
                    }
                )
            }
        }
    }
}

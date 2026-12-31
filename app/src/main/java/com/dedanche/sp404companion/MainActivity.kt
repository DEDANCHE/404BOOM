package com.dedanche.sp404companion

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ActivityInfo
import android.hardware.usb.UsbDevice
import android.media.AudioManager
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.graphics.Color
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.dedanche.sp404companion.core.storage.asDocumentSink
import com.dedanche.sp404companion.core.storage.asDocumentSource
import com.dedanche.sp404companion.core.storage.asFolderDestination
import com.dedanche.sp404companion.core.storage.asFolderSource
import com.dedanche.sp404companion.core.storage.asZipDestination
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.core.usb.UsbSamplerDevice
import com.dedanche.sp404companion.ui.screens.AsciiGeneratorScreen
import com.dedanche.sp404companion.ui.viewmodel.AndroidGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import com.dedanche.sp404companion.ui.viewmodel.ScreenOrientationMode
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    companion object {
        private const val ACTION_USB_PERMISSION = "com.dedanche.sp404companion.USB_PERMISSION"
        private const val KEY_USB_PERMISSION_TOKEN = "usb_permission_token"

        private fun removableExportStart(context: Context): Uri? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            val volume = context.getSystemService(StorageManager::class.java)?.storageVolumes
                ?.firstOrNull { it.isRemovable && it.state == Environment.MEDIA_MOUNTED }
                ?: return null
            return IntentCompat.getParcelableExtra(
                volume.createOpenDocumentTreeIntent(),
                DocumentsContract.EXTRA_INITIAL_URI,
                Uri::class.java
            )
        }
    }

    private val androidViewModel: AndroidGeneratorViewModel by viewModels()
    private val viewModel: RandomPadGeneratorViewModel get() = androidViewModel.core
    private var usbManager: UsbManager? = null
    private val createZipLauncher = registerForActivityResult(
        ExportZipContract()
    ) { uri ->
        viewModel.writeLocalZip(uri?.asZipDestination(this))
    }

    private val createBatchZipLauncher = registerForActivityResult(
        ExportZipContract()
    ) { uri ->
        viewModel.writeBatchZip(uri?.asZipDestination(this))
    }

    private val openUnzippedDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.writeUnzippedKitToFolder(treeUri?.asFolderDestination(this))
    }

    private val openBatchUnzippedDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.writeBatchUnzippedToFolder(treeUri?.asFolderDestination(this))
    }

    private class ExportZipContract : ActivityResultContracts.CreateDocument("application/zip") {
        override fun createIntent(context: Context, input: String): Intent =
            super.createIntent(context, input).apply {
                removableExportStart(context)?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, it) }
            }
    }

    private class ExportTrKitContract : ActivityResultContracts.CreateDocument("application/octet-stream") {
        override fun createIntent(context: Context, input: String): Intent =
            super.createIntent(context, input).apply {
                removableExportStart(context)?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, it) }
            }
    }

    private val backupVaultLauncher = registerForActivityResult(
        ExportZipContract()
    ) { uri ->
        viewModel.writeVaultBackup(uri?.asZipDestination(this))
    }

    private val activeKitPackLauncher = registerForActivityResult(
        ExportZipContract()
    ) { uri ->
        viewModel.writeActiveKitPack(uri?.asZipDestination(this))
    }

    private val restoreVaultLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.restoreVault(uri?.asDocumentSource(this))
    }

    private val importAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.importAudioFiles(uris.map { it.asDocumentSource(this, "SAMPLE") })
    }

    private val pullSmpTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.pullSp404SmpBankFromFolder(treeUri?.asFolderDestination(this))
    }

    private val trXsOpenKitLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.openTrXsKit(uri.asDocumentSource(this, "KIT.T8K"), switchToTrXsTab = true)
        }
    }

    private val trXsSaveKitLauncher = registerForActivityResult(
        ExportTrKitContract()
    ) { uri ->
        viewModel.saveTrXsKit(uri?.asDocumentSink(this))
    }

    private val trXsExportSdZipLauncher = registerForActivityResult(
        ExportZipContract()
    ) { uri ->
        viewModel.exportTrXsSdZip(uri?.asDocumentSink(this))
    }

    private val trXsPickAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.loadTrXsSample(uri?.asDocumentSource(this, "SAMPLE"))
    }

    private val trXsPickFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.loadTrXsSampleFolder(treeUri?.asFolderSource(this))
    }

    private fun shareTrXsSdZip() {
        viewModel.buildTrXsShareZip { cacheFile, kit ->
            if (isFinishing || isDestroyed) return@buildTrXsShareZip
            runCatching {
                val contentUri = FileProvider.getUriForFile(
                    this,
                    "${applicationContext.packageName}.fileprovider",
                    cacheFile
                )
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/zip"
                    putExtra(Intent.EXTRA_STREAM, contentUri)
                    putExtra(Intent.EXTRA_SUBJECT, "Roland ${kit.machine.displayName} SD Package - ${kit.name}")
                    putExtra(Intent.EXTRA_TEXT, "Ready-to-extract Roland ${kit.machine.displayName} SD Card Package for Kit '${kit.name}'")
                    clipData = ClipData.newRawUri(null, contentUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                startActivity(Intent.createChooser(shareIntent, "Share Roland ${kit.machine.displayName} SD ZIP"))
            }.onFailure { err ->
                viewModel.cancelPendingSafPickers("SHARE FAILED: ${err.message ?: "ERROR"}")
            }
        }
    }

    private fun handleTrXsViewIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                viewModel.openTrXsKit(uri.asDocumentSource(this, "KIT.T8K"), switchToTrXsTab = true)
            }
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> viewModel.refreshUsbStatus()
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    val detached = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    val pending = viewModel.pendingUsbPermission
                    viewModel.refreshUsbStatus()
                    if (pending != null && detached?.deviceName == pending.device.deviceName) {
                        finishUsbPermission(pending, null)
                    }
                }
                ACTION_USB_PERMISSION -> {
                    val pending = viewModel.pendingUsbPermission ?: return
                    if (intent.getStringExtra(KEY_USB_PERMISSION_TOKEN) != pending.token) return
                    val reported = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    val mgr = usbManager
                    val requested = pending.device
                    val device = if (mgr != null && reported != null &&
                        intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) &&
                        reported.deviceName == requested.deviceName && reported.deviceId == requested.deviceId
                    ) {
                        mgr.deviceList[requested.deviceName]?.takeIf { attached ->
                            attached.deviceId == requested.deviceId && attached.vendorId == requested.vendorId &&
                                attached.productId == requested.productId && mgr.hasPermission(attached)
                        }
                    } else null
                    viewModel.refreshUsbStatus()
                    finishUsbPermission(pending, device)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        usbManager = getSystemService(Context.USB_SERVICE) as? UsbManager
        val power = applicationContext.getSystemService(android.os.PowerManager::class.java)
        // Sample once per bank, never from the audio callback.
        viewModel.renderWorkerLimit = {
            runCatching {
                val heat = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus ?: 0 else 0
                when {
                    heat >= 4 -> 1
                    heat >= 3 || power?.isPowerSaveMode == true -> 2
                    heat >= 2 -> 3
                    else -> 6
                }
            }.getOrDefault(4)
        }

        val filter = IntentFilter().apply {
            addAction(ACTION_USB_PERMISSION)
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        // PendingIntent broadcasts from UsbManager require RECEIVER_EXPORTED on Android 14+ (targetSdk 35);
        // ACTION_USB_PERMISSION also verifies usbManager.hasPermission(...) before acting.
        ContextCompat.registerReceiver(this, usbReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        if (intent?.action == UsbManager.ACTION_USB_DEVICE_ATTACHED) {
            viewModel.refreshUsbStatus()
        }
        if (savedInstanceState == null) {
            handleTrXsViewIntent(intent)
        }

        val initialOrientation = viewModel.state.value.orientationMode
        val orientationFlow = viewModel.state.map { it.orientationMode }.distinctUntilChanged()
        setContent {
            val orientationMode by orientationFlow.collectAsState(initial = initialOrientation)
            LaunchedEffect(orientationMode) {
                requestedOrientation = orientationMode.activityOrientation
            }

            LaunchedEffect(viewModel) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    viewModel.kitFilePicker.collect { asZip ->
                        runCatching {
                            if (asZip) {
                                val name = viewModel.preparedLocalZipFilename()
                                    ?: error("No ZIP filename prepared")
                                createZipLauncher.launch(name)
                            } else {
                                openUnzippedDirLauncher.launch(removableExportStart(this@MainActivity))
                            }
                        }.onFailure { err ->
                            viewModel.cancelPendingKitFileExport("FILE PICKER UNAVAILABLE: ${err.message ?: "ERROR"}")
                        }
                    }
                }
            }

            fun launchSaf(onFailure: (String) -> Unit = { viewModel.cancelPendingSafPickers(it) }, block: () -> Unit) {
                runCatching(block).onFailure { err ->
                    onFailure("FILE PICKER UNAVAILABLE: ${err.message ?: "ERROR"}")
                }
            }

            AsciiGeneratorScreen(
                viewModel = viewModel,
                onRequestUsbPermission = { device, bank ->
                    requestUsbPermission(device, bank, isBatch = false)
                },
                onRequestBatchUsbPermission = { device ->
                    requestUsbPermission(device, bankToRetry = null, isBatch = true)
                },
                onLaunchBatchZipExport = {
                    val filename = viewModel.prepareBatchZipFilename()
                    launchSaf { createBatchZipLauncher.launch(filename) }
                },
                onLaunchBatchUnzippedExport = {
                    viewModel.prepareBatchFolderExport()
                    launchSaf { openBatchUnzippedDirLauncher.launch(removableExportStart(this@MainActivity)) }
                },
                onLaunchActiveKitPack = {
                    viewModel.prepareActiveKitPack()?.let { pack -> launchSaf { activeKitPackLauncher.launch(pack) } }
                },
                onLaunchVaultBackup = {
                    launchSaf { backupVaultLauncher.launch("SP404MK2_USER_VAULT_BACKUP.zip") }
                },
                onLaunchVaultRestore = {
                    launchSaf { restoreVaultLauncher.launch(arrayOf("application/zip", "application/octet-stream")) }
                },
                onLaunchAudioImport = {
                    launchSaf { importAudioLauncher.launch(arrayOf("audio/*")) }
                },
                onLaunchSmpBankPull = {
                    launchSaf { pullSmpTreeLauncher.launch(removableExportStart(this@MainActivity)) }
                },
                onRequestHardwareScanUsbPermission = { device, bank ->
                    requestUsbPermission(device, bankToRetry = null, isBatch = false, scanBank = bank)
                },
                onLaunchTrXsOpenKit = {
                    launchSaf { trXsOpenKitLauncher.launch(arrayOf("*/*")) }
                },
                onLaunchTrXsSaveKit = {
                    viewModel.prepareTrXsKitSave()?.let { name ->
                        launchSaf { trXsSaveKitLauncher.launch(name) }
                    }
                },
                onLaunchTrXsExportSdZip = {
                    viewModel.prepareTrXsSdZipExport()?.let { name ->
                        launchSaf { trXsExportSdZipLauncher.launch(name) }
                    }
                },
                onLaunchTrXsShareSdZip = {
                    shareTrXsSdZip()
                },
                onLaunchTrXsAudioImport = {
                    launchSaf { trXsPickAudioLauncher.launch(arrayOf("audio/*")) }
                },
                onLaunchTrXsFolderImport = {
                    launchSaf { trXsPickFolderLauncher.launch(removableExportStart(this@MainActivity)) }
                }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.refreshUsbStatus()
        handleTrXsViewIntent(intent)
    }

    override fun onStart() {
        viewModel.setPreviewForeground(true)
        super.onStart()
    }

    private var usbRecheckRunnable: Runnable? = null

    override fun onResume() {
        super.onResume()
        val pending = viewModel.pendingUsbPermission
        if (pending != null) {
            val mgr = usbManager
            val attached = mgr?.deviceList?.get(pending.device.deviceName)?.takeIf {
                it.deviceId == pending.device.deviceId && it.vendorId == pending.device.vendorId &&
                    it.productId == pending.device.productId
            }
            when {
                attached == null -> finishUsbPermission(pending, null)
                mgr.hasPermission(attached) -> finishUsbPermission(pending, attached)
                System.currentTimeMillis() - pending.requestedAtMs > 10_000L -> finishUsbPermission(pending, null)
                else -> {
                    usbRecheckRunnable?.let { window?.decorView?.removeCallbacks(it) }
                    val runnable = Runnable {
                        usbRecheckRunnable = null
                        if (isFinishing || isDestroyed || !hasWindowFocus()) return@Runnable
                        val stillPending = viewModel.pendingUsbPermission ?: return@Runnable
                        if (stillPending.token != pending.token) return@Runnable
                        val recheck = mgr.deviceList[stillPending.device.deviceName]?.takeIf {
                            it.deviceId == stillPending.device.deviceId && it.vendorId == stillPending.device.vendorId &&
                                it.productId == stillPending.device.productId
                        }
                        when {
                            recheck == null -> finishUsbPermission(stillPending, null)
                            mgr.hasPermission(recheck) -> finishUsbPermission(stillPending, recheck)
                            else -> finishUsbPermission(stillPending, null)
                        }
                    }
                    usbRecheckRunnable = runnable
                    window?.decorView?.postDelayed(runnable, 500L)
                }
            }
        }
    }

    override fun onPause() {
        usbRecheckRunnable?.let { window?.decorView?.removeCallbacks(it) }
        usbRecheckRunnable = null
        super.onPause()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            com.dedanche.sp404companion.core.audio.KitShaper.releaseRenderCaches()
        }
    }

    override fun onStop() {
        viewModel.setPreviewForeground(false)
        super.onStop()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbReceiver) }
        super.onDestroy()
    }

    private fun finishUsbPermission(pending: RandomPadGeneratorViewModel.UsbPermissionRequest, device: UsbDevice?) {
        viewModel.pendingUsbPermission = null
        val sampler = device?.let { UsbSamplerDevice(it.deviceName, it.deviceId, it.vendorId, it.productId) }
        val exportBank = pending.exportBank
        val scanBank = pending.scanBank
        val batchRequest = pending.batchRequest
        when {
            exportBank != null -> viewModel.finishKitUsbPermission(exportBank, sampler)
            sampler == null -> viewModel.notifyUsbPermissionDenied()
            scanBank != null -> viewModel.scanHardwareBank(scanBank, sampler) { viewModel.notifyUsbPermissionDenied() }
            batchRequest != null -> viewModel.resumeBatchUsbExport(sampler, batchRequest)
        }
    }

    private val ScreenOrientationMode.activityOrientation: Int
        get() = when (this) {
            ScreenOrientationMode.AUTO -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            ScreenOrientationMode.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            ScreenOrientationMode.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

    private fun resolveAttachedUsbDevice(ref: UsbSamplerDevice): UsbDevice? =
        usbManager?.deviceList?.get(ref.deviceName)?.takeIf {
            it.deviceId == ref.deviceId && it.vendorId == ref.vendorId && it.productId == ref.productId
        }

    private fun requestUsbPermission(deviceRef: UsbSamplerDevice, bankToRetry: Char?, isBatch: Boolean = false, scanBank: Char? = null) {
        try {
            val device = checkNotNull(resolveAttachedUsbDevice(deviceRef)) { "USB DEVICE DISCONNECTED" }
            check(device.vendorId == Sp404UsbProtocol.VENDOR_ID && device.productId == Sp404UsbProtocol.PRODUCT_ID)
            val mgr = checkNotNull(usbManager) { "USB SERVICE UNAVAILABLE" }
            check(!viewModel.state.value.isExporting) { "AN EXPORT IS ALREADY RUNNING" }
            check(viewModel.pendingUsbPermission == null) { "A USB PERMISSION REQUEST IS ALREADY PENDING" }
            val token = java.util.UUID.randomUUID().toString()
            val intent = Intent(ACTION_USB_PERMISSION).setPackage(packageName)
                .putExtra(KEY_USB_PERMISSION_TOKEN, token)
            val flags = PendingIntent.FLAG_ONE_SHOT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0)
            val pendingIntent = PendingIntent.getBroadcast(this, token.hashCode(), intent, flags)
            viewModel.pendingUsbPermission = RandomPadGeneratorViewModel.UsbPermissionRequest(
                deviceRef, token, bankToRetry, if (isBatch) viewModel.state.value else null, scanBank
            )
            try {
                mgr.requestPermission(device, pendingIntent)
            } catch (failure: RuntimeException) {
                pendingIntent.cancel()
                viewModel.pendingUsbPermission = null
                throw failure
            }
        } catch (failure: RuntimeException) {
            if (bankToRetry != null) throw failure
            viewModel.notifyUsbPermissionDenied(failure.message ?: "PERMISSION REQUEST FAILED")
        }
    }
}

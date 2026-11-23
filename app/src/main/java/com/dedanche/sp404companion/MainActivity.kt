package com.dedanche.sp404companion

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.media.AudioManager
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.ui.screens.AsciiGeneratorScreen
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class MainActivity : ComponentActivity() {
    companion object {
        private const val ACTION_USB_PERMISSION = "com.dedanche.sp404companion.USB_PERMISSION"
        private const val KEY_PENDING_EXPORT_BANK = "pending_export_bank"
        private const val KEY_PENDING_BATCH_EXPORT = "pending_batch_export"
        private const val KEY_PENDING_SCAN_BANK = "pending_scan_bank"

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

    private val viewModel: RandomPadGeneratorViewModel by viewModels()
    private var usbManager: UsbManager? = null
    private var pendingExportBank: Char? = null
    private var pendingBatchExport: Boolean = false
    private var pendingScanBank: Char? = null

    private val createZipLauncher = registerForActivityResult(
        ExportZipContract()
    ) { uri ->
        viewModel.writeLocalZipToUri(uri)
    }

    private val createBatchZipLauncher = registerForActivityResult(
        ExportZipContract()
    ) { uri ->
        viewModel.writeBatchZipToUri(uri)
    }

    private val openUnzippedDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.writeUnzippedKitToTreeUri(treeUri)
    }

    private val openBatchUnzippedDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.writeBatchUnzippedToTreeUri(treeUri)
    }

    private class ExportZipContract : ActivityResultContracts.CreateDocument("application/zip") {
        override fun createIntent(context: Context, input: String): Intent =
            super.createIntent(context, input).apply {
                removableExportStart(context)?.let { putExtra(DocumentsContract.EXTRA_INITIAL_URI, it) }
            }
    }

    private val createMidiLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("audio/midi")
    ) { uri ->
        viewModel.writePatternMidiToUri(uri)
    }

    private val backupVaultLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        viewModel.writeVaultBackupToUri(uri)
    }

    private val activeKitPackLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        viewModel.writeActiveKitPackToUri(uri)
    }

    private val restoreVaultLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.restoreVaultFromUri(uri)
    }

    private val importAudioLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioSampleUri(uri, resolveDisplayName(uri))
        } else {
            viewModel.importAudioSampleUri(null)
        }
    }

    private val pullSmpTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        viewModel.pullSp404SmpBankFromTreeUri(treeUri)
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) {
                    val raw = c.getString(idx).orEmpty()
                    if (raw.isNotBlank()) return raw.substringBeforeLast('.')
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.')?.ifBlank { "SAMPLE" } ?: "SAMPLE"
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                UsbManager.ACTION_USB_DEVICE_DETACHED -> {
                    viewModel.refreshUsbStatus()
                }
                ACTION_USB_PERMISSION -> {
                    val mgr = usbManager
                    val hasRealSp404Perm = mgr?.deviceList?.values?.any { device ->
                        device.vendorId == Sp404UsbProtocol.VENDOR_ID &&
                            device.productId == Sp404UsbProtocol.PRODUCT_ID &&
                            mgr.hasPermission(device)
                    } == true
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && hasRealSp404Perm
                    viewModel.refreshUsbStatus()
                    val bank = pendingExportBank
                    val isBatch = pendingBatchExport
                    val scanBank = pendingScanBank
                    pendingExportBank = null
                    pendingBatchExport = false
                    pendingScanBank = null
                    if (granted && scanBank != null) {
                        viewModel.scanHardwareBank(scanBank) { viewModel.notifyUsbPermissionDenied() }
                    } else if (bank != null) {
                        viewModel.finishKitUsbPermission(bank, granted)
                    } else if (granted && isBatch) {
                        viewModel.exportBatchQueueToSp404 { viewModel.notifyUsbPermissionDenied() }
                    } else if (!granted && (isBatch || scanBank != null)) {
                        viewModel.notifyUsbPermissionDenied()
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState != null) {
            pendingExportBank = savedInstanceState.getString(KEY_PENDING_EXPORT_BANK)?.firstOrNull()
            pendingBatchExport = savedInstanceState.getBoolean(KEY_PENDING_BATCH_EXPORT, false)
            pendingScanBank = savedInstanceState.getString(KEY_PENDING_SCAN_BANK)?.firstOrNull()
        }
        volumeControlStream = AudioManager.STREAM_MUSIC
        enableEdgeToEdge()
        usbManager = getSystemService(Context.USB_SERVICE) as? UsbManager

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

        setContent {
            val orientationFlow = remember(viewModel) {
                viewModel.state.map { it.orientationMode }.distinctUntilChanged()
            }
            val orientationMode by orientationFlow.collectAsState(initial = viewModel.state.value.orientationMode)
            LaunchedEffect(orientationMode) {
                requestedOrientation = orientationMode.activityOrientation
            }

            LaunchedEffect(viewModel) {
                viewModel.kitFilePicker.collect { asZip ->
                    if (asZip) {
                        viewModel.preparedLocalZipFilename()?.let { createZipLauncher.launch(it) }
                    } else {
                        openUnzippedDirLauncher.launch(removableExportStart(this@MainActivity))
                    }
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
                    createBatchZipLauncher.launch(filename)
                },
                onLaunchBatchUnzippedExport = {
                    viewModel.prepareBatchFolderExport()
                    openBatchUnzippedDirLauncher.launch(removableExportStart(this@MainActivity))
                },
                onLaunchMidiExport = {
                    createMidiLauncher.launch(viewModel.preparePatternMidiFilename())
                },
                onLaunchActiveKitPack = {
                    viewModel.prepareActiveKitPack()?.let { activeKitPackLauncher.launch(it) }
                },
                onLaunchVaultBackup = {
                    backupVaultLauncher.launch("SP404MK2_USER_VAULT_BACKUP.zip")
                },
                onLaunchVaultRestore = {
                    restoreVaultLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                },
                onLaunchAudioImport = {
                    importAudioLauncher.launch(arrayOf("audio/*"))
                },
                onLaunchSmpBankPull = {
                    pullSmpTreeLauncher.launch(null)
                },
                onRequestHardwareScanUsbPermission = { device, bank ->
                    requestUsbPermission(device, bankToRetry = null, isBatch = false, scanBank = bank)
                }
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_EXPORT_BANK, pendingExportBank?.toString())
        outState.putBoolean(KEY_PENDING_BATCH_EXPORT, pendingBatchExport)
        outState.putString(KEY_PENDING_SCAN_BANK, pendingScanBank?.toString())
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        viewModel.refreshUsbStatus()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(usbReceiver) }
        super.onDestroy()
    }

    private var usbPermissionRequestCode = 1001

    private fun requestUsbPermission(device: UsbDevice, bankToRetry: Char?, isBatch: Boolean = false, scanBank: Char? = null) {
        if (device.vendorId != Sp404UsbProtocol.VENDOR_ID || device.productId != Sp404UsbProtocol.PRODUCT_ID) return
        val mgr = usbManager ?: return
        check(!viewModel.state.value.isExporting) { "AN EXPORT IS ALREADY RUNNING" }
        pendingExportBank = bankToRetry
        pendingBatchExport = isBatch
        pendingScanBank = scanBank
        val intent = Intent(ACTION_USB_PERMISSION).setPackage(packageName)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pi = PendingIntent.getBroadcast(this, usbPermissionRequestCode++, intent, flags)
        mgr.requestPermission(device, pi)
    }
}

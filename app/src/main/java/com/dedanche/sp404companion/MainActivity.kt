package com.dedanche.sp404companion

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.media.AudioManager
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.content.ContextCompat
import com.dedanche.sp404companion.core.usb.Sp404UsbProtocol
import com.dedanche.sp404companion.ui.screens.AsciiGeneratorScreen
import com.dedanche.sp404companion.ui.viewmodel.RandomPadGeneratorViewModel

class MainActivity : ComponentActivity() {
    companion object {
        private const val ACTION_USB_PERMISSION = "com.dedanche.sp404companion.USB_PERMISSION"
        private const val KEY_PENDING_EXPORT_BANK = "pending_export_bank"
        private const val KEY_PENDING_BATCH_EXPORT = "pending_batch_export"
        private const val KEY_PENDING_FOLLOWUP_BANK = "pending_followup_bank"
        private const val KEY_PENDING_FOLLOWUP_BATCH = "pending_followup_batch"
    }

    private val viewModel: RandomPadGeneratorViewModel by viewModels()
    private var usbManager: UsbManager? = null
    private var pendingExportBank: Char? = null
    private var pendingBatchExport: Boolean = false
    private var pendingFollowUpFileExportBank: Char? = null
    private var pendingFollowUpBatchFileExport: Boolean = false

    private val createZipLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        viewModel.writeLocalZipToUri(uri)
    }

    private val createBatchZipLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        viewModel.writeBatchZipToUri(uri)
    }

    private val openUnzippedDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        viewModel.writeUnzippedKitToTreeUri(treeUri)
    }

    private val openBatchUnzippedDirLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { treeUri ->
        if (treeUri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
        }
        viewModel.writeBatchUnzippedToTreeUri(treeUri)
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

    private val restoreVaultLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        viewModel.restoreVaultFromUri(uri)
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
                    pendingExportBank = null
                    pendingBatchExport = false
                    if (granted && isBatch) {
                        val launchFollowUp = pendingFollowUpBatchFileExport
                        pendingFollowUpBatchFileExport = false
                        viewModel.exportBatchQueueToSp404(
                            onNeedUsbPermission = { viewModel.notifyUsbPermissionDenied() },
                            deferCollectorCleanup = launchFollowUp,
                            onCompleted = {
                                if (launchFollowUp) {
                                    runOnUiThread {
                                        if (viewModel.state.value.exportAsZip) {
                                            createBatchZipLauncher.launch(viewModel.prepareBatchZipFilename())
                                        } else {
                                            openBatchUnzippedDirLauncher.launch(null)
                                        }
                                    }
                                }
                            }
                        )
                    } else if (granted && bank != null) {
                        val followUpBank = pendingFollowUpFileExportBank
                        pendingFollowUpFileExportBank = null
                        viewModel.exportActiveKitToSp404Bank(
                            bankChar = bank,
                            onNeedUsbPermission = { viewModel.notifyUsbPermissionDenied() },
                            deferCollectorCleanup = followUpBank != null,
                            onCompleted = {
                                if (followUpBank != null) {
                                    runOnUiThread {
                                        if (viewModel.state.value.exportAsZip) {
                                            createZipLauncher.launch(viewModel.prepareLocalZipFilename(followUpBank))
                                        } else {
                                            viewModel.prepareUnzippedExport(followUpBank)
                                            openUnzippedDirLauncher.launch(null)
                                        }
                                    }
                                }
                            }
                        )
                    } else if (!granted && (isBatch || bank != null)) {
                        pendingFollowUpFileExportBank = null
                        pendingFollowUpBatchFileExport = false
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
            pendingFollowUpFileExportBank = savedInstanceState.getString(KEY_PENDING_FOLLOWUP_BANK)?.firstOrNull()
            pendingFollowUpBatchFileExport = savedInstanceState.getBoolean(KEY_PENDING_FOLLOWUP_BATCH, false)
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
            val state by viewModel.state.collectAsState()
            LaunchedEffect(state.orientationMode) {
                requestedOrientation = state.orientationMode.activityOrientation
            }

            AsciiGeneratorScreen(
                viewModel = viewModel,
                onRequestUsbPermission = { device, bank ->
                    requestUsbPermission(device, bank, isBatch = false)
                },
                onRequestBatchUsbPermission = { device ->
                    requestUsbPermission(device, bankToRetry = null, isBatch = true)
                },
                onLaunchLocalZipExport = { bank ->
                    val filename = viewModel.prepareLocalZipFilename(bank)
                    createZipLauncher.launch(filename)
                },
                onLaunchLocalUnzippedExport = { bank ->
                    viewModel.prepareUnzippedExport(bank)
                    openUnzippedDirLauncher.launch(null)
                },
                onScheduleFollowUpFileExport = { bank ->
                    pendingFollowUpFileExportBank = bank
                },
                onLaunchBatchZipExport = {
                    val filename = viewModel.prepareBatchZipFilename()
                    createBatchZipLauncher.launch(filename)
                },
                onLaunchBatchUnzippedExport = {
                    openBatchUnzippedDirLauncher.launch(null)
                },
                onScheduleFollowUpBatchFileExport = {
                    pendingFollowUpBatchFileExport = true
                },
                onLaunchMidiExport = {
                    createMidiLauncher.launch(viewModel.preparePatternMidiFilename())
                },
                onLaunchVaultBackup = {
                    backupVaultLauncher.launch("SP404MK2_USER_VAULT_BACKUP.zip")
                },
                onLaunchVaultRestore = {
                    restoreVaultLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                }
            )
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_PENDING_EXPORT_BANK, pendingExportBank?.toString())
        outState.putBoolean(KEY_PENDING_BATCH_EXPORT, pendingBatchExport)
        outState.putString(KEY_PENDING_FOLLOWUP_BANK, pendingFollowUpFileExportBank?.toString())
        outState.putBoolean(KEY_PENDING_FOLLOWUP_BATCH, pendingFollowUpBatchFileExport)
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

    private fun requestUsbPermission(device: UsbDevice, bankToRetry: Char?, isBatch: Boolean = false) {
        if (device.vendorId != Sp404UsbProtocol.VENDOR_ID || device.productId != Sp404UsbProtocol.PRODUCT_ID) return
        val mgr = usbManager ?: return
        if (viewModel.state.value.isExporting) return
        pendingExportBank = bankToRetry
        pendingBatchExport = isBatch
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

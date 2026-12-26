package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.dedanche.sp404companion.core.audio.AndroidAudioDecoder
import com.dedanche.sp404companion.core.audio.AndroidAudioPlatformBridge
import com.dedanche.sp404companion.core.seq.SeqMidiInput
import com.dedanche.sp404companion.core.seq.SeqProjectStorage
import com.dedanche.sp404companion.core.storage.LocalKitStorage
import com.dedanche.sp404companion.core.storage.PlatformPaths
import com.dedanche.sp404companion.core.storage.PlatformServices
import com.dedanche.sp404companion.core.storage.PresetVaultStorage
import com.dedanche.sp404companion.core.trxs.RolandUsbMidi
import com.dedanche.sp404companion.core.trxs.TrXsAudioPlayer
import com.dedanche.sp404companion.core.usb.Sp404UsbBankExporter
import com.dedanche.sp404companion.core.usb.Sp404UsbMidiTrigger
import com.dedanche.sp404companion.core.usb.UsbPowerMonitor

class AndroidGeneratorViewModel(app: Application) : AndroidViewModel(app) {
    val core: RandomPadGeneratorViewModel = run {
        var vmRef: RandomPadGeneratorViewModel? = null
        val services = PlatformServices(
            paths = PlatformPaths(app.filesDir, app.cacheDir),
            storage = LocalKitStorage(app),
            vaultStorage = PresetVaultStorage(app),
            seqStorage = SeqProjectStorage(app),
            audioDecoder = AndroidAudioDecoder(app),
            audioBridge = AndroidAudioPlatformBridge(app),
            exporter = Sp404UsbBankExporter(app),
            trXsAudioFactory = { previewPlayer -> TrXsAudioPlayer(previewPlayer) },
            rolandUsbMidi = RolandUsbMidi(app.applicationContext),
            midiTrigger = Sp404UsbMidiTrigger(app, viewModelScope) { reason ->
                vmRef?.notifyUsbMidiFailure(reason)
            },
            powerMonitor = UsbPowerMonitor(app),
            seqMidiInputFactory = { onNote ->
                SeqMidiInput(
                    context = app,
                    onNoteOn = onNote,
                    onPerformance = { status, key, value ->
                        vmRef?.receivePerformance(status, key, value)
                    }
                )
            }
        )
        RandomPadGeneratorViewModel(services, viewModelScope).also { vmRef = it }
    }

    override fun onCleared() {
        core.release()
        super.onCleared()
    }
}

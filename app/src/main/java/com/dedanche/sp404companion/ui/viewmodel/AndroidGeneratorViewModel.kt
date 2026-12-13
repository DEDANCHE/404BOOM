package com.dedanche.sp404companion.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope

class AndroidGeneratorViewModel(app: Application) : AndroidViewModel(app) {
    val core = RandomPadGeneratorViewModel(app, viewModelScope)

    override fun onCleared() {
        core.release()
        super.onCleared()
    }
}

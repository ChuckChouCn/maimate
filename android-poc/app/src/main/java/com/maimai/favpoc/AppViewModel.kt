package com.maimai.favpoc

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.maimai.favpoc.data.MaiRepository
import com.maimai.favpoc.sync.SyncController
import com.maimai.favpoc.update.UpdateController

class AppViewModel(application: Application) : AndroidViewModel(application) {
    val repo: MaiRepository = (application as MaiApp).repository
    val sync = SyncController(application)
    val updater = UpdateController(application)

    override fun onCleared() {
        sync.close()
        updater.close()
        super.onCleared()
    }
}

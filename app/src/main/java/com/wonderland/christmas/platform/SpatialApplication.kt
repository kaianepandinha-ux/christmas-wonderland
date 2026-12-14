package com.wonderland.christmas.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.wonderland.christmas.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}

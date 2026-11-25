package com.pico.theelectricfactory.vibelab.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.pico.theelectricfactory.vibelab.mainApp
import com.pico.theelectricfactory.vibelab.settings.AppSettings

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before anything composes: the first frame is already in the saved language.
        AppSettings.init(this)
        launch(::mainApp)
    }
}

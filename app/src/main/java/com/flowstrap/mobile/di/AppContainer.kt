package com.flowstrap.mobile.di

import android.content.Context
import com.flowstrap.mobile.data.real.RealFlowstrapBridge
import com.flowstrap.mobile.domain.bridge.FlowstrapMobileBridge
import com.flowstrap.mobile.i18n.AppStrings

object AppContainer {
    lateinit var bridge: FlowstrapMobileBridge
        private set

    @Synchronized fun initialize(context: Context) {
        val app = context.applicationContext
        AppStrings.initialize(app)
        if (!::bridge.isInitialized) bridge = RealFlowstrapBridge(app)
    }
}

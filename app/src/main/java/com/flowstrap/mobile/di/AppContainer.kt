package com.flowstrap.mobile.di

import android.content.Context
import com.flowstrap.mobile.data.real.RealFlowstrapBridge
import com.flowstrap.mobile.domain.bridge.FlowstrapMobileBridge

object AppContainer {
    lateinit var bridge: FlowstrapMobileBridge
        private set

    @Synchronized fun initialize(context: Context) {
        if (!::bridge.isInitialized) bridge = RealFlowstrapBridge(context.applicationContext)
    }
}

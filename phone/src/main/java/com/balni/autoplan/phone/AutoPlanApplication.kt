package com.balni.autoplan.phone

import android.app.Application

class AutoPlanApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AutoPlanRuntime.init(this)
    }
}

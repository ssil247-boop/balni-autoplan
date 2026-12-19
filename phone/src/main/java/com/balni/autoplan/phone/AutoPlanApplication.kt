package com.balni.autoplan.phone

import android.app.Application

class AutoPlanApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // v1.2 — 자체 크래시 기록기(CrashRecorder)를 가장 먼저 설치한다
        CrashRecorder.install(this)
        try {
            AutoPlanRuntime.init(this)
        } catch (e: Throwable) {
            // 백그라운드·초기화 예외로 앱이 바로 죽지 않게 기록만 남긴다
            CrashRecorder.append(this, Thread.currentThread().name, e)
        }
    }
}

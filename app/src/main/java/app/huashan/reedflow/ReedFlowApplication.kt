package app.huashan.reedflow

import android.app.Application
import app.huashan.reedflow.diagnostics.CrashRecorder

class ReedFlowApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashRecorder.install(this)
    }
}

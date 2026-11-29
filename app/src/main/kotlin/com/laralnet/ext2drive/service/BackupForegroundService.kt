package com.laralnet.ext2drive.service

import android.app.Service
import android.content.Intent
import android.os.IBinder

class BackupForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}

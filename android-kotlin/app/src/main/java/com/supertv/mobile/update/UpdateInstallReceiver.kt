package com.supertv.mobile.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

class UpdateInstallReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_VERSION_NAME = "supertv:version_name"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val versionName = intent.getStringExtra(EXTRA_VERSION_NAME)
            ?: intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
            ?: "nueva"
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }.onFailure {
                        Toast.makeText(context, "Abre el instalador manualmente", Toast.LENGTH_LONG).show()
                    }
                }
            }
            else -> AppUpdater.onInstallStatus(context, status, message, versionName)
        }
    }
}

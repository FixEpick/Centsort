package com.centsort.app.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.util.Log
import com.centsort.app.R
import dagger.hilt.android.AndroidEntryPoint
import java.io.File
import javax.inject.Inject

/**
 * Приёмник статусов PackageInstaller.Session.
 * STATUS_PENDING_USER_ACTION → системный диалог подтверждения;
 * SUCCESS/FAILURE → событие в UpdateBus для snackbar + очистка APK.
 */
@AndroidEntryPoint
class UpdateInstallReceiver : BroadcastReceiver() {

    @Inject
    lateinit var updateBus: UpdateBus

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        val apkPath = intent.getStringExtra(EXTRA_APK_PATH)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirmIntent?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirmIntent) }
                    .onFailure { Log.e(TAG, "startActivity confirm failed", it) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                apkPath?.let { File(it).delete() }
                updateBus.postInstallEvent(
                    UpdateBus.InstallEvent(
                        success = true,
                        message = context.getString(R.string.update_install_success)
                    )
                )
            }
            else -> {
                apkPath?.let { File(it).delete() }
                val reason = message ?: "status $status"
                Log.e(TAG, "install failed: $reason")
                updateBus.postInstallEvent(
                    UpdateBus.InstallEvent(
                        success = false,
                        message = context.getString(R.string.update_install_failed_detail, reason)
                    )
                )
            }
        }
    }

    companion object {
        const val EXTRA_APK_PATH = "apk_path"
        private const val TAG = "UpdateInstall"
    }
}

package com.neurasamu.build.samuline.exec

import android.content.Context
import android.content.pm.PackageManager

object TermuxAvailability {
    const val TERMUX_PACKAGE = "com.termux"
    const val RUN_COMMAND_PERMISSION = "com.termux.permission.RUN_COMMAND"

    fun isTermuxInstalled(context: Context): Boolean {
        return try {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(TERMUX_PACKAGE, 0)
            true
        } catch (e: PackageManager.NameNotFoundException) {
            false
        } catch (e: Exception) {
            false
        }
    }

    fun hasRunCommandPermission(context: Context): Boolean {
        return try {
            context.checkSelfPermission(RUN_COMMAND_PERMISSION) == PackageManager.PERMISSION_GRANTED
        } catch (e: Exception) {
            false
        }
    }

    fun isFullyAvailable(context: Context): Boolean {
        return isTermuxInstalled(context) && hasRunCommandPermission(context)
    }
}

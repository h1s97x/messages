package com.zenkit.messages.permissions

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

/** 短信功能权限：读写短信为必需，接收短信与读取联系人为可选增强。 */
object MessagesPermissions {

    const val READ_SMS = Manifest.permission.READ_SMS
    const val SEND_SMS = Manifest.permission.SEND_SMS
    const val RECEIVE_SMS = Manifest.permission.RECEIVE_SMS
    const val READ_CONTACTS = Manifest.permission.READ_CONTACTS

    val CORE = arrayOf(READ_SMS, SEND_SMS)
    val ALL = arrayOf(READ_SMS, SEND_SMS, RECEIVE_SMS, READ_CONTACTS)

    fun hasCore(context: Context): Boolean = granted(context, READ_SMS) && granted(context, SEND_SMS)

    fun hasContacts(context: Context): Boolean = granted(context, READ_CONTACTS)

    fun openAppSettings(context: Context) {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // 部分定制系统没有应用详情页，忽略即可。
        }
    }

    private fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}

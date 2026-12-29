package com.zenkit.messages.permissions

import android.Manifest
import android.app.role.RoleManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.provider.Telephony

/** 短信功能权限：读写短信为必需，接收短信、读取联系人、通知与电话状态为可选增强。 */
object MessagesPermissions {

    const val READ_SMS = Manifest.permission.READ_SMS
    const val SEND_SMS = Manifest.permission.SEND_SMS
    const val RECEIVE_SMS = Manifest.permission.RECEIVE_SMS
    const val READ_CONTACTS = Manifest.permission.READ_CONTACTS
    const val READ_CALL_LOG = Manifest.permission.READ_CALL_LOG
    const val READ_PHONE_STATE = Manifest.permission.READ_PHONE_STATE
    const val POST_NOTIFICATIONS = Manifest.permission.POST_NOTIFICATIONS

    val CORE = arrayOf(READ_SMS, SEND_SMS)

    /** 兼容旧调用：全部声明权限。 */
    val ALL = arrayOf(READ_SMS, SEND_SMS, RECEIVE_SMS, READ_CONTACTS)

    /** 当前设备上可申请的可选权限（随系统版本与硬件裁剪）。 */
    fun optional(context: Context): Array<String> {
        val list = ArrayList<String>(5)
        list += RECEIVE_SMS
        list += READ_CONTACTS
        list += READ_CALL_LOG
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) list += POST_NOTIFICATIONS
        val pm = context.packageManager
        if (pm.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) list += READ_PHONE_STATE
        return list.toTypedArray()
    }

    /** 尚未授予的可选权限（用于决定是否弹出可选权限申请）。 */
    fun missingOptional(context: Context): Array<String> = optional(context).filterNot { granted(context, it) }.toTypedArray()

    fun hasCore(context: Context): Boolean = granted(context, READ_SMS) && granted(context, SEND_SMS)

    fun hasContacts(context: Context): Boolean = granted(context, READ_CONTACTS)

    fun hasCallLog(context: Context): Boolean = granted(context, READ_CALL_LOG)

    fun hasNotifications(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || granted(context, POST_NOTIFICATIONS)

    fun hasPhoneState(context: Context): Boolean = granted(context, READ_PHONE_STATE)

    /** 当前应用是否为系统默认短信应用。 */
    fun isDefaultSmsApp(context: Context): Boolean {
        val pkg = context.packageName
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
            if (roleManager.isRoleHeld(RoleManager.ROLE_SMS)) return true
        }
        return Telephony.Sms.getDefaultSmsPackage(context) == pkg
    }

    /**
     * 构造「设为默认短信应用」的系统请求 Intent；设备不支持短信角色时返回 null。
     * 需要在 Activity 中通过 launcher 启动，不要加 NEW_TASK。
     */
    fun createRequestDefaultSmsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(RoleManager::class.java)
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_SMS)) {
                return roleManager.createRequestRoleIntent(RoleManager.ROLE_SMS)
            }
        }
        return Intent(Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT).putExtra(
            Telephony.Sms.Intents.EXTRA_PACKAGE_NAME,
            context.packageName,
        )
    }

    /** 打开系统应用详情页；设备没有对应页面时返回 false。 */
    fun openAppSettings(context: Context): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun granted(context: Context, permission: String): Boolean =
        context.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
}

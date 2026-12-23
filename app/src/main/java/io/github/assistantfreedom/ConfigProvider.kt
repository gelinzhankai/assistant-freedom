package io.github.assistantfreedom

import android.content.ContentProvider
import android.content.ContentValues
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Process

class ConfigProvider : ContentProvider() {
    companion object {
        val URI: Uri = Uri.parse("content://io.github.assistantfreedom.config")
        const val GET = "get_config"
    }

    override fun onCreate() = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val ctx = context ?: return Bundle.EMPTY
        if (method != GET) return Bundle.EMPTY
        val uid = Binder.getCallingUid()
        if (uid != Process.myUid() && uid != Process.SYSTEM_UID && uid != Process.ROOT_UID &&
            ctx.packageManager.getPackagesForUid(uid)?.contains("com.miui.voiceassist") != true
        ) return Bundle.EMPTY
        val config = ConfigStore.read(ctx)
        return Bundle().apply {
            putString(ConfigStore.TARGET, config.target)
            putBoolean(ConfigStore.INTERCEPT, config.intercept)
            putBoolean(ConfigStore.BLOCK, config.block)
        }
    }

    override fun getType(uri: Uri) = null
    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?) = null
    override fun insert(uri: Uri, values: ContentValues?) = throw UnsupportedOperationException()
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, selection: String?,
                        selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
}

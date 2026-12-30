package com.zenkit.messages.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import android.util.LruCache
import com.zenkit.messages.domain.format.PhoneNumber
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.InputStream

/**
 * 联系人头像照片缓存：按号码通过 PhoneLookup 找到联系人后读取照片并降采样缓存。
 * 无 READ_CONTACTS 权限、无照片或查询失败时返回 null，由头像组件回退到首字母。
 */
object ContactPhotoCache {

    private const val DEFAULT_SIZE_PX = 128

    private val cache = object : LruCache<String, Bitmap>(64) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }
    private val lock = Any()
    private val missing = HashSet<String>()
    private val _revision = MutableStateFlow(0)
    val revision: StateFlow<Int> = _revision.asStateFlow()

    fun peek(address: String): Bitmap? {
        val key = keyOf(address)
        if (key.isEmpty()) return null
        return cache.get(key)
    }

    fun load(context: Context, address: String, maxSizePx: Int = DEFAULT_SIZE_PX): Bitmap? {
        val key = keyOf(address)
        if (key.isEmpty()) return null
        cache.get(key)?.let { return it }
        synchronized(lock) { if (key in missing) return null }
        val bitmap = runCatching { query(context.applicationContext, address, maxSizePx) }.getOrNull()
        if (bitmap != null) {
            cache.put(key, bitmap)
        } else {
            synchronized(lock) { missing += key }
        }
        return bitmap
    }

    /** 通讯录变更或权限变化后清空缓存并通知头像重新加载。 */
    fun invalidate() {
        cache.evictAll()
        synchronized(lock) { missing.clear() }
        _revision.value += 1
    }

    private fun keyOf(address: String): String =
        PhoneNumber.canonicalKey(address).ifEmpty { address.trim() }

    private fun query(context: Context, address: String, maxSizePx: Int): Bitmap? {
        if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            return null
        }
        val resolver = context.contentResolver
        val lookupUri = Uri.withAppendedPath(
            ContactsContract.PhoneLookup.CONTENT_FILTER_URI,
            Uri.encode(address.trim()),
        )
        var contactId = -1L
        var photoUri: Uri? = null
        resolver.query(
            lookupUri,
            arrayOf(ContactsContract.PhoneLookup._ID, ContactsContract.PhoneLookup.PHOTO_URI),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                if (!cursor.isNull(0)) contactId = cursor.getLong(0)
                if (!cursor.isNull(1)) photoUri = cursor.getString(1)?.takeIf { it.isNotBlank() }?.let(Uri::parse)
            }
        }
        if (contactId > 0) {
            val contactUri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, contactId)
            ContactsContract.Contacts.openContactPhotoInputStream(resolver, contactUri, true)?.use { input ->
                return decode(input, maxSizePx)
            }
        }
        val direct = photoUri ?: return null
        resolver.openInputStream(direct)?.use { input ->
            return decode(input, maxSizePx)
        }
        return null
    }

    private fun decode(stream: InputStream, maxSizePx: Int): Bitmap? {
        val bytes = stream.readBytes()
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val target = maxSizePx.coerceAtLeast(1)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= target && bounds.outHeight / (sample * 2) >= target) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }
}

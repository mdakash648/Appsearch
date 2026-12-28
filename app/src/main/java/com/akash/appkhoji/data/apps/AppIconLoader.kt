package com.akash.appkhoji.data.apps

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.UserManager
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Loads app launcher icons at runtime (including Dual Apps profiles) with a bounded in-memory LRU cache.
 */
class AppIconLoader(context: Context) {
    private val appContext = context.applicationContext
    private val launcherApps = appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = appContext.getSystemService(Context.USER_SERVICE) as UserManager
    private val iconSizePx = (48 * appContext.resources.displayMetrics.density).toInt().coerceAtLeast(96)

    private val cache = object : LruCache<String, ImageBitmap>(180) {}

    fun getCached(key: String): ImageBitmap? = cache.get(key)

    suspend fun load(
        packageName: String,
        activity: String,
        userSerial: Long,
    ): ImageBitmap? {
        val key = "$packageName/$activity#$userSerial"
        cache.get(key)?.let { return it }

        return withContext(Dispatchers.IO) {
            cache.get(key)?.let { return@withContext it }
            val userHandle = userManager.getUserForSerialNumber(userSerial) ?: return@withContext null
            val component = ComponentName(packageName, activity)
            val drawable = runCatching {
                val info = launcherApps.resolveActivity(
                    android.content.Intent(android.content.Intent.ACTION_MAIN).apply {
                        addCategory(android.content.Intent.CATEGORY_LAUNCHER)
                        this.component = component
                    },
                    userHandle,
                )
                info?.getBadgedIcon(appContext.resources.displayMetrics.densityDpi)
                    ?: appContext.packageManager.getApplicationIcon(packageName)
            }.getOrNull() ?: return@withContext null

            val bitmap = drawableToBitmap(drawable, iconSizePx)
            val imageBitmap = bitmap.asImageBitmap()
            cache.put(key, imageBitmap)
            imageBitmap
        }
    }

    fun evictPackage(packageName: String) {
        val snapshot = cache.snapshot().keys
        snapshot.filter { it.startsWith("$packageName/") }.forEach { cache.remove(it) }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            val src = drawable.bitmap
            if (src.width <= sizePx * 2 && src.height <= sizePx * 2) {
                return src
            }
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }
}

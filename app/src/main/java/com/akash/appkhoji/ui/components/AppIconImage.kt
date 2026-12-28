package com.akash.appkhoji.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.akash.appkhoji.data.apps.AppIconLoader

@Composable
fun AppIconImage(
    iconLoader: AppIconLoader,
    packageName: String,
    activity: String,
    userSerial: Long,
    label: String,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val key = "$packageName/$activity#$userSerial"
    val bitmap by produceState<ImageBitmap?>(
        initialValue = iconLoader.getCached(key),
        key1 = key,
    ) {
        if (value == null) {
            value = iconLoader.load(packageName, activity, userSerial)
        }
    }

    val shape = RoundedCornerShape(12.dp)
    val loaded = bitmap
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = label,
            modifier = modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label.firstOrNull()?.uppercase() ?: "?",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

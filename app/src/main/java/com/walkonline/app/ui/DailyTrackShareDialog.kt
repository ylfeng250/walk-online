package com.walkonline.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.walkonline.app.BuildConfig
import com.walkonline.app.map.MapLayerType
import com.walkonline.app.share.DailyPosterModel
import com.walkonline.app.share.DailyTrackPosterRenderer
import com.walkonline.app.share.PosterTheme
import com.walkonline.app.ui.components.SegmentOption
import com.walkonline.app.ui.components.SegmentedPillBar
import com.walkonline.app.ui.theme.WalkTheme
import kotlinx.coroutines.launch

@Composable
fun DailyTrackShareDialog(
    model: DailyPosterModel,
    mapLayer: MapLayerType,
    onDismiss: () -> Unit,
    onSaveToGallery: suspend (Bitmap, String) -> Unit,
    onShareBitmap: suspend (Bitmap, String) -> Unit
) {
    val colors = WalkTheme.colors
    var selectedTheme by remember {
        mutableStateOf(if (colors.isDark) PosterTheme.DARK else PosterTheme.LIGHT)
    }
    var showMapTiles by remember { mutableStateOf(false) }
    var renderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isRendering by remember { mutableStateOf(true) }
    var isSavingOrSharing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    val themeOptions = remember {
        listOf(
            SegmentOption(PosterTheme.DARK, PosterTheme.DARK.displayName, Icons.Default.DarkMode),
            SegmentOption(PosterTheme.LIGHT, PosterTheme.LIGHT.displayName, Icons.Default.LightMode)
        )
    }

    LaunchedEffect(model, selectedTheme, showMapTiles, mapLayer) {
        isRendering = true
        val bmp = runCatching {
            DailyTrackPosterRenderer.render(
                model = model,
                theme = selectedTheme,
                showMapTiles = showMapTiles,
                mapLayer = mapLayer,
                userAgent = "WalkOnline/${BuildConfig.VERSION_NAME} (Android)"
            )
        }.getOrNull()
        if (bmp != null) {
            renderedBitmap = bmp
        }
        isRendering = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "每日轨迹分享图",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${model.dateKey} · 1080×1440 高清 PNG",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceElevated)
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "关闭",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Poster Preview (3:4)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(3f / 4f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceElevated),
                    contentAlignment = Alignment.Center
                ) {
                    val bmp = renderedBitmap
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "每日轨迹海报预览",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (isRendering) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.25f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                // Theme Segmented Bar + Map Backdrop Toggle Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SegmentedPillBar(
                        options = themeOptions,
                        selected = selectedTheme,
                        onSelect = { selectedTheme = it },
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (showMapTiles) colors.accentSoft else colors.surfaceElevated,
                        border = BorderStroke(
                            1.dp,
                            if (showMapTiles) colors.accent else colors.borderSubtle
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { showMapTiles = !showMapTiles }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                Icons.Default.Map,
                                contentDescription = null,
                                tint = if (showMapTiles) colors.accentOnSoft else colors.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "底图",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontWeight = if (showMapTiles) FontWeight.Bold else FontWeight.Medium
                                ),
                                color = if (showMapTiles) colors.accentOnSoft else colors.textSecondary
                            )
                        }
                    }
                }

                // Primary Actions: Save to Gallery & Share
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .clickable(
                                enabled = renderedBitmap != null && !isRendering && !isSavingOrSharing
                            ) {
                                val bmp = renderedBitmap ?: return@clickable
                                scope.launch {
                                    isSavingOrSharing = true
                                    onSaveToGallery(bmp, model.dateKey)
                                    isSavingOrSharing = false
                                }
                            }
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Download,
                                contentDescription = null,
                                tint = colors.textPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "保存到相册",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textPrimary
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val bmp = renderedBitmap ?: return@Button
                            scope.launch {
                                isSavingOrSharing = true
                                onShareBitmap(bmp, model.dateKey)
                                isSavingOrSharing = false
                            }
                        },
                        enabled = renderedBitmap != null && !isRendering && !isSavingOrSharing,
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = colors.accent,
                            contentColor = colors.onAccent
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("分享图片", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

package com.example.editor.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.Camera
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.editor.model.AiMagicAction
import com.example.editor.model.EditorTool
import com.example.editor.model.FilterPresets
import com.example.editor.model.RecentEditRecord
import com.example.editor.model.SamplePhoto
import com.example.editor.model.SamplePhotos
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBright
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.OnAmber
import com.example.ui.theme.PrismBorderBrush
import com.example.ui.theme.PrismContainer
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismGradientBrush
import com.example.ui.theme.PrismRose
import com.example.ui.theme.PrismViolet
import com.example.ui.theme.SlateMuted
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class HomeQuickTool(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color,
)

private val HomeAiHighlights = listOf(
    HomeQuickTool("unblur", "Unblur", "Crisp clarity", Icons.Rounded.BlurOff, PrismCyan),
    HomeQuickTool("remove_bg", "Remove BG", "Studio cutout", Icons.Rounded.LayersClear, PrismViolet),
    HomeQuickTool("reflection", "No Glare", "Drop reflections", Icons.Rounded.Flare, AmberBright),
    HomeQuickTool("prompt", "Open AI", "Prompt any edit", Icons.Rounded.AutoAwesome, PrismRose),
    HomeQuickTool("enhance", "Enhance", "Pro auto-grade", Icons.Rounded.AutoFixHigh, Color(0xFF34D399)),
)

@Composable
fun HomeScreen(
    recentEdits: List<RecentEditRecord>,
    isCloudSynced: Boolean,
    userDisplayName: String?,
    onSignOut: () -> Unit,
    onPickPhoto: () -> Unit,
    onOpenSample: (SamplePhoto, EditorTool) -> Unit,
    onOpenRecent: (RecentEditRecord) -> Unit,
    onDeleteRecent: (String) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .drawBehind {
                // Luminous dual-tone studio rim glow (violet top-left, warm amber top-right)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(PrismViolet.copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.14f, size.height * 0.06f),
                        radius = size.width * 0.72f,
                    ),
                    center = Offset(size.width * 0.14f, size.height * 0.06f),
                    radius = size.width * 0.72f,
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(AmberAccent.copy(alpha = 0.15f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.width * 0.75f,
                    ),
                    center = Offset(size.width * 0.88f, size.height * 0.12f),
                    radius = size.width * 0.75f,
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        val isWide = maxWidth >= 600.dp

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 900.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = contentPadding.calculateTopPadding() + 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 30.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item {
                StudioHeader(
                    isCloudSynced = isCloudSynced,
                    userDisplayName = userDisplayName,
                    onSignOut = onSignOut,
                )
            }

            // Editorial layered Hero Card with floating photo previews & Open Photo CTA
            item {
                EditorialHeroCard(
                    onPickPhoto = onPickPhoto,
                    onTrySampleAi = { onOpenSample(SamplePhotos[0], EditorTool.AI) },
                )
            }

            // AI Magic Suite Horizontal Highlight Strip
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = PrismViolet,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = stringResource(R.string.quick_ai_heading),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                        }
                        Text(
                            text = "${AiMagicAction.entries.size} TOOLS",
                            style = MaterialTheme.typography.labelSmall,
                            color = PrismCyan,
                        )
                    }
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(HomeAiHighlights, key = { it.id }) { tool ->
                            HomeAiToolCard(
                                tool = tool,
                                onClick = onPickPhoto,
                            )
                        }
                    }
                }
            }

            // Recent Edits Section
            if (recentEdits.isNotEmpty()) {
                item {
                    RecentEditsSection(
                        records = recentEdits,
                        onOpenRecent = onOpenRecent,
                        onDeleteRecent = onDeleteRecent,
                    )
                }
            }

            // Sample Studio Showcase
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.practice_studio_heading),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                        )
                        Text(
                            text = "${SamplePhotos.size} SHOTS",
                            style = MaterialTheme.typography.labelSmall,
                            color = SlateMuted,
                        )
                    }
                    Text(
                        text = stringResource(R.string.practice_studio_subtitle),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted,
                    )
                }
            }

            if (isWide) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        SamplePhotos.forEach { sample ->
                            SamplePhotoCard(
                                sample = sample,
                                aspectRatio = 0.85f,
                                onClick = { onOpenSample(sample, EditorTool.AI) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            } else {
                item {
                    SamplePhotoCard(
                        sample = SamplePhotos[0],
                        aspectRatio = 16f / 10f,
                        onClick = { onOpenSample(SamplePhotos[0], EditorTool.AI) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        SamplePhotoCard(
                            sample = SamplePhotos[1],
                            aspectRatio = 0.78f,
                            onClick = { onOpenSample(SamplePhotos[1], EditorTool.AI) },
                            modifier = Modifier.weight(1f),
                        )
                        SamplePhotoCard(
                            sample = SamplePhotos[2],
                            aspectRatio = 0.78f,
                            onClick = { onOpenSample(SamplePhotos[2], EditorTool.AI) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHeader(
    isCloudSynced: Boolean,
    userDisplayName: String?,
    onSignOut: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(PrismGradientBrush),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Camera,
                    contentDescription = null,
                    tint = ObsidianBg,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (isCloudSynced) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDone,
                            contentDescription = null,
                            tint = PrismCyan,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    Text(
                        text = if (isCloudSynced) {
                            stringResource(R.string.cloud_synced_badge)
                        } else {
                            stringResource(R.string.brand_tagline)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isCloudSynced) PrismCyan else SlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (!userDisplayName.isNullOrBlank()) {
                val initial = userDisplayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "U"
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(PrismContainer)
                        .border(1.dp, PrismBorderBrush, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = initial,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                    )
                }
            }
            IconButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("sign_out_button"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = stringResource(R.string.auth_sign_out),
                    tint = SlateMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun EditorialHeroCard(
    onPickPhoto: () -> Unit,
    onTrySampleAi: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .border(1.dp, PrismBorderBrush, RoundedCornerShape(28.dp)),
        color = ObsidianSurface,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            PrismContainer.copy(alpha = 0.65f),
                            ObsidianSurface,
                            Color(0xFF1D1812),
                        ),
                    )
                )
                .padding(20.dp),
        ) {
            // Layered subtle overlapping editorial thumbnails (right decorative cluster)
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .width(122.dp)
                    .height(132.dp),
            ) {
                val portraitPainter = if (LocalInspectionMode.current) painterResource(SamplePhotos[1].drawableRes) else null
                val neonPainter = if (LocalInspectionMode.current) painterResource(SamplePhotos[2].drawableRes) else null
                AsyncImage(
                    model = SamplePhotos[2].drawableRes,
                    contentDescription = null,
                    placeholder = neonPainter,
                    error = neonPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(82.dp)
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = 2.dp)
                        .rotate(9f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(16.dp)),
                )
                AsyncImage(
                    model = SamplePhotos[1].drawableRes,
                    contentDescription = null,
                    placeholder = portraitPainter,
                    error = portraitPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(90.dp)
                        .align(Alignment.BottomStart)
                        .offset(x = (-6).dp, y = (-2).dp)
                        .rotate(-6f)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.5.dp, AmberBright.copy(alpha = 0.7f), RoundedCornerShape(16.dp)),
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth(0.68f),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Shoot. Unblur.\nTransform.",
                        style = MaterialTheme.typography.headlineLarge.copy(lineHeight = 32.sp),
                        color = Color.White,
                    )
                    Text(
                        text = "AI restoration, cutouts, anti-glare & pro grading.",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AmberAccent,
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onPickPhoto)
                            .testTag("open_photo_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = stringResource(R.string.open_photo_title),
                                tint = OnAmber,
                                modifier = Modifier.size(19.dp),
                            )
                            Text(
                                text = "Open",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = OnAmber,
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = ObsidianSurfaceHigh.copy(alpha = 0.9f),
                        modifier = Modifier
                            .height(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, PrismViolet.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .clickable(onClick = onTrySampleAi)
                            .testTag("try_ai_demo_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = PrismViolet,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Try AI",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeAiToolCard(
    tool: HomeQuickTool,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = ObsidianSurface,
        modifier = Modifier
            .width(114.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, tool.accent.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("home_ai_tool_${tool.id}"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(tool.accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = tool.title,
                    tint = tool.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    maxLines = 1,
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                    color = SlateMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun RecentEditsSection(
    records: List<RecentEditRecord>,
    onOpenRecent: (RecentEditRecord) -> Unit,
    onDeleteRecent: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.recent_edits_heading),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "${records.size} SAVED",
                style = MaterialTheme.typography.labelSmall,
                color = AmberBright,
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(records, key = { it.id }) { record ->
                RecentEditCard(
                    record = record,
                    onClick = { onOpenRecent(record) },
                    onDelete = { onDeleteRecent(record.id) },
                )
            }
        }
    }
}

@Composable
private fun RecentEditCard(
    record: RecentEditRecord,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val sampleRes = if (record.sourceType == "sample") {
        SamplePhotos.firstOrNull { it.id == record.sourceKey }?.drawableRes
    } else null
    val model: Any = sampleRes ?: record.sourceKey
    val presetName = FilterPresets.byId(record.presetId).name
    val formattedDate = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(record.updatedAtMillis))

    Surface(
        modifier = Modifier
            .width(164.dp)
            .testTag("recent_edit_card_${record.id}")
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, ObsidianBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick),
        color = ObsidianSurface,
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
                    .background(ObsidianSurfaceHigh),
            ) {
                val previewPainter = if (LocalInspectionMode.current && sampleRes != null) {
                    painterResource(sampleRes)
                } else null
                AsyncImage(
                    model = model,
                    contentDescription = record.title,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.25f), Color.Transparent, Color.Black.copy(alpha = 0.6f)),
                            )
                        ),
                )
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("delete_recent_${record.id}"),
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_delete),
                            tint = Color.White,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = Color.Black.copy(alpha = 0.68f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp),
                ) {
                    Text(
                        text = presetName.uppercase(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AmberBright,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = null,
                        tint = SlateMuted,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = "${record.editCount} edits • $formattedDate",
                        style = MaterialTheme.typography.bodySmall,
                        color = SlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun SamplePhotoCard(
    sample: SamplePhoto,
    aspectRatio: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(sample.drawableRes)
    } else null

    Box(
        modifier = modifier
            .aspectRatio(aspectRatio)
            .testTag("sample_photo_${sample.id}")
            .clip(RoundedCornerShape(22.dp))
            .border(1.dp, ObsidianBorder.copy(alpha = 0.9f), RoundedCornerShape(22.dp))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = sample.drawableRes,
            contentDescription = stringResource(sample.titleRes),
            placeholder = previewPainter,
            error = previewPainter,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Transparent,
                            0.48f to Color.Transparent,
                            1.0f to Color(0xE608090C),
                        ),
                    )
                ),
        )
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = Color(0xBB101218),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(10.dp)
                .border(1.dp, PrismViolet.copy(alpha = 0.45f), RoundedCornerShape(999.dp)),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = PrismViolet,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = "AI EDIT",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    letterSpacing = 0.6.sp,
                )
            }
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = stringResource(sample.titleRes),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(sample.metaRes),
                style = MaterialTheme.typography.bodySmall,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

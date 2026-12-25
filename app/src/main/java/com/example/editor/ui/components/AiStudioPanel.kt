package com.example.editor.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BlurOff
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FaceRetouchingNatural
import androidx.compose.material.icons.rounded.Flare
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.editor.model.AiAutoGradeRecipe
import com.example.editor.model.AiMagicAction
import com.example.editor.model.BgBackdropStyle
import com.example.editor.viewmodel.AiEditUiState
import com.example.editor.viewmodel.AiRecipeUiState
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.AmberBright
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianSurfaceHigh
import com.example.ui.theme.ObsidianSurfaceHighest
import com.example.ui.theme.OnAmber
import com.example.ui.theme.PrismBorderBrush
import com.example.ui.theme.PrismContainer
import com.example.ui.theme.PrismCyan
import com.example.ui.theme.PrismGradientBrush
import com.example.ui.theme.PrismViolet
import com.example.ui.theme.SlateMuted

private val QuickAiIdeas = listOf(
    "Golden sunset sky",
    "Remove background clutter",
    "Vintage 90s film grain",
    "Add soft dreamy bokeh",
    "Cinematic night rain",
)

@Composable
fun AiStudioPanel(
    aiEditUiState: AiEditUiState,
    aiRecipeUiState: AiRecipeUiState,
    selectedBackdrop: BgBackdropStyle,
    promptDraft: String,
    lastAiActionLabel: String?,
    onPromptChange: (String) -> Unit,
    onRunCustomPrompt: (String?) -> Unit,
    onRunMagicAction: (AiMagicAction) -> Unit,
    onSelectBackdrop: (BgBackdropStyle) -> Unit,
    onRetry: () -> Unit,
    onDismissError: () -> Unit,
    onAnalyzePhoto: () -> Unit,
    onApplyRecipe: (AiAutoGradeRecipe) -> Unit,
    onDismissRecipe: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isBusy = aiEditUiState is AiEditUiState.Processing
    var showBackdropPicker by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Error banner with Retry
        AnimatedVisibility(visible = aiEditUiState is AiEditUiState.Error) {
            val msg = (aiEditUiState as? AiEditUiState.Error)?.message.orEmpty()
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = CoralDanger.copy(alpha = 0.14f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp)
                    .border(1.dp, CoralDanger.copy(alpha = 0.45f), RoundedCornerShape(14.dp)),
            ) {
                Row(
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.ErrorOutline, contentDescription = null, tint = CoralDanger, modifier = Modifier.size(18.dp))
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.testTag("ai_retry_button"),
                    ) {
                        Text(stringResource(R.string.action_retry), color = AmberBright, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismissError) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_dismiss), tint = SlateMuted, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Open AI Smart Prompt Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(ObsidianSurfaceHigh)
                .border(1.dp, PrismBorderBrush, RoundedCornerShape(16.dp))
                .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = PrismViolet,
                modifier = Modifier.size(18.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (promptDraft.isEmpty()) {
                    Text(
                        text = stringResource(R.string.ai_prompt_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SlateMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = promptDraft,
                    onValueChange = { if (it.length <= 180) onPromptChange(it) },
                    singleLine = true,
                    enabled = !isBusy,
                    textStyle = TextStyle(
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(PrismViolet),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { onRunCustomPrompt(null) }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                        .testTag("ai_prompt_input"),
                )
            }
            // Analyze / Smart Grade quick icon
            IconButton(
                onClick = onAnalyzePhoto,
                enabled = !isBusy && aiRecipeUiState !is AiRecipeUiState.Analyzing,
                modifier = Modifier.testTag("ai_analyze_button"),
            ) {
                if (aiRecipeUiState is AiRecipeUiState.Analyzing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = PrismCyan,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Psychology,
                        contentDescription = stringResource(R.string.ai_auto_grade_title),
                        tint = PrismCyan,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            // Send AI edit prompt
            IconButton(
                onClick = { onRunCustomPrompt(null) },
                enabled = !isBusy && promptDraft.isNotBlank(),
                modifier = Modifier.testTag("ai_prompt_send_button"),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            if (!isBusy && promptDraft.isNotBlank()) PrismGradientBrush
                            else SolidColor(ObsidianSurfaceHighest)
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Apply AI prompt",
                        tint = if (!isBusy && promptDraft.isNotBlank()) ObsidianBg else SlateMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        // Smart Auto-Grade Recipe Card (when analyzed)
        AnimatedVisibility(visible = aiRecipeUiState is AiRecipeUiState.Ready || aiRecipeUiState is AiRecipeUiState.Error) {
            when (aiRecipeUiState) {
                is AiRecipeUiState.Ready -> {
                    val r = aiRecipeUiState.recipe
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = PrismContainer.copy(alpha = 0.72f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .border(1.dp, PrismViolet.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "AI LOOK • ${r.lookTitle.uppercase()}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrismCyan,
                                )
                                Text(
                                    text = r.critique,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.88f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Button(
                                onClick = { onApplyRecipe(r) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = AmberAccent,
                                    contentColor = OnAmber,
                                ),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("ai_apply_recipe_button"),
                            ) {
                                Text(stringResource(R.string.action_apply), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            IconButton(onClick = onDismissRecipe) {
                                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_dismiss), tint = SlateMuted, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                is AiRecipeUiState.Error -> {
                    Text(
                        text = aiRecipeUiState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = CoralDanger,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
                else -> Unit
            }
        }

        // Remove BG Backdrop style chips (toggled when tapping BG style pill or after Remove BG)
        AnimatedVisibility(visible = showBackdropPicker) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.ai_bg_style_label).uppercase(),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = SlateMuted,
                )
                BgBackdropStyle.entries.forEach { bg ->
                    val selected = bg == selectedBackdrop
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectBackdrop(bg) },
                        label = { Text(bg.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrismContainer,
                            selectedLabelColor = PrismViolet,
                            containerColor = ObsidianSurfaceHigh,
                            labelColor = SlateMuted,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = ObsidianBorder,
                            selectedBorderColor = PrismViolet,
                        ),
                    )
                }
                Button(
                    onClick = {
                        showBackdropPicker = false
                        onRunMagicAction(AiMagicAction.REMOVE_BG)
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrismViolet,
                        contentColor = ObsidianBg,
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("ai_confirm_remove_bg_button"),
                ) {
                    Text("Cutout", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Primary AI Magic Actions Carousel (Unblur, Remove BG, Remove Reflection, Enhance, Night, Sky, Retouch, Relight)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            items(AiMagicAction.entries, key = { it.name }) { action ->
                val isRecent = lastAiActionLabel == action.title
                val accentColor = when (action) {
                    AiMagicAction.UNBLUR -> PrismCyan
                    AiMagicAction.REMOVE_BG -> PrismViolet
                    AiMagicAction.REMOVE_REFLECTION -> AmberBright
                    AiMagicAction.MAGIC_ENHANCE -> Color(0xFFF472B6)
                    AiMagicAction.LOW_LIGHT -> Color(0xFF60A5FA)
                    AiMagicAction.SKY_GLOW -> AmberAccent
                    AiMagicAction.PORTRAIT_RETOUCH -> Color(0xFF34D399)
                    AiMagicAction.RELIGHT -> PrismViolet
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isRecent) PrismContainer.copy(alpha = 0.8f) else ObsidianSurfaceHigh,
                    modifier = Modifier
                        .width(88.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(
                            width = if (isRecent) 1.5.dp else 1.dp,
                            color = if (isRecent) accentColor.copy(alpha = 0.85f) else ObsidianBorder.copy(alpha = 0.8f),
                            shape = RoundedCornerShape(16.dp),
                        )
                        .clickable(enabled = !isBusy) {
                            if (action == AiMagicAction.REMOVE_BG && !showBackdropPicker) {
                                showBackdropPicker = true
                            } else {
                                onRunMagicAction(action)
                            }
                        }
                        .testTag("ai_action_${action.name.lowercase()}"),
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = iconForAiAction(action),
                                contentDescription = action.title,
                                tint = accentColor,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Text(
                            text = action.title,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 11.sp,
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = action.subtitle,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 9.sp),
                            color = SlateMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Open AI Quick Idea Chips
        if (promptDraft.isEmpty() && !showBackdropPicker && aiRecipeUiState !is AiRecipeUiState.Ready) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                QuickAiIdeas.forEach { idea ->
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = ObsidianSurfaceHigh.copy(alpha = 0.7f),
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(1.dp, ObsidianBorder.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                            .clickable(enabled = !isBusy) { onRunCustomPrompt(idea) },
                    ) {
                        Text(
                            text = "✦ $idea",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
                            color = SlateMuted,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun iconForAiAction(action: AiMagicAction): ImageVector = when (action) {
    AiMagicAction.UNBLUR -> Icons.Rounded.BlurOff
    AiMagicAction.REMOVE_BG -> Icons.Rounded.LayersClear
    AiMagicAction.REMOVE_REFLECTION -> Icons.Rounded.Flare
    AiMagicAction.MAGIC_ENHANCE -> Icons.Rounded.AutoFixHigh
    AiMagicAction.LOW_LIGHT -> Icons.Rounded.NightlightRound
    AiMagicAction.SKY_GLOW -> Icons.Rounded.WbSunny
    AiMagicAction.PORTRAIT_RETOUCH -> Icons.Rounded.FaceRetouchingNatural
    AiMagicAction.RELIGHT -> Icons.Rounded.ContentCut
}

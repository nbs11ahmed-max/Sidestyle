package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.engine.ArenaFrame
import com.example.engine.PresetRoutines
import com.example.engine.TrickEvent
import com.example.engine.TrickRoutine
import com.example.ui.components.ArenaCanvas
import com.example.ui.components.VirtualControlsHud
import com.example.ui.theme.ArenaCardBorder
import com.example.ui.theme.ArenaMidnight
import com.example.ui.theme.ArenaSurface
import com.example.ui.theme.ArenaSurfaceVariant
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.HyperMagenta
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.OrbitronFontFamily
import com.example.ui.theme.ResetEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ArenaScreen(
    frame: ArenaFrame,
    activeRoutine: TrickRoutine,
    aiAutopilot: Boolean,
    isRecording: Boolean,
    recordingDurationSec: Float,
    recentTricks: List<TrickEvent>,
    onSelectRoutine: (TrickRoutine) -> Unit,
    onToggleAutopilot: (Boolean) -> Unit,
    onToggleRecording: () -> Unit,
    onResetArena: () -> Unit,
    onOpenAiDirector: () -> Unit,
    onJoystickChange: (Boolean, Float, Float) -> Unit,
    onBoostChange: (Boolean) -> Unit,
    onJumpPress: () -> Unit,
    onStallPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(ArenaMidnight)
    ) {
        val isWide = maxWidth >= 820.dp

        if (isWide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ArenaViewportBox(
                    frame = frame,
                    aiAutopilot = aiAutopilot,
                    isRecording = isRecording,
                    recordingDurationSec = recordingDurationSec,
                    onResetArena = onResetArena,
                    onJoystickChange = onJoystickChange,
                    onBoostChange = onBoostChange,
                    onJumpPress = onJumpPress,
                    onStallPress = onStallPress,
                    modifier = Modifier
                        .weight(1.45f)
                        .fillMaxHeight()
                )
                ArenaControlPanel(
                    frame = frame,
                    activeRoutine = activeRoutine,
                    aiAutopilot = aiAutopilot,
                    isRecording = isRecording,
                    recentTricks = recentTricks,
                    onSelectRoutine = onSelectRoutine,
                    onToggleAutopilot = onToggleAutopilot,
                    onToggleRecording = onToggleRecording,
                    onOpenAiDirector = onOpenAiDirector,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .verticalScroll(rememberScrollState())
                )
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ArenaViewportBox(
                    frame = frame,
                    aiAutopilot = aiAutopilot,
                    isRecording = isRecording,
                    recordingDurationSec = recordingDurationSec,
                    onResetArena = onResetArena,
                    onJoystickChange = onJoystickChange,
                    onBoostChange = onBoostChange,
                    onJumpPress = onJumpPress,
                    onStallPress = onStallPress,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                )

                ArenaControlPanel(
                    frame = frame,
                    activeRoutine = activeRoutine,
                    aiAutopilot = aiAutopilot,
                    isRecording = isRecording,
                    recentTricks = recentTricks,
                    onSelectRoutine = onSelectRoutine,
                    onToggleAutopilot = onToggleAutopilot,
                    onToggleRecording = onToggleRecording,
                    onOpenAiDirector = onOpenAiDirector,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 600.dp)
                        .align(Alignment.CenterHorizontally)
                )
            }
        }
    }
}

@Composable
private fun ArenaViewportBox(
    frame: ArenaFrame,
    aiAutopilot: Boolean,
    isRecording: Boolean,
    recordingDurationSec: Float,
    onResetArena: () -> Unit,
    onJoystickChange: (Boolean, Float, Float) -> Unit,
    onBoostChange: (Boolean) -> Unit,
    onJumpPress: () -> Unit,
    onStallPress: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .border(1.5.dp, ArenaCardBorder, RoundedCornerShape(20.dp))
            .background(ArenaMidnight)
    ) {
        ArenaCanvas(frame = frame)

        // Top HUD bar (Score, Reset Chain, REC badge, Reset Ball button)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = ArenaMidnight.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(10.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "STYLE",
                            fontFamily = OrbitronFontFamily,
                            fontSize = 10.sp,
                            color = NeonCyan
                        )
                        Text(
                            text = frame.styleScore.toString(),
                            fontFamily = OrbitronFontFamily,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                    }
                }

                if (frame.resetChainCount > 0) {
                    Surface(
                        color = HyperMagenta.copy(alpha = 0.25f),
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, HyperMagenta)
                    ) {
                        Text(
                            text = "RESET x${frame.resetChainCount}",
                            fontFamily = OrbitronFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isRecording) {
                    Surface(
                        color = ErrorCoral.copy(alpha = 0.88f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                            Text(
                                text = String.format("%.1fs", recordingDurationSec),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                } else {
                    Surface(
                        color = ArenaMidnight.copy(alpha = 0.72f),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (aiAutopilot) "AI 60 FPS" else "MANUAL",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = if (aiAutopilot) ResetEmerald else GoldAmber,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                }

                IconButton(
                    onClick = onResetArena,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("reset_arena_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.reset_arena),
                        tint = TextPrimary
                    )
                }
            }
        }

        // Center Trick Callout Banner
        AnimatedVisibility(
            visible = frame.bannerTimer > 0f && frame.activeBannerAr.isNotBlank(),
            enter = fadeIn() + scaleIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 52.dp)
        ) {
            Surface(
                color = ArenaMidnight.copy(alpha = 0.85f),
                shape = RoundedCornerShape(14.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.5.dp,
                    Brush.horizontalGradient(listOf(NeonCyan, HyperMagenta))
                )
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = frame.activeBannerAr,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    if (frame.activeBannerEn.isNotBlank()) {
                        Text(
                            text = frame.activeBannerEn,
                            fontFamily = OrbitronFontFamily,
                            fontSize = 10.sp,
                            color = NeonCyan
                        )
                    }
                }
            }
        }

        // Virtual Joystick + Boost/Jump/Stall HUD
        VirtualControlsHud(
            frame = frame,
            onJoystickChange = onJoystickChange,
            onBoostChange = onBoostChange,
            onJumpPress = onJumpPress,
            onStallPress = onStallPress
        )
    }
}

@Composable
private fun ArenaControlPanel(
    frame: ArenaFrame,
    activeRoutine: TrickRoutine,
    aiAutopilot: Boolean,
    isRecording: Boolean,
    recentTricks: List<TrickEvent>,
    onSelectRoutine: (TrickRoutine) -> Unit,
    onToggleAutopilot: (Boolean) -> Unit,
    onToggleRecording: () -> Unit,
    onOpenAiDirector: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // AI Autopilot + Record Card
        Surface(
            color = ArenaSurface,
            shape = RoundedCornerShape(18.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ArenaCardBorder)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (aiAutopilot) NeonCyan.copy(alpha = 0.16f)
                                    else GoldAmber.copy(alpha = 0.16f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (aiAutopilot) Icons.Rounded.SmartToy else Icons.Rounded.SportsEsports,
                                contentDescription = null,
                                tint = if (aiAutopilot) NeonCyan else GoldAmber
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(
                                    if (aiAutopilot) R.string.ai_autopilot_on else R.string.ai_autopilot_off
                                ),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = if (aiAutopilot) frame.aiPhaseLabelAr else "استخدم عصا التحكم والأزرار",
                                style = MaterialTheme.typography.bodyMedium,
                                color = NeonCyan
                            )
                        }
                    }

                    Switch(
                        checked = aiAutopilot,
                        onCheckedChange = onToggleAutopilot,
                        modifier = Modifier.testTag("ai_autopilot_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = ArenaMidnight,
                            checkedTrackColor = NeonCyan
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onToggleRecording,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("record_clip_button"),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isRecording) ErrorCoral else HyperMagenta,
                            contentColor = Color.White
                        )
                    ) {
                        Icon(
                            imageVector = if (isRecording) Icons.Rounded.Stop else Icons.Rounded.FiberManualRecord,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(
                                if (isRecording) R.string.record_stop else R.string.record_start
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenAiDirector,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("open_ai_director_button"),
                        shape = RoundedCornerShape(14.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, NeonCyan.copy(alpha = 0.6f)),
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = NeonCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "توجيه AI",
                            color = NeonCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Freestyle Style Preset Selector
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "أسلوب الاستعراض الحالي",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val routines = (listOf(activeRoutine) + PresetRoutines.allPresets).distinctBy { it.id }
                routines.forEach { routine ->
                    val selected = routine.id == activeRoutine.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectRoutine(routine) },
                        modifier = Modifier.testTag("routine_chip_${routine.id}"),
                        label = {
                            Text(
                                text = routine.titleAr,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = NeonCyan.copy(alpha = 0.2f),
                            selectedLabelColor = NeonCyan,
                            containerColor = ArenaSurfaceVariant,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            selectedBorderColor = NeonCyan,
                            borderColor = ArenaCardBorder
                        )
                    )
                }
            }
            Text(
                text = activeRoutine.aiCommentAr.ifBlank { activeRoutine.styleDescriptionAr },
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // Live Trick Feed
        Surface(
            color = ArenaSurface,
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, ArenaCardBorder)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "سجل الحركات المباشر",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                if (recentTricks.isEmpty()) {
                    Text(
                        text = "سيقوم البوت الآن برفع الكرة وتنفيذ أول جمب ريست...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                } else {
                    recentTricks.forEach { trick ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ArenaSurfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = trick.type.labelAr,
                                style = MaterialTheme.typography.labelLarge,
                                color = ResetEmerald
                            )
                            Text(
                                text = "+${trick.points}",
                                fontFamily = OrbitronFontFamily,
                                fontSize = 12.sp,
                                color = GoldAmber
                            )
                        }
                    }
                }
            }
        }
    }
}

package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.StopCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.overlay.FreestyleAccessibilityService
import com.example.overlay.OverlayPrefs
import com.example.overlay.OverlayProjectionService
import com.example.overlay.OverlayStateBus
import com.example.ui.theme.ArenaCardBorder
import com.example.ui.theme.ArenaMidnight
import com.example.ui.theme.ArenaSurface
import com.example.ui.theme.ArenaSurfaceVariant
import com.example.ui.theme.ErrorCoral
import com.example.ui.theme.GoldAmber
import com.example.ui.theme.HyperMagenta
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.ResetEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun OverlaySetupScreen(
    onOpenSimulator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val runtimeStatus by OverlayStateBus.status.collectAsStateWithLifecycle()
    val accConnected by FreestyleAccessibilityService.isConnected.collectAsStateWithLifecycle()

    var hasOverlayPerm by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccPerm by remember { mutableStateOf(OverlayPrefs.isAccessibilityEnabled(context) || accConnected) }
    var hasNotifPerm by remember { mutableStateOf(checkNotificationPerm(context)) }

    DisposableEffect(lifecycleOwner, accConnected) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPerm = Settings.canDrawOverlays(context)
                hasAccPerm = OverlayPrefs.isAccessibilityEnabled(context) || accConnected
                hasNotifPerm = checkNotificationPerm(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val startIntent = OverlayProjectionService.createStartIntent(
                context = context,
                resultCode = result.resultCode,
                data = result.data!!
            )
            ContextCompat.startForegroundService(context, startIntent)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ArenaMidnight)
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 620.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(155.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .border(1.dp, NeonCyan.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_arena_banner_1796564574506),
                    contentDescription = "تراكب الذكاء الاصطناعي فوق اللعبة",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, ArenaMidnight.copy(alpha = 0.92f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "AI فوق لعبة Rocket League Sideswipe",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary
                    )
                    Text(
                        text = "نافذة عائمة فوق التطبيقات تنفذ الجمب ريست والستال وتسجل الشاشة MP4",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonCyan
                    )
                }
            }

            // Live Overlay Status
            Surface(
                color = ArenaSurface,
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (runtimeStatus.overlayRunning) ResetEmerald else ArenaCardBorder
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(
                                    if (runtimeStatus.overlayRunning) ResetEmerald else GoldAmber
                                )
                        )
                        Column {
                            Text(
                                text = if (runtimeStatus.overlayRunning) "التراكب يعمل الآن فوق التطبيقات" else "التراكب غير نشط",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = runtimeStatus.statusLabelAr,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }

                    if (runtimeStatus.overlayRunning) {
                        OutlinedButton(
                            onClick = {
                                val stopIntent = Intent(context, OverlayProjectionService::class.java).apply {
                                    action = OverlayProjectionService.ACTION_STOP
                                }
                                context.startService(stopIntent)
                            },
                            modifier = Modifier.testTag("stop_overlay_button"),
                            border = androidx.compose.foundation.BorderStroke(1.dp, ErrorCoral)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.StopCircle,
                                contentDescription = null,
                                tint = ErrorCoral,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("إيقاف", color = ErrorCoral)
                        }
                    }
                }
            }

            // 3 Required Android Permissions Checklist
            Text(
                text = "خطوات التشغيل على جوالك",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary
            )

            PermissionStepCard(
                title = "1. إذن الظهور فوق التطبيقات",
                subtitle = "لعرض زر التحكم العائم فوق لعبة Rocket League Sideswipe",
                icon = Icons.Rounded.Layers,
                granted = hasOverlayPerm,
                actionLabel = if (hasOverlayPerm) "مفعّل" else "تفعيل الآن",
                testTag = "perm_overlay_button",
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            )

            PermissionStepCard(
                title = "2. إذن اللمس التلقائي (Accessibility)",
                subtitle = "اختر SideStyle AI Freestyle Touch لتمكين تحريك العصا والقفز والستال",
                icon = Icons.Rounded.AccessibilityNew,
                granted = hasAccPerm,
                actionLabel = if (hasAccPerm) "مفعّل" else "فتح الإعدادات",
                testTag = "perm_accessibility_button",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionStepCard(
                    title = "3. إذن الإشعارات للتشغيل في الخلفية",
                    subtitle = "مطلوب لتشغيل خدمة تسجيل الشاشة والتراكب بأمان في أندرويد",
                    icon = Icons.Rounded.NotificationsActive,
                    granted = hasNotifPerm,
                    actionLabel = if (hasNotifPerm) "مفعّل" else "السماح",
                    testTag = "perm_notifications_button",
                    onClick = {
                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                )
            }

            // Primary Launch Overlay Button
            Button(
                onClick = {
                    if (!hasOverlayPerm) {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                        )
                    } else {
                        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                        projectionLauncher.launch(mpm.createScreenCaptureIntent())
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("launch_overlay_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NeonCyan,
                    contentColor = ArenaMidnight
                )
            ) {
                Icon(imageVector = Icons.Rounded.Videocam, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (runtimeStatus.overlayRunning) {
                        "إعادة تشغيل التراكب فوق اللعبة"
                    } else {
                        "تشغيل AI فوق التطبيقات الآن"
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            // Helpful Guide + Fair Play Notice
            Surface(
                color = ArenaSurfaceVariant,
                shape = RoundedCornerShape(16.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, ArenaCardBorder)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "طريقة الاستخدام داخل اللعبة:",
                        style = MaterialTheme.typography.titleMedium,
                        color = GoldAmber
                    )
                    Text(
                        text = "• شغّل التراكب ثم افتح لعبة Rocket League Sideswipe على وضع التدريب (Free Play / Training).\n" +
                            "• اضغط «معايرة» أو «ذكاء AI» على الشريط العائم لتحديد مواقع العصا وزر الدفع والقفز والستال.\n" +
                            "• اضغط «تشغيل AI» ليبدأ البوت بالاستعراض والجمب ريست، واضغط «تسجيل» لحفظ اللقطة كفيديو MP4 في المعرض.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = onOpenSimulator,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("switch_to_simulator_button"),
                        border = androidx.compose.foundation.BorderStroke(1.dp, HyperMagenta)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = HyperMagenta
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("أو جرّب المحاكاة الفورية داخل التطبيق", color = HyperMagenta)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStepCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    granted: Boolean,
    actionLabel: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        color = ArenaSurface,
        shape = RoundedCornerShape(16.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (granted) ResetEmerald.copy(alpha = 0.65f) else ArenaCardBorder
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = if (granted) Icons.Rounded.CheckCircle else icon,
                    contentDescription = null,
                    tint = if (granted) ResetEmerald else NeonCyan,
                    modifier = Modifier.size(26.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = onClick,
                modifier = Modifier.testTag(testTag),
                border = androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (granted) ResetEmerald else NeonCyan
                )
            ) {
                Text(
                    text = actionLabel,
                    color = if (granted) ResetEmerald else NeonCyan
                )
            }
        }
    }
}

private fun checkNotificationPerm(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}

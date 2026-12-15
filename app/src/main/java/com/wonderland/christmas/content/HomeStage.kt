package com.wonderland.christmas.content

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.pico.spatial.core.ecs.AttachmentPanelComponent
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.foundation.content.SpatialView
import com.pico.spatial.ui.foundation.content.panelSize
import com.pico.spatial.ui.foundation.gesture.TargetEntity
import com.pico.spatial.ui.foundation.gesture.detectSpatialTapGesture
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material

@Composable
fun HomeStage() {
    val context = LocalContext.current
    val controller = remember { ChristmasController(context) }

    // panelSize 是 @Composable，需要在组合作用域内先算好
    val titlePanelSize = panelSize(700.dp, 240.dp)
    val finalePanelSize = panelSize(760.dp, 380.dp)

    DisposableEffect(Unit) {
        // 调试广播：adb shell am broadcast -a com.wonderland.christmas.DEBUG --es step orb
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                intent?.getStringExtra("step")?.let { controller.debugTrigger(it) }
            }
        }
        context.registerReceiver(receiver, IntentFilter("com.wonderland.christmas.DEBUG"), Context.RECEIVER_EXPORTED)
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
            controller.release()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(context) {
                detectSpatialTapGesture(context, targetedToEntity = TargetEntity.any()) { value ->
                    controller.onTap(value.targetEntity)
                }
            }
    ) {
        SpatialView(
            modifier = Modifier.fillMaxSize(),
            initial = { content, attachments ->
                controller.build(content, attachments)
            },
            attachments = {
            AttachmentPanel(
                id = "hud_title",
                size = titlePanelSize,
                alignment = AttachmentPanelComponent.Alignment.CENTER,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(30.dp))
                        .backgroundMaterial(enable = true, style = Material.Regular)
                        .padding(horizontal = 40.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = controller.phaseTitle,
                        color = PicoTheme.colorScheme.labelPrimary,
                        style = PicoTheme.typography.titleLarge.copy(fontSize = 54.sp),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = controller.hint,
                        color = PicoTheme.colorScheme.labelSecondary,
                        style = PicoTheme.typography.bodyLarge.copy(fontSize = 34.sp, lineHeight = 44.sp),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            AttachmentPanel(
                id = "hud_finale",
                size = finalePanelSize,
                alignment = AttachmentPanelComponent.Alignment.CENTER,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(34.dp))
                        .backgroundMaterial(enable = true, style = Material.Regular)
                        .padding(horizontal = 40.dp, vertical = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = "Merry Christmas",
                        color = PicoTheme.colorScheme.labelPrimary,
                        style = PicoTheme.typography.displaySmall.copy(fontSize = 64.sp),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = "灯亮了，雪落了，礼物也拆开了\n愿你的每个愿望都被点亮",
                        color = PicoTheme.colorScheme.labelSecondary,
                        style = PicoTheme.typography.bodyLarge.copy(fontSize = 32.sp, lineHeight = 44.sp),
                        textAlign = TextAlign.Center,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = { controller.cycleShape() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "换形态 · ${controller.nextShapeLabel}",
                                color = PicoTheme.colorScheme.labelPrimary,
                                style = PicoTheme.typography.titleMedium.copy(fontSize = 28.sp),
                            )
                        }
                        Button(
                            onClick = { controller.cycleTheme() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "换主题 · ${controller.themeId.next().label}",
                                color = PicoTheme.colorScheme.labelPrimary,
                                style = PicoTheme.typography.titleMedium.copy(fontSize = 28.sp),
                            )
                        }
                        Button(
                            onClick = { controller.reset() },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = "再玩一次",
                                color = PicoTheme.colorScheme.labelPrimary,
                                style = PicoTheme.typography.titleMedium.copy(fontSize = 28.sp),
                            )
                        }
                    }
                }
            }
            }
        )
    }
}

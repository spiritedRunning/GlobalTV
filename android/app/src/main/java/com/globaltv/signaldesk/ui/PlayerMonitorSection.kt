package com.globaltv.signaldesk.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SignalWifiOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.globaltv.signaldesk.model.CategoryLabels
import com.globaltv.signaldesk.model.PlayerState
import com.globaltv.signaldesk.player.LivePlayerController
import com.globaltv.signaldesk.theme.SignalDeskColors

@Composable
fun PlayerMonitorSection(controller: LivePlayerController) {
    val playerState by controller.playerState.collectAsState()
    val currentChannel by controller.currentChannel.collectAsState()
    val sourceIndex by controller.currentSourceIndex.collectAsState()
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f),
            shape = RoundedCornerShape(16.dp),
            color = SignalDeskColors.BgDeep,
            border = BorderStroke(1.dp, SignalDeskColors.LineStrong)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (currentChannel != null) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                player = controller.exoPlayer
                                useController = true
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                        }
                    )
                }

                when (val s = playerState) {
                    is PlayerState.Idle -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(SignalDeskColors.BgDeep.copy(alpha = 0.92f))
                                .padding(18.dp),
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "STANDBY · 待选",
                                    color = SignalDeskColors.Muted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "CH —",
                                    color = SignalDeskColors.Muted2,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    "选一路信号，开始收看。",
                                    color = SignalDeskColors.Ink,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "从精选清单或频道目录挑一个频道。连接成功之前，这块屏幕会保持占位。",
                                    color = SignalDeskColors.Muted,
                                    fontSize = 12.sp
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Text(
                                    "|||||",
                                    color = SignalDeskColors.Surface3,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                                Text(
                                    "MONITOR A · NO FEED",
                                    color = SignalDeskColors.Muted2,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    is PlayerState.Connecting -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SignalDeskColors.BgDeep.copy(alpha = 0.8f))
                                .padding(16.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(
                                    color = SignalDeskColors.OnAir,
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp
                                )
                                Text(
                                    "正在连接信号源 ${s.sourceIndex + 1}/${s.totalSources}…",
                                    color = SignalDeskColors.Ink,
                                    fontSize = 12.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }
                        }
                    }

                    is PlayerState.Buffering -> {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(12.dp)
                                .clip(RoundedCornerShape(50))
                                .background(SignalDeskColors.Surface2.copy(alpha = 0.9f))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "缓冲中 ${s.sourceIndex + 1}/${s.totalSources}",
                                color = SignalDeskColors.Warn,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }

                    is PlayerState.Error -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(SignalDeskColors.BgDeep.copy(alpha = 0.92f))
                                .padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Default.SignalWifiOff,
                                contentDescription = null,
                                tint = SignalDeskColors.OnAir,
                                modifier = Modifier.size(28.dp)
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "信号无法连接",
                                color = SignalDeskColors.Ink,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                s.message,
                                color = SignalDeskColors.Muted,
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { controller.retry() },
                                    colors = ButtonDefaults.buttonColors(containerColor = SignalDeskColors.OnAir)
                                ) {
                                    Text("重试", fontSize = 12.sp)
                                }
                                if ((currentChannel?.sources?.size ?: 0) > 1) {
                                    OutlinedButton(onClick = { controller.nextSource() }) {
                                        Text("切换备用源", color = SignalDeskColors.Ink, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    is PlayerState.Playing -> Unit
                }
            }
        }

        // Readout Bar
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = SignalDeskColors.Surface,
            border = BorderStroke(1.dp, SignalDeskColors.Line)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val dotColor = when (playerState) {
                        is PlayerState.Idle -> SignalDeskColors.Muted2
                        is PlayerState.Connecting, is PlayerState.Buffering -> SignalDeskColors.Warn
                        is PlayerState.Playing -> SignalDeskColors.Ok
                        is PlayerState.Error -> SignalDeskColors.OnAir
                    }
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        playerState.badgeText,
                        color = SignalDeskColors.Muted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.weight(1f))
                    val ch = currentChannel
                    if (ch != null && ch.sources.size > 1) {
                        Text(
                            "源 ${sourceIndex + 1}/${ch.sources.size}",
                            color = SignalDeskColors.Ok,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }

                val ch = currentChannel
                Text(
                    text = ch?.name ?: "尚未选台",
                    color = SignalDeskColors.Ink,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (ch != null) {
                    val metaParts = buildList {
                        add(ch.regionLabel)
                        add(CategoryLabels.label(ch.primaryGroup))
                        if (ch.quality.isNotEmpty()) add(ch.quality)
                        add(ch.displayProtocol)
                    }.joinToString(" · ")
                    Text(metaParts, color = SignalDeskColors.Muted, fontSize = 12.sp)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(onClick = { controller.retry() }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("重连", fontSize = 12.sp)
                        }
                        if (ch.sources.size > 1) {
                            OutlinedButton(onClick = { controller.nextSource() }) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("切源", fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(onClick = {
                            val url = ch.sources[sourceIndex].url
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Stream URL", url))
                            copied = true
                        }) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(if (copied) "已复制" else "复制", fontSize = 12.sp)
                        }
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(
                            onClick = { controller.stop() },
                            border = BorderStroke(1.dp, SignalDeskColors.OnAir.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                Icons.Default.Stop,
                                contentDescription = "停止",
                                tint = SignalDeskColors.OnAir,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                } else {
                    Text("从精选清单或频道目录挑一个频道。", color = SignalDeskColors.Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

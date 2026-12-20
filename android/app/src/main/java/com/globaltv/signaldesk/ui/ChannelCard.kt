package com.globaltv.signaldesk.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.globaltv.signaldesk.model.AvailabilityStatus
import com.globaltv.signaldesk.model.CategoryLabels
import com.globaltv.signaldesk.model.ChannelItem
import com.globaltv.signaldesk.theme.SignalDeskColors

@Composable
fun ChannelCard(
    channel: ChannelItem,
    isSelected: Boolean,
    availability: AvailabilityStatus?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) SignalDeskColors.Surface2 else SignalDeskColors.Surface,
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) SignalDeskColors.OnAir else SignalDeskColors.Line
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 32.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(SignalDeskColors.Plate),
                    contentAlignment = Alignment.Center
                ) {
                    if (!channel.logoUrl.isNullOrBlank()) {
                        SubcomposeAsyncImage(
                            model = channel.logoUrl,
                            contentDescription = channel.name,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.padding(4.dp),
                            error = { MonogramText(channel.name) },
                            loading = { MonogramText(channel.name) }
                        )
                    } else {
                        MonogramText(channel.name)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = channel.name,
                        color = SignalDeskColors.Ink,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${channel.regionLabel} · ${CategoryLabels.label(channel.primaryGroup)}",
                        color = SignalDeskColors.Muted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (channel.quality.isNotEmpty()) {
                    ChannelBadge(channel.quality, SignalDeskColors.Surface3, SignalDeskColors.Ink)
                }
                if (channel.hasNonDefaultProtocol) {
                    ChannelBadge(channel.displayProtocol, SignalDeskColors.Surface3, SignalDeskColors.Warn)
                }
                if (channel.sources.size > 1) {
                    ChannelBadge("${channel.sources.size} 路", SignalDeskColors.Surface3, SignalDeskColors.Muted)
                }
                if (availability != null && availability != AvailabilityStatus.UNKNOWN) {
                    val color = when (availability) {
                        AvailabilityStatus.OK -> SignalDeskColors.Ok
                        AvailabilityStatus.BROKEN, AvailabilityStatus.INVALID, AvailabilityStatus.ERROR -> SignalDeskColors.OnAir
                        else -> SignalDeskColors.Warn
                    }
                    ChannelBadge(availability.shortLabel, color.copy(alpha = 0.18f), color)
                }
                Spacer(Modifier.weight(1f))
                if (isSelected) {
                    Text(
                        text = "ON AIR",
                        color = SignalDeskColors.OnAir,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }
    }
}

@Composable
private fun MonogramText(name: String) {
    Text(
        text = name.take(2).uppercase(),
        color = SignalDeskColors.PlateInk,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace
    )
}

@Composable
private fun ChannelBadge(text: String, bg: Color, fg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(5.dp))
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 3.dp)
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace
        )
    }
}

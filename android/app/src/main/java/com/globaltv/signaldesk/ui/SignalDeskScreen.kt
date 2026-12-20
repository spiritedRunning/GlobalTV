package com.globaltv.signaldesk.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.globaltv.signaldesk.R
import com.globaltv.signaldesk.model.CategoryLabels
import com.globaltv.signaldesk.theme.SignalDeskColors

@Composable
fun SignalDeskScreen(viewModel: SignalDeskViewModel) {
    val isLoading by viewModel.isLoading.collectAsState()
    val loadError by viewModel.loadError.collectAsState()
    val brand by viewModel.brand.collectAsState()
    val regions by viewModel.regions.collectAsState()
    val groups by viewModel.groups.collectAsState()
    val allChannels by viewModel.allChannels.collectAsState()
    val featured by viewModel.featuredChannels.collectAsState()
    val filtered by viewModel.filteredChannels.collectAsState()
    val visibleLimit by viewModel.visibleLimit.collectAsState()
    val selectedRegion by viewModel.selectedRegion.collectAsState()
    val selectedGroup by viewModel.selectedGroup.collectAsState()
    val searchText by viewModel.searchText.collectAsState()
    val availability by viewModel.availability.collectAsState()
    val isChecking by viewModel.isChecking.collectAsState()
    val checkProgress by viewModel.checkProgress.collectAsState()
    val clock by viewModel.clock.collectAsState()
    val currentChannel by viewModel.playerController.currentChannel.collectAsState()

    val visibleChannels = remember(filtered, visibleLimit) { filtered.take(visibleLimit) }
    var groupMenuExpanded by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = SignalDeskColors.Bg
    ) { innerPadding ->
        when {
            isLoading -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = SignalDeskColors.OnAir)
                        Text("正在载入世界信号台频道目录…", color = SignalDeskColors.Muted, fontSize = 14.sp)
                    }
                }
            }

            loadError != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("无法载入频道数据", color = SignalDeskColors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(loadError.orEmpty(), color = SignalDeskColors.Muted, fontSize = 13.sp)
                        Button(
                            onClick = { viewModel.loadCatalog() },
                            colors = ButtonDefaults.buttonColors(containerColor = SignalDeskColors.OnAir)
                        ) {
                            Text("重新加载")
                        }
                    }
                }
            }

            else -> {
                val listState = rememberLazyListState()
                val currentChannelId = currentChannel?.id

                LaunchedEffect(currentChannelId) {
                    if (currentChannelId != null) {
                        val viewportHeight = listState.layoutInfo.viewportSize.height
                        val offset = if (viewportHeight > 0) -(viewportHeight / 5) else 0
                        listState.animateScrollToItem(index = 1, scrollOffset = offset)
                    }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Masthead
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Image(
                                        painter = painterResource(id = R.drawable.brand_logo),
                                        contentDescription = "GlobalTV",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, SignalDeskColors.LineStrong, RoundedCornerShape(8.dp))
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Text(
                                        "GlobalTV",
                                        color = SignalDeskColors.Ink,
                                        fontSize = 19.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = SignalDeskColors.Surface2,
                                        border = BorderStroke(1.dp, SignalDeskColors.LineStrong)
                                    ) {
                                        Text(
                                            "开眼看世界",
                                            color = SignalDeskColors.Plate,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                                ClockBadge(clock.label, clock.time)
                            }
                            Text(
                                "来自 ${regions.size} 个地区的 ${allChannels.size} 个频道，原生直连播放。",
                                color = SignalDeskColors.Muted,
                                fontSize = 12.sp
                            )
                        }
                    }

                    // Player Monitor
                    item {
                        PlayerMonitorSection(controller = viewModel.playerController)
                    }

                    // Featured Feeds
                    if (featured.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    Column {
                                        Text(
                                            "FEATURED FEEDS",
                                            color = SignalDeskColors.OnAir,
                                            fontSize = 10.sp,
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text("精选频道", color = SignalDeskColors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                    }
                                    Text(
                                        "${featured.size} FEEDS",
                                        color = SignalDeskColors.Muted,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }

                                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    items(featured, key = { it.id }) { ch ->
                                        ChannelCard(
                                            channel = ch,
                                            isSelected = currentChannel?.id == ch.id,
                                            availability = availability[ch.id],
                                            onClick = { viewModel.selectChannel(ch) },
                                            modifier = Modifier.width(220.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Channel Guide Header + Filters
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                Column {
                                    Text(
                                        "CHANNEL GUIDE",
                                        color = SignalDeskColors.OnAir,
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text("频道目录", color = SignalDeskColors.Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    "${filtered.size} / ${allChannels.size}",
                                    color = SignalDeskColors.Muted,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = searchText,
                                    onValueChange = { viewModel.setSearch(it) },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true,
                                    placeholder = { Text("搜索频道、地区或类型…", fontSize = 13.sp) },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    trailingIcon = {
                                        if (searchText.isNotEmpty()) {
                                            IconButton(onClick = { viewModel.setSearch("") }) {
                                                Icon(Icons.Default.Clear, contentDescription = "清空")
                                            }
                                        }
                                    },
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = SignalDeskColors.LineStrong,
                                        unfocusedBorderColor = SignalDeskColors.Line,
                                        focusedContainerColor = SignalDeskColors.Surface,
                                        unfocusedContainerColor = SignalDeskColors.Surface,
                                        focusedTextColor = SignalDeskColors.Ink,
                                        unfocusedTextColor = SignalDeskColors.Ink
                                    ),
                                    shape = RoundedCornerShape(10.dp)
                                )

                                Box {
                                    Surface(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { groupMenuExpanded = true },
                                        shape = RoundedCornerShape(10.dp),
                                        color = SignalDeskColors.Surface,
                                        border = BorderStroke(1.dp, SignalDeskColors.Line)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                if (selectedGroup.isEmpty()) "类型" else CategoryLabels.label(selectedGroup),
                                                color = SignalDeskColors.Ink,
                                                fontSize = 13.sp
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = null, tint = SignalDeskColors.Muted, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                    DropdownMenu(
                                        expanded = groupMenuExpanded,
                                        onDismissRequest = { groupMenuExpanded = false }
                                    ) {
                                        DropdownMenuItem(
                                            text = { Text("全部类型") },
                                            onClick = {
                                                viewModel.setGroup("")
                                                groupMenuExpanded = false
                                            }
                                        )
                                        groups.forEach { g ->
                                            DropdownMenuItem(
                                                text = { Text(CategoryLabels.choiceLabel(g)) },
                                                onClick = {
                                                    viewModel.setGroup(g)
                                                    groupMenuExpanded = false
                                                }
                                            )
                                        }
                                    }
                                }
                            }

                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                item {
                                    RegionChip("全部地区", selectedRegion.isEmpty()) {
                                        viewModel.setRegion("")
                                    }
                                }
                                items(regions, key = { it.code }) { region ->
                                    RegionChip(region.label, selectedRegion == region.code) {
                                        viewModel.setRegion(region.code)
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = checkProgress.ifEmpty { "显示 ${visibleChannels.size} / ${filtered.size} 个频道" },
                                    color = SignalDeskColors.Muted,
                                    fontSize = 12.sp,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isChecking) {
                                    TextButton(onClick = { viewModel.cancelCheck() }) {
                                        Text("停止检测", color = SignalDeskColors.OnAir, fontSize = 12.sp)
                                    }
                                } else {
                                    TextButton(onClick = { viewModel.checkVisibleChannels() }) {
                                        Text("检测可见频道", color = SignalDeskColors.Ok, fontSize = 12.sp)
                                    }
                                }
                                if (selectedRegion.isNotEmpty() || selectedGroup.isNotEmpty() || searchText.isNotEmpty()) {
                                    TextButton(onClick = { viewModel.resetFilters() }) {
                                        Text("清除筛选", color = SignalDeskColors.Muted, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    // Channel list
                    items(visibleChannels, key = { it.id }) { ch ->
                        ChannelCard(
                            channel = ch,
                            isSelected = currentChannel?.id == ch.id,
                            availability = availability[ch.id],
                            onClick = { viewModel.selectChannel(ch) }
                        )
                    }

                    if (filtered.size > visibleChannels.size) {
                        item {
                            OutlinedButton(
                                onClick = { viewModel.loadMore() },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, SignalDeskColors.LineStrong)
                            ) {
                                Text(
                                    "加载更多（还有 ${filtered.size - visibleChannels.size} 个）",
                                    color = SignalDeskColors.Ink
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ClockBadge(label: String, value: String) {
    Column(horizontalAlignment = Alignment.End) {
        Text(label, color = SignalDeskColors.Muted2, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
        Text(value, color = SignalDeskColors.Ink, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun RegionChip(title: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(50),
        color = if (active) SignalDeskColors.Plate else SignalDeskColors.Surface,
        border = if (active) null else BorderStroke(1.dp, SignalDeskColors.Line)
    ) {
        Text(
            text = title,
            color = if (active) SignalDeskColors.PlateInk else SignalDeskColors.Ink,
            fontSize = 12.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

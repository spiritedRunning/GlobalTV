package com.globaltv.signaldesk.player

import android.content.Context
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.globaltv.signaldesk.model.ChannelItem
import com.globaltv.signaldesk.model.PlayerState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class LivePlayerController(context: Context) {
    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()

    private val _playerState = MutableStateFlow<PlayerState>(PlayerState.Idle)
    val playerState: StateFlow<PlayerState> = _playerState.asStateFlow()

    private val _currentChannel = MutableStateFlow<ChannelItem?>(null)
    val currentChannel: StateFlow<ChannelItem?> = _currentChannel.asStateFlow()

    private val _currentSourceIndex = MutableStateFlow(0)
    val currentSourceIndex: StateFlow<Int> = _currentSourceIndex.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
            val ch = _currentChannel.value ?: return
            val idx = _currentSourceIndex.value
            val total = ch.sources.size
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (_playerState.value !is PlayerState.Connecting) {
                        _playerState.value = PlayerState.Buffering(idx, total)
                    }
                }
                Player.STATE_READY -> {
                    if (exoPlayer.playWhenReady) {
                        _playerState.value = PlayerState.Playing(idx, total)
                    }
                }
                Player.STATE_ENDED -> {
                    attemptFailoverOrError("直播流已结束")
                }
                Player.STATE_IDLE -> Unit
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val ch = _currentChannel.value ?: return
            if (isPlaying) {
                _playerState.value = PlayerState.Playing(_currentSourceIndex.value, ch.sources.size)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            attemptFailoverOrError(error.localizedMessage ?: "无法连接到直播流")
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    fun play(channel: ChannelItem, sourceIndex: Int = 0) {
        _currentChannel.value = channel
        if (channel.sources.isEmpty()) {
            _playerState.value = PlayerState.Error("该频道没有可用播放源")
            return
        }

        val safeIndex = sourceIndex.coerceIn(0, channel.sources.lastIndex)
        _currentSourceIndex.value = safeIndex
        val source = channel.sources[safeIndex]

        if (!source.isPlayableOnAndroid) {
            attemptFailoverOrError("Android 播放器不支持 ${source.protocolLabel} 协议")
            return
        }

        _playerState.value = PlayerState.Connecting(safeIndex, channel.sources.size)
        exoPlayer.setMediaItem(MediaItem.fromUri(source.url))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
    }

    fun retry() {
        val ch = _currentChannel.value ?: return
        play(ch, _currentSourceIndex.value)
    }

    fun nextSource() {
        val ch = _currentChannel.value ?: return
        if (ch.sources.size <= 1) return
        val next = (_currentSourceIndex.value + 1) % ch.sources.size
        play(ch, next)
    }

    fun stop() {
        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        _currentChannel.value = null
        _currentSourceIndex.value = 0
        _playerState.value = PlayerState.Idle
    }

    fun release() {
        exoPlayer.removeListener(listener)
        exoPlayer.release()
    }

    private fun attemptFailoverOrError(reason: String) {
        val ch = _currentChannel.value ?: run {
            _playerState.value = PlayerState.Error(reason)
            return
        }
        val nextIndex = _currentSourceIndex.value + 1
        if (nextIndex < ch.sources.size) {
            play(ch, nextIndex)
        } else {
            _playerState.value = PlayerState.Error("所有信号源均无法连接（$reason）")
        }
    }
}

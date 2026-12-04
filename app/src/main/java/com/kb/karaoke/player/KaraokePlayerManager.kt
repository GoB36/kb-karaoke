package com.kb.karaoke.player

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.kb.karaoke.model.NasConfig
import com.kb.karaoke.model.SongItem
import com.kb.karaoke.network.LocalAuthProxy
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout

/**
 * Manages LibVLC playback, karaoke vocal channel switching (Stereo / Left / Right),
 * audio track selection, and video aspect scaling.
 */
class KaraokePlayerManager(
    private val context: Context,
    private val videoLayout: VLCVideoLayout,
    private val listener: Listener
) {

    interface Listener {
        fun onPlaybackStateChanged(isPlaying: Boolean)
        fun onMediaEnded()
        fun onPlayerError(message: String)
        fun onAudioTracksReady()
    }

    enum class VocalMode(val stereoModeArg: Int, val label: String) {
        STEREO(1, "Stereo"),
        LEFT(3, "ซ้าย (Left)"),
        RIGHT(4, "ขวา (Right)")
    }

    enum class ScaleMode(val scaleType: MediaPlayer.ScaleType, val label: String) {
        FIT(MediaPlayer.ScaleType.SURFACE_BEST_FIT, "พอดีจอ"),
        FILL(MediaPlayer.ScaleType.SURFACE_FILL, "เต็มพื้นที่"),
        STRETCH(MediaPlayer.ScaleType.SURFACE_FIT_SCREEN, "ยืดเต็มจอ")
    }

    private val authProxy = LocalAuthProxy()
    private var libVLC: LibVLC? = null
    private var mediaPlayer: MediaPlayer? = null
    private var currentPfd: ParcelFileDescriptor? = null

    var currentSong: SongItem? = null
        private set
    var vocalMode: VocalMode = VocalMode.STEREO
        private set
    var scaleMode: ScaleMode = ScaleMode.FIT
        private set
    private var pendingSeekMs: Long = 0L
    private var viewsAttached: Boolean = false

    init {
        initPlayer()
    }

    fun updateNasConfig(config: NasConfig) {
        authProxy.updateConfig(config)
    }

    private fun initPlayer() {
        try {
            val options = ArrayList<String>().apply {
                add("--no-drop-late-frames")
                add("--no-skip-frames")
                add("--network-caching=1500")
            }
            val vlc = LibVLC(context, options)
            val mp = MediaPlayer(vlc).apply {
                videoScale = scaleMode.scaleType
                setEventListener { event ->
                    when (event.type) {
                        MediaPlayer.Event.Playing -> {
                            if (pendingSeekMs > 0L) {
                                val target = pendingSeekMs
                                pendingSeekMs = 0L
                                time = target
                            }
                            listener.onPlaybackStateChanged(true)
                            listener.onAudioTracksReady()
                        }
                        MediaPlayer.Event.Paused,
                        MediaPlayer.Event.Stopped -> listener.onPlaybackStateChanged(false)
                        MediaPlayer.Event.EndReached -> {
                            listener.onPlaybackStateChanged(false)
                            listener.onMediaEnded()
                        }
                        MediaPlayer.Event.EncounteredError -> {
                            listener.onPlaybackStateChanged(false)
                            listener.onPlayerError("ไม่สามารถเล่นไฟล์นี้ได้")
                        }
                    }
                }
            }
            libVLC = vlc
            mediaPlayer = mp
        } catch (e: Throwable) {
            listener.onPlayerError("เริ่มต้นตัวเล่นวิดีโอไม่สำเร็จ: ${e.message ?: "unknown"}")
        }
    }

    fun playSong(song: SongItem, startPositionMs: Long = 0L) {
        val mp = mediaPlayer ?: run {
            listener.onPlayerError("ตัวเล่นวิดีโอยังไม่พร้อมใช้งาน")
            return
        }
        val vlc = libVLC ?: return

        mp.stop()
        closePfd()

        currentSong = song
        pendingSeekMs = startPositionMs

        val media: Media = try {
            when (song.sourceType) {
                SongItem.SourceType.LOCAL -> {
                    val uri = Uri.parse(song.uri)
                    if (uri.scheme == "content") {
                        val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                            ?: throw IllegalStateException("เปิดไฟล์ในเครื่องไม่ได้")
                        currentPfd = pfd
                        Media(vlc, pfd.fileDescriptor)
                    } else {
                        Media(vlc, uri)
                    }
                }
                SongItem.SourceType.WEBDAV -> {
                    val streamUrl = authProxy.buildProxiedUrl(song.uri)
                    Media(vlc, Uri.parse(streamUrl))
                }
            }
        } catch (e: Exception) {
            listener.onPlayerError(e.message ?: "เปิดสื่อไม่สำเร็จ")
            return
        }

        media.setHWDecoderEnabled(true, false)
        media.addOption(":stereo-mode=${vocalMode.stereoModeArg}")
        mp.media = media
        media.release()
        mp.play()
    }

    fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (mp.isPlaying) {
            mp.pause()
        } else if (mp.hasMedia()) {
            mp.play()
        }
    }

    fun cycleVocalMode(): VocalMode {
        val values = VocalMode.entries
        val next = values[(vocalMode.ordinal + 1) % values.size]
        setVocalMode(next)
        return next
    }

    fun setVocalMode(mode: VocalMode) {
        if (vocalMode == mode) return
        vocalMode = mode
        val activeSong = currentSong ?: return
        val savedTime = (mediaPlayer?.time ?: 0L).coerceAtLeast(0L)
        playSong(activeSong, savedTime)
    }

    fun cycleScaleMode(): ScaleMode {
        val values = ScaleMode.entries
        val next = values[(scaleMode.ordinal + 1) % values.size]
        scaleMode = next
        mediaPlayer?.videoScale = next.scaleType
        return next
    }

    fun getAudioTracks(): List<MediaPlayer.TrackDescription> {
        return mediaPlayer?.audioTracks?.toList().orEmpty()
    }

    fun getCurrentAudioTrackId(): Int = mediaPlayer?.audioTrack ?: -1

    fun setAudioTrack(trackId: Int) {
        mediaPlayer?.setAudioTrack(trackId)
    }

    fun getTimeMs(): Long = mediaPlayer?.time ?: 0L

    fun getLengthMs(): Long = mediaPlayer?.length ?: 0L

    fun isPlaying(): Boolean = mediaPlayer?.isPlaying == true

    fun seekTo(timeMs: Long) {
        val mp = mediaPlayer ?: return
        if (mp.isSeekable) {
            mp.time = timeMs
        }
    }

    fun onAttachView() {
        val mp = mediaPlayer ?: return
        if (!viewsAttached) {
            runCatching {
                mp.attachViews(videoLayout, null, false, false)
                mp.videoScale = scaleMode.scaleType
                viewsAttached = true
            }
        }
    }

    fun onDetachView() {
        val mp = mediaPlayer ?: return
        if (viewsAttached) {
            runCatching { mp.detachViews() }
            viewsAttached = false
        }
    }

    private fun closePfd() {
        runCatching { currentPfd?.close() }
        currentPfd = null
    }

    private fun releaseVlcOnly() {
        runCatching {
            mediaPlayer?.stop()
            if (viewsAttached) {
                mediaPlayer?.detachViews()
                viewsAttached = false
            }
            mediaPlayer?.release()
        }
        runCatching { libVLC?.release() }
        closePfd()
        mediaPlayer = null
        libVLC = null
    }

    fun release() {
        releaseVlcOnly()
        authProxy.stop()
    }
}

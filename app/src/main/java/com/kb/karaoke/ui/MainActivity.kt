package com.kb.karaoke.ui

import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.kb.karaoke.R
import com.kb.karaoke.model.NasConfig
import com.kb.karaoke.model.SongItem
import com.kb.karaoke.network.WebDavClient
import com.kb.karaoke.player.KaraokePlayerManager
import com.kb.karaoke.storage.LocalScanner
import com.kb.karaoke.storage.SongRepository
import org.videolan.libvlc.util.VLCVideoLayout
import java.util.concurrent.Executors

/**
 * Main screen of KB Karaoke: video playback on top/left, searchable song library & queue on bottom/right.
 */
class MainActivity : AppCompatActivity(), KaraokePlayerManager.Listener {

    private lateinit var repository: SongRepository
    private lateinit var playerManager: KaraokePlayerManager
    private lateinit var songAdapter: SongAdapter
    private val webDavClient = WebDavClient()
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var videoContainer: View
    private lateinit var videoLayout: VLCVideoLayout
    private lateinit var controlsOverlay: View
    private lateinit var panelContainer: View
    private lateinit var tvNowPlaying: TextView
    private lateinit var tvTime: TextView
    private lateinit var seekBar: SeekBar
    private lateinit var btnPlayPause: ImageButton
    private lateinit var btnNext: ImageButton
    private lateinit var btnVocalMode: Button
    private lateinit var btnAudioTrack: Button
    private lateinit var btnScaleMode: Button
    private lateinit var btnFullscreen: ImageButton

    private lateinit var btnTabLibrary: Button
    private lateinit var btnTabQueue: Button
    private lateinit var btnLocalFolder: Button
    private lateinit var btnNasSettings: Button
    private lateinit var etSearch: EditText
    private lateinit var tvStatus: TextView
    private lateinit var recyclerView: RecyclerView

    private val allSongs = mutableListOf<SongItem>()
    private val queueSongs = mutableListOf<SongItem>()
    private var showQueueTab = false
    private var isFullscreen = false
    private var isUserSeeking = false
    private var controlsVisible = true

    private val progressRunnable = object : Runnable {
        override fun run() {
            updateProgressUi()
            mainHandler.postDelayed(this, 500L)
        }
    }

    private val hideControlsRunnable = Runnable {
        if (playerManager.isPlaying() && controlsVisible) {
            setControlsVisible(false)
        }
    }

    private val openFolderLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            repository.saveLocalTreeUri(uri.toString())
            scanLocalFolder(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        repository = SongRepository(this)
        bindViews()
        setupPlayer()
        setupRecyclerAndControls()
        setupBackNavigation()

        val savedNas = repository.loadNasConfig()
        playerManager.updateNasConfig(savedNas)
        allSongs.addAll(repository.loadSongs())
        refreshList()
    }

    private fun bindViews() {
        videoContainer = findViewById(R.id.videoContainer)
        videoLayout = findViewById(R.id.vlcVideoLayout)
        controlsOverlay = findViewById(R.id.controlsOverlay)
        panelContainer = findViewById(R.id.panelContainer)
        tvNowPlaying = findViewById(R.id.tvNowPlaying)
        tvTime = findViewById(R.id.tvTime)
        seekBar = findViewById(R.id.seekBar)
        btnPlayPause = findViewById(R.id.btnPlayPause)
        btnNext = findViewById(R.id.btnNext)
        btnVocalMode = findViewById(R.id.btnVocalMode)
        btnAudioTrack = findViewById(R.id.btnAudioTrack)
        btnScaleMode = findViewById(R.id.btnScaleMode)
        btnFullscreen = findViewById(R.id.btnFullscreen)

        btnTabLibrary = findViewById(R.id.btnTabLibrary)
        btnTabQueue = findViewById(R.id.btnTabQueue)
        btnLocalFolder = findViewById(R.id.btnLocalFolder)
        btnNasSettings = findViewById(R.id.btnNasSettings)
        etSearch = findViewById(R.id.etSearch)
        tvStatus = findViewById(R.id.tvStatus)
        recyclerView = findViewById(R.id.rvSongs)
    }

    private fun setupPlayer() {
        playerManager = KaraokePlayerManager(this, videoLayout, this)
        btnVocalMode.text = playerManager.vocalMode.label
        btnScaleMode.text = playerManager.scaleMode.label
    }

    private fun setupRecyclerAndControls() {
        songAdapter = SongAdapter(
            onPlayClick = { song, index ->
                if (showQueueTab) {
                    playFromQueueAt(index)
                } else {
                    playNow(song)
                }
            },
            onSecondaryClick = { song, index ->
                if (showQueueTab) {
                    if (index in queueSongs.indices) {
                        queueSongs.removeAt(index)
                        refreshList()
                    }
                } else {
                    enqueueSong(song)
                }
            }
        )
        recyclerView.layoutManager = LinearLayoutManager(this)
        recyclerView.adapter = songAdapter

        videoContainer.setOnClickListener {
            setControlsVisible(!controlsVisible)
        }

        btnPlayPause.setOnClickListener {
            playerManager.togglePlayPause()
            scheduleAutoHideControls()
        }

        btnNext.setOnClickListener {
            playNextInQueue()
            scheduleAutoHideControls()
        }

        btnVocalMode.setOnClickListener {
            val mode = playerManager.cycleVocalMode()
            btnVocalMode.text = mode.label
            toast("โหมดเสียง: ${mode.label}")
            scheduleAutoHideControls()
        }

        btnAudioTrack.setOnClickListener {
            showAudioTrackDialog()
            scheduleAutoHideControls()
        }

        btnScaleMode.setOnClickListener {
            val mode = playerManager.cycleScaleMode()
            btnScaleMode.text = mode.label
            toast("ขนาดภาพ: ${mode.label}")
            scheduleAutoHideControls()
        }

        btnFullscreen.setOnClickListener {
            toggleFullscreen()
        }

        seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val duration = playerManager.getLengthMs()
                    if (duration > 0) {
                        val previewMs = duration * progress / 1000L
                        tvTime.text = "${formatTime(previewMs)} / ${formatTime(duration)}"
                    }
                }
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                isUserSeeking = true
                mainHandler.removeCallbacks(hideControlsRunnable)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                val duration = playerManager.getLengthMs()
                if (duration > 0 && sb != null) {
                    playerManager.seekTo(duration * sb.progress / 1000L)
                }
                isUserSeeking = false
                scheduleAutoHideControls()
            }
        })

        btnTabLibrary.setOnClickListener {
            showQueueTab = false
            refreshList()
        }

        btnTabQueue.setOnClickListener {
            showQueueTab = true
            refreshList()
        }

        btnLocalFolder.setOnClickListener {
            openFolderLauncher.launch(null)
        }

        btnNasSettings.setOnClickListener {
            showNasSettingsDialog()
        }

        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                refreshList()
            }
        })
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (isFullscreen) {
                    toggleFullscreen()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    private fun playNow(song: SongItem) {
        tvNowPlaying.text = if (song.artist.isNotBlank()) {
            "${song.title} — ${song.artist}"
        } else {
            song.title
        }
        playerManager.playSong(song)
        refreshList()
        scheduleAutoHideControls()
    }

    private fun enqueueSong(song: SongItem) {
        if (playerManager.currentSong == null) {
            playNow(song)
            return
        }
        queueSongs.add(song)
        refreshList()
        toast("เพิ่ม \"${song.title}\" ลงคิวแล้ว (คิวทั้งหมด ${queueSongs.size} เพลง)")
    }

    private fun playFromQueueAt(index: Int) {
        if (index !in queueSongs.indices) return
        val song = queueSongs.removeAt(index)
        playNow(song)
    }

    private fun playNextInQueue() {
        if (queueSongs.isEmpty()) {
            toast("ไม่มีเพลงถัดไปในคิว")
            return
        }
        val next = queueSongs.removeAt(0)
        playNow(next)
    }

    private fun refreshList() {
        val query = etSearch.text?.toString().orEmpty().trim().lowercase()
        val source = if (showQueueTab) queueSongs else allSongs
        val filtered = if (query.isEmpty()) {
            source
        } else {
            source.filter {
                it.title.lowercase().contains(query) ||
                    it.artist.lowercase().contains(query) ||
                    it.fileName.lowercase().contains(query)
            }
        }

        btnTabLibrary.alpha = if (!showQueueTab) 1.0f else 0.6f
        btnTabQueue.alpha = if (showQueueTab) 1.0f else 0.6f
        btnTabLibrary.text = "คลังเพลง (${allSongs.size})"
        btnTabQueue.text = "คิวเพลง (${queueSongs.size})"

        songAdapter.submitList(
            newItems = filtered,
            queueMode = showQueueTab,
            currentId = playerManager.currentSong?.id
        )

        tvStatus.text = when {
            showQueueTab && queueSongs.isEmpty() -> "คิวเพลงว่าง — กดปุ่ม + ที่เพลงในคลังเพื่อเพิ่มคิว"
            !showQueueTab && allSongs.isEmpty() -> "ยังไม่มีเพลง — กด \"โฟลเดอร์เครื่อง\" หรือ \"ตั้งค่า NAS\" เพื่อสแกนเพลง"
            else -> "แสดง ${filtered.size} เพลง • ใช้งานฟรีไม่จำกัดวัน"
        }
    }

    private fun scanLocalFolder(treeUri: Uri) {
        tvStatus.text = "กำลังสแกนโฟลเดอร์ในเครื่อง..."
        worker.execute {
            val scanned = LocalScanner.scanTree(this, treeUri)
            runOnUiThread {
                mergeSongs(SongItem.SourceType.LOCAL, scanned)
                toast("สแกนเพลงในเครื่องพบ ${scanned.size} เพลง")
            }
        }
    }

    private fun scanNasLibrary(config: NasConfig) {
        tvStatus.text = "กำลังเชื่อมต่อและสแกน NAS..."
        playerManager.updateNasConfig(config)
        worker.execute {
            val result = runCatching { webDavClient.scanLibrary(config) }
            runOnUiThread {
                result.onSuccess { scanned ->
                    mergeSongs(SongItem.SourceType.WEBDAV, scanned)
                    toast("สแกนจาก NAS พบ ${scanned.size} เพลง")
                }.onFailure { err ->
                    tvStatus.text = "เชื่อมต่อ NAS ไม่สำเร็จ: ${err.message}"
                    toast("สแกน NAS ไม่สำเร็จ: ${err.message}")
                }
            }
        }
    }

    private fun mergeSongs(type: SongItem.SourceType, newSongs: List<SongItem>) {
        allSongs.removeAll { it.sourceType == type }
        allSongs.addAll(newSongs)
        allSongs.sortBy { it.title.lowercase() }
        repository.saveSongs(allSongs)
        refreshList()
    }

    private fun showNasSettingsDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_nas_settings, null)
        val etUrl = view.findViewById<EditText>(R.id.etNasUrl)
        val etUser = view.findViewById<EditText>(R.id.etNasUser)
        val etPass = view.findViewById<EditText>(R.id.etNasPass)
        val etRoot = view.findViewById<EditText>(R.id.etNasRoot)

        val current = repository.loadNasConfig()
        etUrl.setText(current.baseUrl)
        etUser.setText(current.username)
        etPass.setText(current.password)
        etRoot.setText(current.rootPath)

        AlertDialog.Builder(this)
            .setTitle("ตั้งค่าการเชื่อมต่อ NAS (WebDAV)")
            .setView(view)
            .setPositiveButton("บันทึกและสแกน") { _, _ ->
                val url = etUrl.text.toString().trim()
                if (url.isBlank()) {
                    toast("กรุณากรอก URL ของเซิร์ฟเวอร์ WebDAV / NAS")
                    return@setPositiveButton
                }
                val updated = NasConfig(
                    baseUrl = url,
                    username = etUser.text.toString().trim(),
                    password = etPass.text.toString(),
                    rootPath = etRoot.text.toString().trim()
                )
                repository.saveNasConfig(updated)
                scanNasLibrary(updated)
            }
            .setNegativeButton("ยกเลิก", null)
            .show()
    }

    private fun showAudioTrackDialog() {
        val tracks = playerManager.getAudioTracks()
        if (tracks.isEmpty()) {
            toast("ยังไม่มีแทร็กเสียงให้เลือก")
            return
        }
        val names = tracks.map { it.name }.toTypedArray()
        val currentId = playerManager.getCurrentAudioTrackId()
        val checkedIdx = tracks.indexOfFirst { it.id == currentId }.coerceAtLeast(0)

        AlertDialog.Builder(this)
            .setTitle("เลือกแทร็กเสียง (Audio Track)")
            .setSingleChoiceItems(names, checkedIdx) { dialog, which ->
                playerManager.setAudioTrack(tracks[which].id)
                dialog.dismiss()
            }
            .setNegativeButton("ปิด", null)
            .show()
    }

    private fun toggleFullscreen() {
        isFullscreen = !isFullscreen
        panelContainer.visibility = if (isFullscreen) View.GONE else View.VISIBLE

        val lp = videoContainer.layoutParams as LinearLayout.LayoutParams
        if (isFullscreen) {
            lp.width = LinearLayout.LayoutParams.MATCH_PARENT
            lp.height = LinearLayout.LayoutParams.MATCH_PARENT
            lp.weight = 0f
        } else {
            val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            if (isLandscape) {
                lp.width = 0
                lp.height = LinearLayout.LayoutParams.MATCH_PARENT
                lp.weight = 1.25f
            } else {
                lp.width = LinearLayout.LayoutParams.MATCH_PARENT
                lp.height = resources.getDimensionPixelSize(R.dimen.player_portrait_height)
                lp.weight = 0f
            }
        }
        videoContainer.layoutParams = lp

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (isFullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        btnFullscreen.setImageResource(
            if (isFullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen
        )
        scheduleAutoHideControls()
    }

    private fun setControlsVisible(visible: Boolean) {
        controlsVisible = visible
        controlsOverlay.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            scheduleAutoHideControls()
        } else {
            mainHandler.removeCallbacks(hideControlsRunnable)
        }
    }

    private fun scheduleAutoHideControls() {
        mainHandler.removeCallbacks(hideControlsRunnable)
        if (playerManager.isPlaying()) {
            mainHandler.postDelayed(hideControlsRunnable, 4000L)
        }
    }

    private fun updateProgressUi() {
        if (isUserSeeking) return
        val length = playerManager.getLengthMs()
        val time = playerManager.getTimeMs()
        if (length > 0L) {
            val progress = ((time * 1000L) / length).toInt().coerceIn(0, 1000)
            seekBar.progress = progress
            tvTime.text = "${formatTime(time)} / ${formatTime(length)}"
        } else {
            seekBar.progress = 0
            tvTime.text = "00:00 / 00:00"
        }
    }

    private fun formatTime(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600L
        val mins = (totalSec % 3600L) / 60L
        val secs = totalSec % 60L
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, mins, secs)
        } else {
            String.format("%02d:%02d", mins, secs)
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onPlaybackStateChanged(isPlaying: Boolean) {
        runOnUiThread {
            btnPlayPause.setImageResource(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
            )
            if (isPlaying) {
                scheduleAutoHideControls()
            } else {
                setControlsVisible(true)
            }
        }
    }

    override fun onMediaEnded() {
        runOnUiThread {
            if (queueSongs.isNotEmpty()) {
                playNextInQueue()
            } else {
                setControlsVisible(true)
            }
        }
    }

    override fun onPlayerError(message: String) {
        runOnUiThread {
            toast(message)
            setControlsVisible(true)
        }
    }

    override fun onAudioTracksReady() {
        runOnUiThread {
            val tracks = playerManager.getAudioTracks()
            btnAudioTrack.isEnabled = tracks.size > 1
        }
    }

    override fun onStart() {
        super.onStart()
        playerManager.onAttachView()
        mainHandler.post(progressRunnable)
    }

    override fun onStop() {
        super.onStop()
        mainHandler.removeCallbacks(progressRunnable)
        mainHandler.removeCallbacks(hideControlsRunnable)
        playerManager.onDetachView()
    }

    override fun onDestroy() {
        super.onDestroy()
        playerManager.release()
        worker.shutdownNow()
    }
}

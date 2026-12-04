package com.kb.karaoke.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.kb.karaoke.R
import com.kb.karaoke.model.SongItem

/**
 * Displays either the searchable song library or the active playback queue.
 */
class SongAdapter(
    private val onPlayClick: (SongItem, Int) -> Unit,
    private val onSecondaryClick: (SongItem, Int) -> Unit
) : RecyclerView.Adapter<SongAdapter.SongViewHolder>() {

    private val items = mutableListOf<SongItem>()
    var isQueueMode: Boolean = false
    var activeSongId: String? = null

    fun submitList(newItems: List<SongItem>, queueMode: Boolean, currentId: String?) {
        items.clear()
        items.addAll(newItems)
        isQueueMode = queueMode
        activeSongId = currentId
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SongViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_song, parent, false)
        return SongViewHolder(view)
    }

    override fun onBindViewHolder(holder: SongViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item, position, isQueueMode, item.id == activeSongId)
    }

    override fun getItemCount(): Int = items.size

    inner class SongViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        private val tvIndex: TextView = view.findViewById(R.id.tvIndex)
        private val tvTitle: TextView = view.findViewById(R.id.tvTitle)
        private val tvSubtitle: TextView = view.findViewById(R.id.tvSubtitle)
        private val btnAction: ImageButton = view.findViewById(R.id.btnSongAction)

        fun bind(item: SongItem, pos: Int, queueMode: Boolean, isActive: Boolean) {
            tvIndex.text = "${pos + 1}"
            tvTitle.text = item.title
            val sourceBadge = if (item.sourceType == SongItem.SourceType.WEBDAV) "NAS" else "เครื่อง"
            val subParts = buildList {
                if (item.artist.isNotBlank()) add(item.artist)
                if (item.folderPath.isNotBlank()) add(item.folderPath)
                add(sourceBadge)
            }
            tvSubtitle.text = subParts.joinToString(" • ")

            val activeColor = itemView.context.getColor(
                if (isActive) R.color.kb_accent else R.color.kb_text_primary
            )
            tvTitle.setTextColor(activeColor)

            if (queueMode) {
                btnAction.setImageResource(R.drawable.ic_close)
                btnAction.contentDescription = "ลบออกจากคิว"
            } else {
                btnAction.setImageResource(R.drawable.ic_queue_add)
                btnAction.contentDescription = "เพิ่มลงคิว"
            }

            itemView.setOnClickListener { onPlayClick(item, pos) }
            btnAction.setOnClickListener { onSecondaryClick(item, pos) }
        }
    }
}

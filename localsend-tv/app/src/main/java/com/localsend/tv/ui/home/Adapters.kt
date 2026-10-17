package com.localsend.tv.ui.home

import android.graphics.Color
import android.view.*
import android.widget.*
import androidx.cardview.widget.CardView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.localsend.tv.R
import com.localsend.tv.data.model.*

// ─── Peer Card Adapter ────────────────────────────────────────────────────────

class PeerCardAdapter(
    private val onClick: (Peer) -> Unit
) : ListAdapter<Peer, PeerCardAdapter.VH>(PeerDiff()) {

    class VH(val root: CardView) : RecyclerView.ViewHolder(root) {
        val icon: ImageView = root.findViewById(R.id.peer_icon)
        val alias: TextView = root.findViewById(R.id.peer_alias)
        val model: TextView = root.findViewById(R.id.peer_model)
        val type: TextView = root.findViewById(R.id.peer_type)
        val statusDot: View = root.findViewById(R.id.peer_status_dot)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val card = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_peer_card, parent, false) as CardView
        val vh = VH(card)
        card.isFocusable = true
        card.isFocusableInTouchMode = true
        card.setOnClickListener { onClick(getItem(vh.bindingAdapterPosition)) }

        // TV focus scaling animation
        card.setOnFocusChangeListener { v, hasFocus ->
            val scale = if (hasFocus) 1.08f else 1.0f
            v.animate().scaleX(scale).scaleY(scale).setDuration(150).start()
            if (hasFocus) {
                (v as CardView).cardElevation = 16f
            } else {
                (v as CardView).cardElevation = 6f
            }
        }
        return vh
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val peer = getItem(position)
        holder.alias.text = peer.info.alias
        holder.model.text = peer.info.deviceModel ?: "Unknown Device"
        holder.type.text = peer.info.deviceType.replaceFirstChar { it.uppercase() }

        val iconRes = when (peer.info.deviceType) {
            "mobile" -> android.R.drawable.ic_menu_call
            "desktop" -> android.R.drawable.ic_menu_sort_by_size
            "tv" -> android.R.drawable.ic_media_play
            else -> android.R.drawable.ic_menu_info_details
        }
        holder.icon.setImageResource(iconRes)
        holder.statusDot.setBackgroundResource(
            if (peer.isOnline) R.drawable.dot_green else R.drawable.dot_red
        )
    }

    class PeerDiff : DiffUtil.ItemCallback<Peer>() {
        override fun areItemsTheSame(old: Peer, new: Peer) = old.info.fingerprint == new.info.fingerprint
        override fun areContentsTheSame(old: Peer, new: Peer) = old == new
    }
}

// ─── Recent Files Adapter ─────────────────────────────────────────────────────

class RecentFileAdapter(
    private val onClick: (ReceivedFileEntity) -> Unit
) : ListAdapter<ReceivedFileEntity, RecentFileAdapter.VH>(FileDiff()) {

    class VH(root: View) : RecyclerView.ViewHolder(root) {
        val icon: ImageView = root.findViewById(R.id.file_icon)
        val name: TextView = root.findViewById(R.id.file_name)
        val size: TextView = root.findViewById(R.id.file_size)
        val status: TextView = root.findViewById(R.id.file_status)
        val progressBar: ProgressBar? = root.findViewById(R.id.file_progress)
        val incompleteWarning: View? = root.findViewById(R.id.incomplete_warning)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_recent_file, parent, false)
        val vh = VH(v)
        v.isFocusable = true
        v.isFocusableInTouchMode = true
        v.setOnClickListener { onClick(getItem(vh.bindingAdapterPosition)) }
        v.setOnFocusChangeListener { view, hasFocus ->
            val bg = if (hasFocus) 0x33FFFFFF.toInt() else 0x00000000.toInt()
            view.setBackgroundColor(bg)
        }
        return vh
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val file = getItem(position)
        holder.name.text = file.fileName
        holder.size.text = "${formatBytes(file.receivedBytes)} / ${formatBytes(file.totalBytes)}"

        val statusEnum = file.transferStatus
        holder.status.text = when (statusEnum) {
            TransferStatus.COMPLETED -> "✓ Complete"
            TransferStatus.INCOMPLETE -> "⚠ Incomplete"
            TransferStatus.FAILED -> "✗ Failed"
            TransferStatus.CANCELLED -> "Cancelled"
            TransferStatus.IN_PROGRESS -> "Receiving..."
            else -> statusEnum.name
        }

        val statusColor = when (statusEnum) {
            TransferStatus.COMPLETED -> 0xFF4CAF50.toInt()
            TransferStatus.INCOMPLETE -> 0xFFFF9800.toInt()
            TransferStatus.FAILED -> 0xFFF44336.toInt()
            TransferStatus.CANCELLED -> 0xFF9E9E9E.toInt()
            else -> 0xFF2196F3.toInt()
        }
        holder.status.setTextColor(statusColor)

        // Show progress for in-progress or incomplete
        holder.progressBar?.let { pb ->
            val progress = if (file.totalBytes > 0) {
                (file.receivedBytes * 100 / file.totalBytes).toInt()
            } else 0
            pb.progress = progress
            pb.visibility = if (statusEnum == TransferStatus.IN_PROGRESS || statusEnum == TransferStatus.INCOMPLETE) View.VISIBLE else View.GONE
        }

        // Incomplete warning icon
        holder.incompleteWarning?.visibility =
            if (statusEnum == TransferStatus.INCOMPLETE) View.VISIBLE else View.GONE

        // File type icon
        val iconRes = when {
            file.fileType.startsWith("video/") -> android.R.drawable.ic_media_play
            file.fileType.startsWith("image/") -> android.R.drawable.ic_menu_gallery
            file.fileType.startsWith("audio/") -> android.R.drawable.ic_lock_silent_mode_off
            file.fileType.contains("pdf") -> android.R.drawable.ic_menu_agenda
            else -> android.R.drawable.ic_menu_save
        }
        holder.icon.setImageResource(iconRes)
    }

    class FileDiff : DiffUtil.ItemCallback<ReceivedFileEntity>() {
        override fun areItemsTheSame(old: ReceivedFileEntity, new: ReceivedFileEntity) = old.id == new.id
        override fun areContentsTheSame(old: ReceivedFileEntity, new: ReceivedFileEntity) = old == new
    }
}

// ─── Active Transfer Adapter ──────────────────────────────────────────────────

class ActiveTransferAdapter(
    private val onCancel: (TransferSession) -> Unit,
    private val onView: (TransferSession) -> Unit
) : ListAdapter<TransferSession, ActiveTransferAdapter.VH>(SessionDiff()) {

    class VH(root: View) : RecyclerView.ViewHolder(root) {
        val tvSender: TextView = root.findViewById(R.id.tv_sender)
        val tvProgress: TextView = root.findViewById(R.id.tv_progress)
        val tvSpeed: TextView = root.findViewById(R.id.tv_speed)
        val tvEta: TextView = root.findViewById(R.id.tv_eta)
        val tvFiles: TextView = root.findViewById(R.id.tv_files)
        val progressBar: ProgressBar = root.findViewById(R.id.transfer_progress_bar)
        val btnCancel: View = root.findViewById(R.id.btn_cancel)
        val btnView: View = root.findViewById(R.id.btn_view)
        val statusIcon: ImageView = root.findViewById(R.id.status_icon)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_active_transfer, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val session = getItem(position)

        holder.tvSender.text = "From: ${session.senderAlias}"
        holder.tvProgress.text = "${formatBytes(session.receivedBytes)} / ${formatBytes(session.totalBytes)}"
        holder.tvFiles.text = "${session.completedCount}/${session.fileCount} files"
        holder.progressBar.progress = session.progressPercent

        // Calculate average speed and ETA
        val avgSpeed = session.files.values.mapNotNull {
            if (it.speedBytesPerSec > 0) it.speedBytesPerSec else null
        }.average().toLong()
        if (avgSpeed > 0) {
            holder.tvSpeed.text = "${formatBytes(avgSpeed)}/s"
            val remainingBytes = session.totalBytes - session.receivedBytes
            val etaSec = if (avgSpeed > 0) remainingBytes / avgSpeed else 0L
            holder.tvEta.text = "ETA: ${formatDuration(etaSec * 1000)}"
        } else {
            holder.tvSpeed.text = "Calculating..."
            holder.tvEta.text = ""
        }

        val statusRes = when (session.overallStatus) {
            TransferStatus.IN_PROGRESS -> android.R.drawable.stat_sys_download
            TransferStatus.COMPLETED -> android.R.drawable.ic_menu_save
            TransferStatus.FAILED -> android.R.drawable.ic_dialog_alert
            TransferStatus.INCOMPLETE -> android.R.drawable.ic_dialog_alert
            else -> android.R.drawable.ic_menu_info_details
        }
        holder.statusIcon.setImageResource(statusRes)

        holder.btnCancel.setOnClickListener { onCancel(session) }
        holder.btnView.setOnClickListener { onView(session) }
        holder.btnCancel.isFocusable = true
        holder.btnView.isFocusable = true
    }

    class SessionDiff : DiffUtil.ItemCallback<TransferSession>() {
        override fun areItemsTheSame(old: TransferSession, new: TransferSession) = old.sessionId == new.sessionId
        override fun areContentsTheSame(old: TransferSession, new: TransferSession) =
            old.receivedBytes == new.receivedBytes && old.overallStatus == new.overallStatus
    }
}

package com.localsend.tv.ui.receive

import android.view.*
import android.widget.*
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.localsend.tv.R
import com.localsend.tv.data.model.*

/**
 * Shows per-file transfer progress with clear status indicators.
 * Specifically addresses the "stuck at 0/1" problem by showing:
 * - Exact byte count (e.g., "1.2 GB / 4.5 GB")
 * - Transfer speed per file
 * - INCOMPLETE status with explanation when partial
 * - SHA256 verification status
 */
class FileProgressAdapter : ListAdapter<FileTransferState, FileProgressAdapter.VH>(Diff()) {

    class VH(root: View) : RecyclerView.ViewHolder(root) {
        val tvFileName: TextView = root.findViewById(R.id.tv_file_name)
        val tvFileSize: TextView = root.findViewById(R.id.tv_file_size)
        val tvStatus: TextView = root.findViewById(R.id.tv_file_status)
        val tvSpeed: TextView = root.findViewById(R.id.tv_file_speed)
        val tvEta: TextView = root.findViewById(R.id.tv_file_eta)
        val progressBar: ProgressBar = root.findViewById(R.id.file_progress_bar)
        val statusIcon: ImageView = root.findViewById(R.id.iv_file_status_icon)
        val incompleteDetail: TextView = root.findViewById(R.id.tv_incomplete_detail)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val v = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_file_progress, parent, false)
        return VH(v)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val f = getItem(position)

        holder.tvFileName.text = f.fileName
        holder.tvFileSize.text = "${formatBytes(f.receivedBytes)} / ${formatBytes(f.totalBytes)}"
        holder.progressBar.progress = f.progressPercent

        when (f.status) {
            TransferStatus.PENDING -> {
                holder.tvStatus.text = "Waiting..."
                holder.tvStatus.setTextColor(0xFF9E9E9E.toInt())
                holder.statusIcon.setImageResource(android.R.drawable.ic_menu_rotate)
                holder.incompleteDetail.visibility = View.GONE
            }
            TransferStatus.ACCEPTED, TransferStatus.IN_PROGRESS -> {
                holder.tvStatus.text = "Receiving ${f.progressPercent}%"
                holder.tvStatus.setTextColor(0xFF2196F3.toInt())
                holder.statusIcon.setImageResource(android.R.drawable.stat_sys_download)
                holder.tvSpeed.text = if (f.speedBytesPerSec > 0) "${formatBytes(f.speedBytesPerSec)}/s" else "—"
                holder.tvEta.text = if (f.etaSeconds > 0) "~${formatDuration(f.etaSeconds * 1000)}" else ""
                holder.incompleteDetail.visibility = View.GONE
            }
            TransferStatus.COMPLETED -> {
                holder.tvStatus.text = if (f.checksumVerified) "✓ Verified" else "✓ Complete"
                holder.tvStatus.setTextColor(0xFF4CAF50.toInt())
                holder.statusIcon.setImageResource(android.R.drawable.ic_menu_save)
                holder.tvSpeed.text = "Done in ${formatDuration(f.elapsedMs)}"
                holder.tvEta.text = ""
                holder.incompleteDetail.visibility = View.GONE
            }
            TransferStatus.INCOMPLETE -> {
                holder.tvStatus.text = "⚠ INCOMPLETE"
                holder.tvStatus.setTextColor(0xFFFF9800.toInt())
                holder.statusIcon.setImageResource(android.R.drawable.ic_dialog_alert)
                // Show the exact shortage - helps user know the file is corrupted
                val missing = f.totalBytes - f.receivedBytes
                holder.incompleteDetail.text =
                    "Only ${formatBytes(f.receivedBytes)} received of ${formatBytes(f.totalBytes)}\n" +
                    "Missing: ${formatBytes(missing)} — file may be corrupted or unplayable\n" +
                    f.error.orEmpty()
                holder.incompleteDetail.visibility = View.VISIBLE
            }
            TransferStatus.FAILED -> {
                holder.tvStatus.text = "✗ Failed"
                holder.tvStatus.setTextColor(0xFFF44336.toInt())
                holder.statusIcon.setImageResource(android.R.drawable.ic_dialog_alert)
                holder.incompleteDetail.text = f.error ?: "Transfer failed"
                holder.incompleteDetail.visibility = View.VISIBLE
            }
            TransferStatus.CANCELLED -> {
                holder.tvStatus.text = "Cancelled"
                holder.tvStatus.setTextColor(0xFF9E9E9E.toInt())
                holder.statusIcon.setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
                holder.incompleteDetail.visibility = View.GONE
            }
        }
    }

    class Diff : DiffUtil.ItemCallback<FileTransferState>() {
        override fun areItemsTheSame(old: FileTransferState, new: FileTransferState) = old.fileId == new.fileId
        override fun areContentsTheSame(old: FileTransferState, new: FileTransferState) =
            old.receivedBytes == new.receivedBytes && old.status == new.status
    }
}

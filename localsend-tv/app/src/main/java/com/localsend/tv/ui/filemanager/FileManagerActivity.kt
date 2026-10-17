package com.localsend.tv.ui.filemanager

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.View
import android.webkit.MimeTypeMap
import android.widget.*
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.*
import com.localsend.tv.R
import com.localsend.tv.data.db.LocalSendDatabase
import com.localsend.tv.data.model.*
import com.localsend.tv.databinding.ActivityFileManagerBinding
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/**
 * TV-optimised file manager.
 * Features:
 * - D-pad navigable grid/list view
 * - Async file loading with proper loading/error states (for low-end TVs)
 * - Shows INCOMPLETE files with warning badges
 * - Category filter bar (All / Video / Image / Audio / Documents)
 * - Breadcrumb navigation
 * - File open / share / delete via context menu
 * - Memory efficient: only loads thumbnails when needed
 */
@AndroidEntryPoint
class FileManagerActivity : FragmentActivity() {

    @Inject lateinit var database: LocalSendDatabase

    private lateinit var binding: ActivityFileManagerBinding
    private lateinit var fileAdapter: FileManagerAdapter
    private var currentPath: String = Environment.getExternalStorageDirectory().absolutePath
    private var currentCategory: FileCategory = FileCategory.ALL
    private val pathStack = ArrayDeque<String>()

    private val incompleteFilePaths = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityFileManagerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupUI()
        loadIncompleteFiles()
        loadDirectory(currentPath)
    }

    private fun setupUI() {
        fileAdapter = FileManagerAdapter(
            onFileClick = { file -> handleFileClick(file) },
            onFileLongClick = { file -> showFileOptions(file) }
        )
        binding.rvFiles.apply {
            layoutManager = GridLayoutManager(this@FileManagerActivity, 4).apply {
                spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                    override fun getSpanSize(position: Int) =
                        if (fileAdapter.getItemViewType(position) == FileManagerAdapter.VIEW_FOLDER) 2 else 1
                }
            }
            adapter = fileAdapter
        }

        // Category filter chips
        val categories = listOf("All", "Video", "Image", "Audio", "Document")
        binding.categoryGroup.removeAllViews()
        categories.forEachIndexed { idx, label ->
            val btn = Button(this).apply {
                text = label
                id = View.generateViewId()
                isFocusable = true
                setPadding(32, 16, 32, 16)
                setOnClickListener {
                    currentCategory = when(label) {
                        "Video" -> FileCategory.VIDEO
                        "Image" -> FileCategory.IMAGE
                        "Audio" -> FileCategory.AUDIO
                        "Document" -> FileCategory.DOCUMENT
                        else -> FileCategory.ALL
                    }
                    loadDirectory(currentPath)
                }
            }
            binding.categoryGroup.addView(btn)
        }

        binding.btnBack.setOnClickListener { navigateUp() }
        binding.btnHome.setOnClickListener {
            currentPath = Environment.getExternalStorageDirectory().absolutePath
            pathStack.clear()
            loadDirectory(currentPath)
        }
        binding.btnLocalsendFolder.setOnClickListener {
            val lsPath = "${Environment.getExternalStorageDirectory()}/Download/LocalSend"
            File(lsPath).mkdirs()
            currentPath = lsPath
            loadDirectory(currentPath)
        }
    }

    private fun loadIncompleteFiles() {
        lifecycleScope.launch {
            database.receivedFilesDao().getIncompleteFiles().collect { entities ->
                incompleteFilePaths.clear()
                entities.forEach { it.localPath?.let { p -> incompleteFilePaths.add(p) } }
            }
        }
    }

    private fun loadDirectory(path: String) {
        binding.progressBar.visibility = View.VISIBLE
        binding.errorView.visibility = View.GONE
        binding.emptyView.visibility = View.GONE
        binding.tvCurrentPath.text = path

        lifecycleScope.launch {
            try {
                val files = withContext(Dispatchers.IO) {
                    loadFiles(path)
                }
                binding.progressBar.visibility = View.GONE
                if (files.isEmpty()) {
                    binding.emptyView.visibility = View.VISIBLE
                } else {
                    fileAdapter.submitList(files)
                }
                // Update breadcrumb
                binding.tvBreadcrumb.text = buildBreadcrumb(path)
            } catch (e: Exception) {
                binding.progressBar.visibility = View.GONE
                binding.errorView.visibility = View.VISIBLE
                binding.tvError.text = "Cannot access folder: ${e.message}"
            }
        }
    }

    private fun loadFiles(path: String): List<FileItem> {
        val dir = File(path)
        if (!dir.exists() || !dir.canRead()) return emptyList()

        val items = dir.listFiles()?.toList() ?: return emptyList()

        return items
            .filter { f ->
                if (f.isDirectory) true
                else {
                    val mime = getMimeType(f.name)
                    when (currentCategory) {
                        FileCategory.ALL -> true
                        FileCategory.VIDEO -> mime.startsWith("video/")
                        FileCategory.IMAGE -> mime.startsWith("image/")
                        FileCategory.AUDIO -> mime.startsWith("audio/")
                        FileCategory.DOCUMENT -> mime.contains("pdf") || mime.contains("text") || mime.contains("document")
                        FileCategory.APK -> f.name.endsWith(".apk")
                        FileCategory.OTHER -> true
                    }
                }
            }
            .sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            .map { f ->
                val mime = if (f.isDirectory) "inode/directory" else getMimeType(f.name)
                FileItem(
                    name = f.name,
                    path = f.absolutePath,
                    size = if (f.isDirectory) 0L else f.length(),
                    mimeType = mime,
                    isDirectory = f.isDirectory,
                    lastModified = f.lastModified(),
                    isIncomplete = incompleteFilePaths.contains(f.absolutePath)
                )
            }
    }

    private fun getMimeType(fileName: String): String {
        val ext = fileName.substringAfterLast('.', "")
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext.lowercase()) ?: "application/octet-stream"
    }

    private fun buildBreadcrumb(path: String): String {
        val root = Environment.getExternalStorageDirectory().absolutePath
        val relative = path.removePrefix(root).trim('/')
        return "Home" + if (relative.isEmpty()) "" else " > ${relative.replace('/', ' > '.single())}"
    }

    private fun handleFileClick(file: FileItem) {
        if (file.isDirectory) {
            pathStack.addLast(currentPath)
            currentPath = file.path
            loadDirectory(currentPath)
        } else {
            if (file.isIncomplete) {
                showIncompleteWarning(file)
            } else {
                openFile(file)
            }
        }
    }

    private fun showIncompleteWarning(file: FileItem) {
        android.app.AlertDialog.Builder(this)
            .setTitle("⚠ Incomplete File")
            .setMessage(
                "${file.name}\n\n" +
                "This file was not fully received. It may be corrupted or unplayable.\n\n" +
                "Received: ${file.displaySize}\n\n" +
                "Do you want to open it anyway?"
            )
            .setPositiveButton("Open Anyway") { _, _ -> openFile(file) }
            .setNegativeButton("Delete") { _, _ -> deleteFile(file) }
            .setNeutralButton("Cancel", null)
            .show()
    }

    private fun openFile(file: FileItem) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this, "${packageName}.fileprovider", File(file.path)
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, file.mimeType)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            startActivity(Intent.createChooser(intent, "Open with"))
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot open file: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun deleteFile(file: FileItem) {
        lifecycleScope.launch(Dispatchers.IO) {
            File(file.path).delete()
            withContext(Dispatchers.Main) {
                loadDirectory(currentPath)
            }
        }
    }

    private fun showFileOptions(file: FileItem) {
        val options = if (file.isIncomplete) {
            arrayOf("Open (⚠ Incomplete)", "Delete", "Cancel")
        } else {
            arrayOf("Open", "Share", "Delete", "Cancel")
        }
        android.app.AlertDialog.Builder(this)
            .setTitle(file.name)
            .setItems(options) { _, which ->
                when (options[which]) {
                    "Open", "Open (⚠ Incomplete)" -> handleFileClick(file)
                    "Share" -> shareFile(file)
                    "Delete" -> deleteFile(file)
                }
            }.show()
    }

    private fun shareFile(file: FileItem) {
        try {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                this, "${packageName}.fileprovider", File(file.path)
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = file.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
            startActivity(Intent.createChooser(intent, "Share"))
        } catch (e: Exception) {
            Toast.makeText(this, "Cannot share: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun navigateUp() {
        if (pathStack.isNotEmpty()) {
            currentPath = pathStack.removeLast()
            loadDirectory(currentPath)
        } else {
            finish()
        }
    }

    override fun onBackPressed() {
        if (pathStack.isNotEmpty()) navigateUp()
        else super.onBackPressed()
    }
}

// ─── File Manager Adapter ─────────────────────────────────────────────────────

class FileManagerAdapter(
    private val onFileClick: (FileItem) -> Unit,
    private val onFileLongClick: (FileItem) -> Boolean
) : ListAdapter<FileItem, FileManagerAdapter.VH>(Diff()) {

    companion object {
        const val VIEW_FOLDER = 0
        const val VIEW_FILE = 1
    }

    class VH(root: View) : RecyclerView.ViewHolder(root) {
        val icon: ImageView = root.findViewById(R.id.iv_file_icon)
        val name: TextView = root.findViewById(R.id.tv_file_name)
        val size: TextView = root.findViewById(R.id.tv_file_size)
        val incompleteTag: View? = root.findViewById(R.id.incomplete_tag)
        val card: androidx.cardview.widget.CardView? = root as? androidx.cardview.widget.CardView
    }

    override fun getItemViewType(position: Int) =
        if (getItem(position).isDirectory) VIEW_FOLDER else VIEW_FILE

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val layout = if (viewType == VIEW_FOLDER) R.layout.item_folder_card else R.layout.item_file_card
        val v = LayoutInflater.from(parent.context).inflate(layout, parent, false)
        val vh = VH(v)
        v.isFocusable = true
        v.isFocusableInTouchMode = true
        v.setOnClickListener { onFileClick(getItem(vh.bindingAdapterPosition)) }
        v.setOnLongClickListener { onFileLongClick(getItem(vh.bindingAdapterPosition)) }
        v.setOnFocusChangeListener { view, hasFocus ->
            val scale = if (hasFocus) 1.06f else 1f
            view.animate().scaleX(scale).scaleY(scale).setDuration(120).start()
        }
        return vh
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        val file = getItem(position)
        holder.name.text = file.name
        holder.size.text = if (file.isDirectory) "Folder" else file.displaySize

        val iconRes = when {
            file.isDirectory -> android.R.drawable.ic_menu_sort_by_size
            file.mimeType.startsWith("video/") -> android.R.drawable.ic_media_play
            file.mimeType.startsWith("image/") -> android.R.drawable.ic_menu_gallery
            file.mimeType.startsWith("audio/") -> android.R.drawable.ic_lock_silent_mode_off
            file.name.endsWith(".apk") -> android.R.drawable.ic_menu_upload
            else -> android.R.drawable.ic_menu_save
        }
        holder.icon.setImageResource(iconRes)

        // Show warning badge for incomplete files
        holder.incompleteTag?.visibility =
            if (file.isIncomplete) View.VISIBLE else View.GONE

        // Red tint for incomplete
        if (file.isIncomplete) {
            holder.card?.setCardBackgroundColor(0xFF3D1010.toInt())
        } else {
            holder.card?.setCardBackgroundColor(0xFF1E2340.toInt())
        }
    }

    class Diff : DiffUtil.ItemCallback<FileItem>() {
        override fun areItemsTheSame(old: FileItem, new: FileItem) = old.path == new.path
        override fun areContentsTheSame(old: FileItem, new: FileItem) = old == new
    }
}

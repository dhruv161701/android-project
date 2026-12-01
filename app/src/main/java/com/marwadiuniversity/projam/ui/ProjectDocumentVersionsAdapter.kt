package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ProjectDocumentVersion

class ProjectDocumentVersionsAdapter(
    private val onDownloadClick: (ProjectDocumentVersion) -> Unit
) : ListAdapter<ProjectDocumentVersion, ProjectDocumentVersionsAdapter.VersionViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VersionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_document_version, parent, false)
        return VersionViewHolder(view)
    }

    override fun onBindViewHolder(holder: VersionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class VersionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvVersionPill: TextView = itemView.findViewById(R.id.tv_version_pill)
        private val tvFileName: TextView = itemView.findViewById(R.id.tv_version_file_name)
        private val tvChangelog: TextView = itemView.findViewById(R.id.tv_version_changelog)
        private val tvMeta: TextView = itemView.findViewById(R.id.tv_version_meta)
        private val btnDownload: ImageButton = itemView.findViewById(R.id.btn_version_download)

        fun bind(version: ProjectDocumentVersion) {
            tvVersionPill.text = "v${version.versionNumber}"
            tvFileName.text = version.fileName

            if (!version.changelog.isNullOrBlank()) {
                tvChangelog.text = "Changelog: ${version.changelog}"
                tvChangelog.visibility = View.VISIBLE
            } else {
                tvChangelog.visibility = View.GONE
            }

            val uploaderStr = if (!version.uploaderName.isNullOrBlank()) " • Uploaded by ${version.uploaderName}" else ""
            tvMeta.text = "${version.formattedFileSize}$uploaderStr"

            btnDownload.setOnClickListener { onDownloadClick(version) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ProjectDocumentVersion>() {
        override fun areItemsTheSame(oldItem: ProjectDocumentVersion, newItem: ProjectDocumentVersion): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ProjectDocumentVersion, newItem: ProjectDocumentVersion): Boolean =
            oldItem == newItem
    }
}

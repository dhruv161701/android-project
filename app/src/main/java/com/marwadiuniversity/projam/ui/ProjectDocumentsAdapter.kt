package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.ProjectDocument

class ProjectDocumentsAdapter(
    private val onItemClick: (ProjectDocument) -> Unit
) : ListAdapter<ProjectDocument, ProjectDocumentsAdapter.DocumentViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): DocumentViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_project_document, parent, false)
        return DocumentViewHolder(view)
    }

    override fun onBindViewHolder(holder: DocumentViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class DocumentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivTypeIcon: ImageView = itemView.findViewById(R.id.iv_doc_type_icon)
        private val tvTitle: TextView = itemView.findViewById(R.id.tv_doc_title)
        private val tvVersionBadge: TextView = itemView.findViewById(R.id.tv_doc_version_badge)
        private val tvCategory: TextView = itemView.findViewById(R.id.tv_doc_category)
        private val tvMeta: TextView = itemView.findViewById(R.id.tv_doc_meta)

        fun bind(doc: ProjectDocument) {
            tvTitle.text = doc.title
            tvVersionBadge.text = "v${doc.currentVersionNumber}"
            tvCategory.text = doc.categoryEnum.displayName

            val uploaderStr = if (!doc.creatorName.isNullOrBlank()) " • ${doc.creatorName}" else ""
            tvMeta.text = "${doc.fileName} • ${doc.formattedFileSize}$uploaderStr"

            val iconRes = when (doc.fileType.lowercase()) {
                "pdf" -> R.drawable.ic_picture_as_pdf
                "zip", "rar", "7z", "tar", "gz" -> R.drawable.ic_folder
                else -> R.drawable.ic_description
            }
            ivTypeIcon.setImageResource(iconRes)

            itemView.setOnClickListener { onItemClick(doc) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<ProjectDocument>() {
        override fun areItemsTheSame(oldItem: ProjectDocument, newItem: ProjectDocument): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ProjectDocument, newItem: ProjectDocument): Boolean =
            oldItem == newItem
    }
}

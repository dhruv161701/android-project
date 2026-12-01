package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.GithubRepoOption

class GithubRepoOptionsAdapter(
    private val onRepoSelected: (GithubRepoOption) -> Unit
) : ListAdapter<GithubRepoOption, GithubRepoOptionsAdapter.RepoOptionViewHolder>(DiffCallback) {

    private var selectedOptionId: Long? = null

    fun setSelectedId(id: Long?) {
        selectedOptionId = id
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RepoOptionViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_github_repo_option, parent, false)
        return RepoOptionViewHolder(view)
    }

    override fun onBindViewHolder(holder: RepoOptionViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class RepoOptionViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvRepoName: TextView = itemView.findViewById(R.id.tv_repo_option_name)
        private val tvRepoVisibility: TextView = itemView.findViewById(R.id.tv_repo_option_visibility)
        private val tvRepoDesc: TextView = itemView.findViewById(R.id.tv_repo_option_desc)

        fun bind(item: GithubRepoOption) {
            tvRepoName.text = item.fullName.ifEmpty { item.name }
            tvRepoVisibility.text = if (item.isPrivate) "Private" else "Public"
            tvRepoDesc.text = item.description ?: "No description provided"

            val isSelected = (selectedOptionId == item.id)
            itemView.alpha = if (isSelected) 1.0f else 0.85f

            itemView.setOnClickListener {
                selectedOptionId = item.id
                notifyDataSetChanged()
                onRepoSelected(item)
            }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<GithubRepoOption>() {
        override fun areItemsTheSame(oldItem: GithubRepoOption, newItem: GithubRepoOption): Boolean {
            return oldItem.id == newItem.id
        }

        override fun areContentsTheSame(oldItem: GithubRepoOption, newItem: GithubRepoOption): Boolean {
            return oldItem == newItem
        }
    }
}

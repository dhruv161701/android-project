package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.GithubCommitItem

class GithubCommitsAdapter(
    private val onCommitClick: (GithubCommitItem) -> Unit = {}
) : ListAdapter<GithubCommitItem, GithubCommitsAdapter.CommitViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CommitViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_github_commit, parent, false)
        return CommitViewHolder(view)
    }

    override fun onBindViewHolder(holder: CommitViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class CommitViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvCommitSha: TextView = itemView.findViewById(R.id.tv_commit_sha)
        private val tvCommitTime: TextView = itemView.findViewById(R.id.tv_commit_time)
        private val tvCommitMessage: TextView = itemView.findViewById(R.id.tv_commit_message)
        private val tvCommitAuthor: TextView = itemView.findViewById(R.id.tv_commit_author)

        fun bind(item: GithubCommitItem) {
            tvCommitSha.text = item.shortSha
            tvCommitTime.text = item.authorDate
            tvCommitMessage.text = item.message
            tvCommitAuthor.text = "Author: ${item.authorName}"

            itemView.setOnClickListener { onCommitClick(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<GithubCommitItem>() {
        override fun areItemsTheSame(oldItem: GithubCommitItem, newItem: GithubCommitItem): Boolean {
            return oldItem.sha == newItem.sha
        }

        override fun areContentsTheSame(oldItem: GithubCommitItem, newItem: GithubCommitItem): Boolean {
            return oldItem == newItem
        }
    }
}

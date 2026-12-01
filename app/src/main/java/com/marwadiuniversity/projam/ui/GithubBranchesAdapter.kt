package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.GithubBranchItem

class GithubBranchesAdapter(
    private val onBranchClick: (GithubBranchItem) -> Unit = {}
) : ListAdapter<GithubBranchItem, GithubBranchesAdapter.BranchViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): BranchViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_github_branch, parent, false)
        return BranchViewHolder(view)
    }

    override fun onBindViewHolder(holder: BranchViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class BranchViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvBranchName: TextView = itemView.findViewById(R.id.tv_branch_name)
        private val tvDefaultBadge: TextView = itemView.findViewById(R.id.tv_default_badge)

        fun bind(item: GithubBranchItem) {
            tvBranchName.text = item.name
            tvDefaultBadge.visibility = if (item.isDefault) View.VISIBLE else View.GONE

            itemView.setOnClickListener { onBranchClick(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<GithubBranchItem>() {
        override fun areItemsTheSame(oldItem: GithubBranchItem, newItem: GithubBranchItem): Boolean {
            return oldItem.name == newItem.name
        }

        override fun areContentsTheSame(oldItem: GithubBranchItem, newItem: GithubBranchItem): Boolean {
            return oldItem == newItem
        }
    }
}

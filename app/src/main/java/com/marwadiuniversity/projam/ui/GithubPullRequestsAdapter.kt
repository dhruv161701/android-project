package com.marwadiuniversity.projam.ui

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.GithubPullRequestItem

class GithubPullRequestsAdapter(
    private val onPrClick: (GithubPullRequestItem) -> Unit = {}
) : ListAdapter<GithubPullRequestItem, GithubPullRequestsAdapter.PrViewHolder>(DiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PrViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_github_pull_request, parent, false)
        return PrViewHolder(view)
    }

    override fun onBindViewHolder(holder: PrViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class PrViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvPrNumber: TextView = itemView.findViewById(R.id.tv_pr_number)
        private val tvPrStateBadge: TextView = itemView.findViewById(R.id.tv_pr_state_badge)
        private val tvPrTitle: TextView = itemView.findViewById(R.id.tv_pr_title)
        private val tvPrMeta: TextView = itemView.findViewById(R.id.tv_pr_meta)

        fun bind(item: GithubPullRequestItem) {
            tvPrNumber.text = "#${item.number}"
            tvPrTitle.text = item.title

            when (item.state.lowercase()) {
                "open" -> {
                    tvPrStateBadge.text = "OPEN"
                    tvPrStateBadge.setBackgroundResource(R.drawable.bg_status_badge_pr_open)
                    tvPrStateBadge.setTextColor(Color.parseColor("#2E7D32"))
                    tvPrMeta.text = "Opened by ${item.authorName} • ${item.createdAt}"
                }
                "merged" -> {
                    tvPrStateBadge.text = "MERGED"
                    tvPrStateBadge.setBackgroundResource(R.drawable.bg_status_badge_pr_merged)
                    tvPrStateBadge.setTextColor(Color.parseColor("#6A1B9A"))
                    tvPrMeta.text = "Merged by ${item.authorName} • ${item.mergedAt ?: item.createdAt}"
                }
                else -> {
                    tvPrStateBadge.text = "CLOSED"
                    tvPrStateBadge.setBackgroundResource(R.drawable.bg_status_badge_pr_closed)
                    tvPrStateBadge.setTextColor(Color.parseColor("#C62828"))
                    tvPrMeta.text = "Closed by ${item.authorName} • ${item.createdAt}"
                }
            }

            itemView.setOnClickListener { onPrClick(item) }
        }
    }

    companion object DiffCallback : DiffUtil.ItemCallback<GithubPullRequestItem>() {
        override fun areItemsTheSame(oldItem: GithubPullRequestItem, newItem: GithubPullRequestItem): Boolean {
            return oldItem.number == newItem.number
        }

        override fun areContentsTheSame(oldItem: GithubPullRequestItem, newItem: GithubPullRequestItem): Boolean {
            return oldItem == newItem
        }
    }
}

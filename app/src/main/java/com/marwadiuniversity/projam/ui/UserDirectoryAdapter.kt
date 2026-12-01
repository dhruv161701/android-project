package com.marwadiuniversity.projam.ui

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.model.UserDirectoryItem

class UserDirectoryAdapter(
    private var items: List<UserDirectoryItem> = emptyList(),
    var onUserClick: ((UserDirectoryItem) -> Unit)? = null
) : RecyclerView.Adapter<UserDirectoryAdapter.ViewHolder>() {

    fun updateList(newItems: List<UserDirectoryItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(
            R.layout.item_user_directory_card,
            parent,
            false
        )
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val ivAvatar: ImageView = itemView.findViewById(R.id.iv_user_avatar)
        private val tvName: TextView = itemView.findViewById(R.id.tv_user_name)
        private val tvEmail: TextView = itemView.findViewById(R.id.tv_user_email)
        private val tvRoleBadge: TextView = itemView.findViewById(R.id.tv_user_role_badge)
        private val tvDepartment: TextView = itemView.findViewById(R.id.tv_user_department_badge)
        private val tvTeamBadge: TextView = itemView.findViewById(R.id.tv_user_team_badge)
        private val tvStatus: TextView = itemView.findViewById(R.id.tv_user_status_badge)

        fun bind(user: UserDirectoryItem) {
            tvName.text = user.name
            tvEmail.text = user.email
            tvRoleBadge.text = user.roleDisplayName
            tvDepartment.text = user.department

            when (user.role.lowercase()) {
                "student" -> {
                    ivAvatar.setImageResource(R.drawable.ic_role_student)
                    tvRoleBadge.setTextColor(0xFFC77720.toInt())
                }
                "faculty", "guide_faculty" -> {
                    ivAvatar.setImageResource(R.drawable.ic_role_guide)
                    tvRoleBadge.setTextColor(0xFF3F5F45.toInt())
                }
                "hod" -> {
                    ivAvatar.setImageResource(R.drawable.ic_role_hod)
                    tvRoleBadge.setTextColor(0xFFB85C38.toInt())
                }
                else -> {
                    ivAvatar.setImageResource(R.drawable.ic_team)
                    tvRoleBadge.setTextColor(0xFF171717.toInt())
                }
            }

            if (!user.activeTeamName.isNullOrBlank()) {
                tvTeamBadge.visibility = View.VISIBLE
                tvTeamBadge.text = "Team: ${user.activeTeamName}"
            } else {
                tvTeamBadge.visibility = View.GONE
            }

            tvStatus.text = if (user.isProfileConfirmed) "Active" else "Pending Setup"

            itemView.setOnClickListener {
                onUserClick?.invoke(user)
            }
        }
    }
}

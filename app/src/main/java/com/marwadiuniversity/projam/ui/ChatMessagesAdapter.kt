package com.marwadiuniversity.projam.ui

import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil.load
import coil.transform.CircleCropTransformation
import com.marwadiuniversity.projam.R
import com.marwadiuniversity.projam.databinding.ItemChatDateHeaderBinding
import com.marwadiuniversity.projam.databinding.ItemChatMessageMeBinding
import com.marwadiuniversity.projam.databinding.ItemChatMessageOtherBinding
import com.marwadiuniversity.projam.model.ChatMessage
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

sealed class ChatListItem {
    data class DateHeader(val title: String) : ChatListItem()
    data class MessageItem(val message: ChatMessage) : ChatListItem()
}

class ChatMessagesAdapter(
    private val onDeleteClicked: (ChatMessage) -> Unit
) : ListAdapter<ChatListItem, RecyclerView.ViewHolder>(ChatDiffCallback()) {

    override fun getItemViewType(position: Int): Int {
        return when (val item = getItem(position)) {
            is ChatListItem.DateHeader -> VIEW_TYPE_DATE
            is ChatListItem.MessageItem -> if (item.message.isMine) VIEW_TYPE_ME else VIEW_TYPE_OTHER
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            VIEW_TYPE_DATE -> {
                val binding = ItemChatDateHeaderBinding.inflate(inflater, parent, false)
                DateHeaderViewHolder(binding)
            }
            VIEW_TYPE_ME -> {
                val binding = ItemChatMessageMeBinding.inflate(inflater, parent, false)
                MessageMeViewHolder(binding, onDeleteClicked)
            }
            VIEW_TYPE_OTHER -> {
                val binding = ItemChatMessageOtherBinding.inflate(inflater, parent, false)
                MessageOtherViewHolder(binding)
            }
            else -> throw IllegalArgumentException("Unknown viewType: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is ChatListItem.DateHeader -> (holder as DateHeaderViewHolder).bind(item)
            is ChatListItem.MessageItem -> {
                if (holder is MessageMeViewHolder) {
                    holder.bind(item.message)
                } else if (holder is MessageOtherViewHolder) {
                    holder.bind(item.message)
                }
            }
        }
    }

    class DateHeaderViewHolder(
        private val binding: ItemChatDateHeaderBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: ChatListItem.DateHeader) {
            binding.tvDateHeader.text = item.title
        }
    }

    class MessageMeViewHolder(
        private val binding: ItemChatMessageMeBinding,
        private val onDeleteClicked: (ChatMessage) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(message: ChatMessage) {
            if (message.isDeleted) {
                binding.tvMessageTextMe.text = "This message was deleted"
                binding.tvMessageTextMe.setTypeface(null, Typeface.ITALIC)
                binding.btnDeleteMe.isVisible = false
            } else {
                binding.tvMessageTextMe.text = message.messageText
                binding.tvMessageTextMe.setTypeface(null, Typeface.NORMAL)
                binding.btnDeleteMe.isVisible = true
                binding.btnDeleteMe.setOnClickListener {
                    onDeleteClicked(message)
                }
            }
            binding.tvTimestampMe.text = formatTimestamp(message.createdAt)
        }
    }

    class MessageOtherViewHolder(
        private val binding: ItemChatMessageOtherBinding
    ) : RecyclerView.ViewHolder(binding.root) {
        fun bind(message: ChatMessage) {
            binding.tvSenderNameOther.text = message.senderName
            if (message.isDeleted) {
                binding.tvMessageTextOther.text = "This message was deleted"
                binding.tvMessageTextOther.setTypeface(null, Typeface.ITALIC)
            } else {
                binding.tvMessageTextOther.text = message.messageText
                binding.tvMessageTextOther.setTypeface(null, Typeface.NORMAL)
            }
            binding.tvTimestampOther.text = formatTimestamp(message.createdAt)

            if (!message.senderAvatarUrl.isNullOrBlank()) {
                binding.ivSenderAvatar.load(message.senderAvatarUrl) {
                    crossfade(true)
                    placeholder(R.drawable.ic_user_avatar_placeholder)
                    error(R.drawable.ic_user_avatar_placeholder)
                    transformations(CircleCropTransformation())
                }
            } else {
                binding.ivSenderAvatar.setImageResource(R.drawable.ic_user_avatar_placeholder)
            }
        }
    }

    companion object {
        private const val VIEW_TYPE_DATE = 0
        private const val VIEW_TYPE_ME = 1
        private const val VIEW_TYPE_OTHER = 2

        fun buildDisplayList(messages: List<ChatMessage>): List<ChatListItem> {
            val result = mutableListOf<ChatListItem>()
            var lastDateDay: String? = null

            for (msg in messages) {
                val dayKey = getDayKey(msg.createdAt)
                if (dayKey != null && dayKey != lastDateDay) {
                    result.add(ChatListItem.DateHeader(formatDateHeader(msg.createdAt)))
                    lastDateDay = dayKey
                }
                result.add(ChatListItem.MessageItem(msg))
            }
            return result
        }

        private fun parseDate(isoString: String): Date? {
            if (isoString.isBlank()) return null
            val formats = arrayOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSSSSSXXX",
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
                "yyyy-MM-dd'T'HH:mm:ssXXX",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd'T'HH:mm:ss"
            )
            for (format in formats) {
                try {
                    val sdf = SimpleDateFormat(format, Locale.US)
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                    return sdf.parse(isoString)
                } catch (_: Exception) { }
            }
            return null
        }

        private fun getDayKey(isoString: String): String? {
            val date = parseDate(isoString) ?: return null
            val cal = Calendar.getInstance()
            cal.time = date
            return "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        }

        private fun formatDateHeader(isoString: String): String {
            val date = parseDate(isoString) ?: return "Recent"
            val msgCal = Calendar.getInstance().apply { time = date }
            val nowCal = Calendar.getInstance()

            val isSameYear = msgCal.get(Calendar.YEAR) == nowCal.get(Calendar.YEAR)
            val isToday = isSameYear && msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)
            val isYesterday = isSameYear && msgCal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR) - 1

            return when {
                isToday -> "Today"
                isYesterday -> "Yesterday"
                else -> {
                    val fmt = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
                    fmt.format(date)
                }
            }
        }

        private fun formatTimestamp(isoString: String): String {
            val date = parseDate(isoString) ?: return ""
            val fmt = SimpleDateFormat("h:mm a", Locale.getDefault())
            return fmt.format(date)
        }
    }
}

class ChatDiffCallback : DiffUtil.ItemCallback<ChatListItem>() {
    override fun areItemsTheSame(oldItem: ChatListItem, newItem: ChatListItem): Boolean {
        return when {
            oldItem is ChatListItem.DateHeader && newItem is ChatListItem.DateHeader ->
                oldItem.title == newItem.title
            oldItem is ChatListItem.MessageItem && newItem is ChatListItem.MessageItem ->
                oldItem.message.id == newItem.message.id
            else -> false
        }
    }

    override fun areContentsTheSame(oldItem: ChatListItem, newItem: ChatListItem): Boolean {
        return oldItem == newItem
    }
}

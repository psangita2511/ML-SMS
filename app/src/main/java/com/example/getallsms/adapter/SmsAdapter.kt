package com.example.getallsms.adapter

import android.graphics.Color
import android.graphics.Typeface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.getallsms.databinding.ItemSmsBinding
import com.example.getallsms.model.SmsCategory
import com.example.getallsms.model.SmsModel

class SmsAdapter(
    private val onItemClick: (SmsModel) -> Unit
) : ListAdapter<SmsModel, SmsAdapter.SmsViewHolder>(SmsDiffCallback()) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SmsViewHolder {
        val binding = ItemSmsBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return SmsViewHolder(binding)
    }

    override fun onBindViewHolder(holder: SmsViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class SmsViewHolder(private val binding: ItemSmsBinding) :
        RecyclerView.ViewHolder(binding.root) {

        fun bind(sms: SmsModel) {
            // ── Sender + time ──────────────────────────────────────
            binding.tvSender.text  = sms.address
            binding.tvPreview.text = sms.body.take(120)
            binding.tvTime.text    = sms.getShortTime()

            // ── Type label (INBOX / SENT / DRAFT) ──────────────────
            binding.tvType.text = sms.getTypeLabel()
            val typeColor = when (sms.type) {
                SmsModel.TYPE_INBOX  -> Color.parseColor("#2196F3")
                SmsModel.TYPE_SENT   -> Color.parseColor("#4CAF50")
                SmsModel.TYPE_DRAFT  -> Color.parseColor("#FF9800")
                else                 -> Color.parseColor("#9E9E9E")
            }
            binding.tvType.setTextColor(typeColor)

            // ── ML Category badge ─────────────────────────────────
            bindCategoryBadge(binding.tvCategory, sms.category)

            // ── Unread indicator ──────────────────────────────────
            binding.unreadDot.visibility =
                if (!sms.isRead && sms.type == SmsModel.TYPE_INBOX) View.VISIBLE else View.GONE

            // ── Bold sender if unread ─────────────────────────────
            setTextBold(binding.tvSender, !sms.isRead)
            binding.tvPreview.alpha = if (!sms.isRead) 1.0f else 0.7f

            // ── Avatar: emoji for number senders, letter for names ──
            binding.tvAvatar.text =
                if (sms.address.firstOrNull()?.let { it.isDigit() || it == '+' } == true)
                    sms.category.emoji
                else
                    sms.getAvatarChar()

            binding.root.setOnClickListener { onItemClick(sms) }
        }

        // Apply category-specific colors to the badge TextView
        private fun bindCategoryBadge(tv: TextView, category: SmsCategory) {
            tv.text = "${category.emoji} ${category.label}"
            val textColor = Color.parseColor(category.colorHex)
            val bgColor   = Color.parseColor(category.bgColorHex)
            tv.setTextColor(textColor)
            // Tint background drawable with category bg color
            tv.background?.mutate()?.setTint(bgColor)
        }

        private fun setTextBold(tv: TextView, bold: Boolean) {
            tv.setTypeface(null, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
    }

    class SmsDiffCallback : DiffUtil.ItemCallback<SmsModel>() {
        override fun areItemsTheSame(old: SmsModel, new: SmsModel) = old.id == new.id
        override fun areContentsTheSame(old: SmsModel, new: SmsModel) = old == new
    }
}

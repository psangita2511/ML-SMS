package com.example.getallsms.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.getallsms.R
import com.example.getallsms.databinding.ActivitySmsDetailBinding
import com.example.getallsms.model.SmsCategory

class SmsDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySmsDetailBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySmsDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        val address      = intent.getStringExtra("sms_address")  ?: "Unknown"
        val body         = intent.getStringExtra("sms_body")     ?: ""
        val date         = intent.getStringExtra("sms_date")     ?: ""
        val type         = intent.getStringExtra("sms_type")     ?: "INBOX"
        val categoryName = intent.getStringExtra("sms_category") ?: "PERSONAL"

        // Parse category
        val category = try {
            SmsCategory.valueOf(categoryName)
        } catch (e: Exception) {
            SmsCategory.PERSONAL
        }

        // ── Avatar ──────────────────────────────────────────────
        binding.tvDetailAvatar.text =
            if (address.firstOrNull()?.let { it.isDigit() || it == '+' } == true)
                category.emoji
            else
                address.firstOrNull()?.uppercase() ?: "?"

        // ── Sender ──────────────────────────────────────────────
        binding.tvDetailSender.text = address

        // ── Type label ──────────────────────────────────────────
        binding.tvDetailType.text = type
        val typeColor = when (type) {
            "INBOX"  -> Color.parseColor("#2196F3")
            "SENT"   -> Color.parseColor("#4CAF50")
            "DRAFT"  -> Color.parseColor("#FF9800")
            else     -> Color.parseColor("#9E9E9E")
        }
        binding.tvDetailType.setTextColor(typeColor)

        // ── Category badge ───────────────────────────────────────
        binding.tvDetailCategory.text = "${category.emoji} ${category.label}"
        binding.tvDetailCategory.setTextColor(Color.parseColor(category.colorHex))
        binding.tvDetailCategory.background?.mutate()
            ?.setTint(Color.parseColor(category.bgColorHex))

        // ── Date ─────────────────────────────────────────────────
        binding.tvDetailDate.text = date

        // ── Body ─────────────────────────────────────────────────
        binding.tvDetailBody.text = body

        // ── Copy button ──────────────────────────────────────────
        binding.btnCopy.setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("SMS", body))
            Toast.makeText(this, getString(R.string.msg_copied), Toast.LENGTH_SHORT).show()
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        onBackPressedDispatcher.onBackPressed()
        return true
    }
}

package com.example.getallsms.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.getallsms.R
import com.example.getallsms.adapter.SmsAdapter
import com.example.getallsms.databinding.ActivityMainBinding
import com.example.getallsms.model.SmsCategory
import com.example.getallsms.viewmodel.SmsViewModel

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: SmsViewModel by viewModels()
    private lateinit var smsAdapter: SmsAdapter

    // ── Permission launcher ───────────────────────────────────────
    private val smsPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            showSmsList()
            viewModel.loadAllSms()
        } else {
            showPermissionDenied()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupRecyclerView()
        setupTypeChips()
        setupCategoryChips()
        setupSearch()
        observeViewModel()
        checkAndRequestSmsPermission()
    }

    // ── RecyclerView setup ────────────────────────────────────────
    private fun setupRecyclerView() {
        smsAdapter = SmsAdapter { sms ->
            val intent = Intent(this, SmsDetailActivity::class.java).apply {
                putExtra("sms_id",       sms.id)
                putExtra("sms_address",  sms.address)
                putExtra("sms_body",     sms.body)
                putExtra("sms_date",     sms.getFormattedDate())
                putExtra("sms_type",     sms.getTypeLabel())
                putExtra("sms_category", sms.category.name)   // pass category name
            }
            startActivity(intent)
        }
        binding.recyclerView.apply {
            adapter        = smsAdapter
            layoutManager  = LinearLayoutManager(this@MainActivity)
            setHasFixedSize(true)
        }
    }

    // ── Type chips: All / Inbox / Sent / Draft ────────────────────
    private fun setupTypeChips() {
        val typeChips = listOf(
            binding.chipAll   to SmsViewModel.FilterType.ALL,
            binding.chipInbox to SmsViewModel.FilterType.INBOX,
            binding.chipSent  to SmsViewModel.FilterType.SENT,
            binding.chipDraft to SmsViewModel.FilterType.DRAFT
        )
        typeChips.forEach { (chip, filter) ->
            chip.setOnClickListener {
                typeChips.forEach { (c, _) -> setChipUnselected(c) }
                setChipSelected(chip)
                viewModel.setTypeFilter(filter)
            }
        }
    }

    // ── Category chips: All / OTP / Promo / Govt / Finance / Personal ──
    private fun setupCategoryChips() {
        val catChips = listOf(
            binding.chipCatAll     to null,
            binding.chipCatOtp     to SmsCategory.OTP,
            binding.chipCatPromo   to SmsCategory.PROMOTIONAL,
            binding.chipCatGov     to SmsCategory.GOVERNMENT,
            binding.chipCatFinance to SmsCategory.FINANCE,
            binding.chipCatPersonal to SmsCategory.PERSONAL
        )
        catChips.forEach { (chip, category) ->
            chip.setOnClickListener {
                // Deselect all category chips
                catChips.forEach { (c, _) -> setCatChipUnselected(c) }
                // Select clicked
                setCatChipSelected(chip)
                // Apply filter
                viewModel.setCategoryFilter(category)
            }
        }
    }

    // ── Search ────────────────────────────────────────────────────
    private fun setupSearch() {
        binding.etSearch.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                viewModel.search(s?.toString() ?: "")
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
        })
    }

    // ── Observe LiveData ──────────────────────────────────────────
    private fun observeViewModel() {

        // SMS list updated
        viewModel.smsList.observe(this) { list ->
            smsAdapter.submitList(list)
            binding.tvTotalCount.text = getString(R.string.total_sms, list.size)
            binding.tvEmpty.visibility =
                if (list.isEmpty() && binding.layoutPermission.visibility == View.GONE)
                    View.VISIBLE else View.GONE
            binding.recyclerView.visibility =
                if (list.isNotEmpty()) View.VISIBLE else View.GONE
        }

        // Loading state
        viewModel.isLoading.observe(this) { loading ->
            binding.layoutLoading.visibility = if (loading) View.VISIBLE else View.GONE
        }

        // Error
        viewModel.errorMessage.observe(this) { msg ->
            msg?.let { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        }

        // Category counts → update badge numbers
        viewModel.categoryCounts.observe(this) { counts ->
            updateCategoryBadge(binding.badgeOtp,      counts[SmsCategory.OTP]          ?: 0)
            updateCategoryBadge(binding.badgePromo,    counts[SmsCategory.PROMOTIONAL]   ?: 0)
            updateCategoryBadge(binding.badgeGov,      counts[SmsCategory.GOVERNMENT]    ?: 0)
            updateCategoryBadge(binding.badgeFinance,  counts[SmsCategory.FINANCE]       ?: 0)
            updateCategoryBadge(binding.badgePersonal, counts[SmsCategory.PERSONAL]      ?: 0)
        }
    }

    // ── Badge helper ──────────────────────────────────────────────
    private fun updateCategoryBadge(badge: TextView, count: Int) {
        if (count > 0) {
            badge.visibility = View.VISIBLE
            badge.text       = if (count > 99) "99+" else count.toString()
        } else {
            badge.visibility = View.GONE
        }
    }

    // ── Type chip style helpers ───────────────────────────────────
    private fun setChipSelected(chip: TextView) {
        chip.setBackgroundResource(R.drawable.bg_chip_selected)
        chip.setTextColor(ContextCompat.getColor(this, R.color.white))
        chip.setTypeface(null, android.graphics.Typeface.BOLD)
    }

    private fun setChipUnselected(chip: TextView) {
        chip.setBackgroundResource(R.drawable.bg_chip)
        chip.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
        chip.setTypeface(null, android.graphics.Typeface.NORMAL)
    }

    // ── Category chip style helpers ───────────────────────────────
    private fun setCatChipSelected(layout: LinearLayout) {
        layout.setBackgroundResource(R.drawable.bg_chip_selected)
        // Make text white in selected state
        (0 until layout.childCount).forEach { i ->
            val child = layout.getChildAt(i)
            if (child is TextView) child.setTextColor(
                ContextCompat.getColor(this, R.color.white)
            )
        }
    }

    private fun setCatChipUnselected(layout: LinearLayout) {
        layout.setBackgroundResource(R.drawable.bg_chip)
        (0 until layout.childCount).forEach { i ->
            val child = layout.getChildAt(i)
            if (child is TextView) child.setTextColor(
                ContextCompat.getColor(this, R.color.text_primary)
            )
        }
    }

    // ── Permission handling ───────────────────────────────────────
    private fun checkAndRequestSmsPermission() {
        when {
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_SMS
            ) == PackageManager.PERMISSION_GRANTED -> {
                showSmsList()
                viewModel.loadAllSms()
            }
            shouldShowRequestPermissionRationale(Manifest.permission.READ_SMS) -> {
                showPermissionUI()
            }
            else -> {
                smsPermissionLauncher.launch(Manifest.permission.READ_SMS)
            }
        }
    }

    private fun showSmsList() {
        binding.layoutPermission.visibility = View.GONE
    }

    private fun showPermissionUI() {
        binding.layoutPermission.visibility = View.VISIBLE
        binding.recyclerView.visibility     = View.GONE
        binding.layoutLoading.visibility    = View.GONE

        binding.btnGrantPermission.setOnClickListener {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
            }
            startActivity(intent)
        }
    }

    private fun showPermissionDenied() {
        showPermissionUI()
        Toast.makeText(this, getString(R.string.perm_denied_msg), Toast.LENGTH_LONG).show()
    }

    override fun onResume() {
        super.onResume()
        if (ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_SMS
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            showSmsList()
            if (viewModel.smsList.value == null) viewModel.loadAllSms()
        }
    }
}

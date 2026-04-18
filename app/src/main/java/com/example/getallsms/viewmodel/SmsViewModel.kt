package com.example.getallsms.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import com.example.getallsms.data.SmsRepository
import com.example.getallsms.model.SmsCategory
import com.example.getallsms.model.SmsModel
import kotlinx.coroutines.launch

class SmsViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = SmsRepository(application)

    private val _smsList      = MutableLiveData<List<SmsModel>>()
    val smsList: LiveData<List<SmsModel>> = _smsList

    private val _isLoading    = MutableLiveData<Boolean>()
    val isLoading: LiveData<Boolean> = _isLoading

    private val _errorMessage = MutableLiveData<String?>()
    val errorMessage: LiveData<String?> = _errorMessage

    // Category counts for badge display
    private val _categoryCounts = MutableLiveData<Map<SmsCategory, Int>>()
    val categoryCounts: LiveData<Map<SmsCategory, Int>> = _categoryCounts

    private var fullSmsList        : List<SmsModel> = emptyList()
    private var currentTypeFilter  : FilterType     = FilterType.ALL
    private var currentCatFilter   : SmsCategory?   = null   // null = show all categories
    private var currentSearchQuery : String         = ""

    // ── Inbox / Sent / Draft filter ───────────────────────────────
    enum class FilterType { ALL, INBOX, SENT, DRAFT }

    // ── Load all SMS and classify ─────────────────────────────────
    fun loadAllSms() {
        viewModelScope.launch {
            _isLoading.value = true
            try {
                fullSmsList = repository.getAllSms()
                updateCategoryCounts()
                applyAllFilters()
            } catch (e: Exception) {
                _errorMessage.value = "Failed to load SMS: ${e.message}"
            } finally {
                _isLoading.value = false
            }
        }
    }

    // ── Type filter (ALL / INBOX / SENT / DRAFT) ──────────────────
    fun setTypeFilter(filter: FilterType) {
        currentTypeFilter = filter
        applyAllFilters()
    }

    // ── Category filter (OTP / PROMO / GOV / FINANCE / PERSONAL / null=ALL) ──
    fun setCategoryFilter(category: SmsCategory?) {
        currentCatFilter = category
        applyAllFilters()
    }

    // ── Search ────────────────────────────────────────────────────
    fun search(query: String) {
        currentSearchQuery = query
        applyAllFilters()
    }

    // ── Apply all active filters ──────────────────────────────────
    private fun applyAllFilters() {
        var result = fullSmsList

        // 1. Type filter
        result = when (currentTypeFilter) {
            FilterType.ALL    -> result
            FilterType.INBOX  -> result.filter { it.type == SmsModel.TYPE_INBOX }
            FilterType.SENT   -> result.filter { it.type == SmsModel.TYPE_SENT }
            FilterType.DRAFT  -> result.filter { it.type == SmsModel.TYPE_DRAFT }
        }

        // 2. Category filter
        currentCatFilter?.let { cat ->
            result = result.filter { it.category == cat }
        }

        // 3. Search query
        if (currentSearchQuery.isNotBlank()) {
            val q = currentSearchQuery.lowercase()
            result = result.filter {
                it.address.lowercase().contains(q) ||
                it.body.lowercase().contains(q)
            }
        }

        _smsList.value = result
    }

    // ── Update counts per category (for badge numbers) ───────────
    private fun updateCategoryCounts() {
        val counts = SmsCategory.values().associateWith { cat ->
            fullSmsList.count { it.category == cat }
        }
        _categoryCounts.value = counts
    }

    fun getTotalCount(): Int = fullSmsList.size

    override fun onCleared() {
        super.onCleared()
        repository.release()
    }
}

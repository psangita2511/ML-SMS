package com.example.getallsms.data

import android.content.Context
import android.net.Uri
import android.provider.Telephony
import android.util.Log
import com.example.getallsms.ml.SmsClassifier
import com.example.getallsms.model.SmsModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class SmsRepository(private val context: Context) {

    companion object {
        private const val TAG     = "SmsRepository"
        private const val MAX_SMS = 500
    }

    // Classifier is created once — TFLite interpreter reused
    private val classifier = SmsClassifier(context)

    suspend fun getAllSms(): List<SmsModel> = withContext(Dispatchers.IO) {
        val raw = fetchRaw("content://sms/", MAX_SMS)
        // Classify all messages — ML runs on IO thread
        raw.map { sms ->
            sms.copy(category = classifier.classify(sms.body))
        }
    }

    suspend fun getInboxSms(): List<SmsModel> = withContext(Dispatchers.IO) {
        fetchRaw("content://sms/inbox", MAX_SMS).map { sms ->
            sms.copy(category = classifier.classify(sms.body))
        }
    }

    suspend fun getSentSms(): List<SmsModel> = withContext(Dispatchers.IO) {
        fetchRaw("content://sms/sent", MAX_SMS).map { sms ->
            sms.copy(category = classifier.classify(sms.body))
        }
    }

    private fun fetchRaw(uriString: String, limit: Int): List<SmsModel> {
        val list = mutableListOf<SmsModel>()
        try {
            val projection = arrayOf(
                Telephony.Sms._ID,
                Telephony.Sms.ADDRESS,
                Telephony.Sms.BODY,
                Telephony.Sms.DATE,
                Telephony.Sms.TYPE,
                Telephony.Sms.READ,
                Telephony.Sms.THREAD_ID
            )
            context.contentResolver.query(
                Uri.parse(uriString),
                projection,
                null, null,
                "${Telephony.Sms.DATE} DESC"
            )?.use { cursor ->
                Log.d(TAG, "SMS found in $uriString: ${cursor.count}")
                val idIdx     = cursor.getColumnIndexOrThrow(Telephony.Sms._ID)
                val addrIdx   = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx   = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx   = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)
                val typeIdx   = cursor.getColumnIndexOrThrow(Telephony.Sms.TYPE)
                val readIdx   = cursor.getColumnIndexOrThrow(Telephony.Sms.READ)
                val threadIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.THREAD_ID)

                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    list.add(SmsModel(
                        id       = cursor.getLong(idIdx),
                        address  = cursor.getString(addrIdx) ?: "Unknown",
                        body     = cursor.getString(bodyIdx) ?: "",
                        date     = cursor.getLong(dateIdx),
                        type     = cursor.getInt(typeIdx),
                        isRead   = cursor.getInt(readIdx) == 1,
                        threadId = cursor.getLong(threadIdx)
                    ))
                    count++
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error fetching $uriString: ${e.message}")
        }
        return list
    }

    fun release() = classifier.close()
}

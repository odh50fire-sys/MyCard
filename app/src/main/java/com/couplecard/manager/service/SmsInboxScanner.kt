package com.couplecard.manager.service

import android.content.Context
import android.provider.Telephony
import com.couplecard.manager.data.repository.CardRepository

object SmsInboxScanner {

    data class RawSmsItem(
        val address: String,
        val body: String,
        val dateMillis: Long
    )

    /**
     * 스마트폰 문자함에서 최근 N일(기본 370일, 올해 연말정산 & 전월/당월 실적 전체 커버) 금융 SMS 스캔
     */
    fun readRecentSms(context: Context, lookbackDays: Int = 370): List<RawSmsItem> {
        val cutoffMillis = System.currentTimeMillis() - lookbackDays.toLong() * 24L * 3600L * 1000L
        val results = mutableListOf<RawSmsItem>()

        val projection = arrayOf(
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE
        )
        val selection = "${Telephony.Sms.DATE} >= ?"
        val selectionArgs = arrayOf(cutoffMillis.toString())
        val sortOrder = "${Telephony.Sms.DATE} ASC"

        runCatching {
            context.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )?.use { cursor ->
                val addrIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.ADDRESS)
                val bodyIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.BODY)
                val dateIdx = cursor.getColumnIndexOrThrow(Telephony.Sms.DATE)

                while (cursor.moveToNext()) {
                    val address = cursor.getString(addrIdx).orEmpty()
                    val body = cursor.getString(bodyIdx).orEmpty()
                    val date = cursor.getLong(dateIdx)
                    if (body.isNotBlank()) {
                        results.add(RawSmsItem(address = address, body = body, dateMillis = date))
                    }
                }
            }
        }
        return results
    }

    suspend fun scanAndImportToRepository(context: Context, repository: CardRepository, lookbackDays: Int = 370): Int {
        val items = readRecentSms(context, lookbackDays)
        return repository.ingestBatchMessages(
            items.map { Triple(it.body, it.address, it.dateMillis) },
            source = "SMS"
        )
    }
}

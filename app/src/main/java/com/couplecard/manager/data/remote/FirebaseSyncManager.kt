package com.couplecard.manager.data.remote

import android.content.Context
import android.util.Base64
import com.couplecard.manager.data.model.*
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.tasks.await

class FirebaseSyncManager(
    private val context: Context,
    private val gson: Gson = Gson()
) {
    private var firestore: FirebaseFirestore? = null
    private var metaListener: ListenerRegistration? = null
    private var txListener: ListenerRegistration? = null
    private var activeRoomCode: String = ""

    companion object {
        private const val APP_INSTANCE_NAME = "CoupleCardFirebaseInstance"
        private const val SYNC_PREFIX = "COUPLE_SYNC:"

        /**
         * google-services.json, Firebase 웹 SDK 스니펫, 또는 COUPLE_SYNC 공유 코드에서 설정을 자동 추출
         */
        fun parseFlexibleConfigInput(rawInput: String, currentRoomCode: String, currentKakaoKey: String): FirebaseSyncConfig? {
            val trimmed = rawInput.trim()
            if (trimmed.isEmpty()) return null

            // 1. COUPLE_SYNC:... 부부 공유 코드
            if (trimmed.startsWith(SYNC_PREFIX)) {
                return runCatching {
                    val decoded = String(Base64.decode(trimmed.removePrefix(SYNC_PREFIX).trim(), Base64.DEFAULT))
                    Gson().fromJson(decoded, FirebaseSyncConfig::class.java)?.copy(enabled = true)
                }.getOrNull()
            }

            // 2. google-services.json 붙여넣기 지원
            if (trimmed.contains("\"project_info\"") && trimmed.contains("\"client\"")) {
                return runCatching {
                    val root = JsonParser.parseString(trimmed).asJsonObject
                    val projectId = root.getAsJsonObject("project_info").get("project_id").asString
                    val firstClient = root.getAsJsonArray("client").get(0).asJsonObject
                    val appId = firstClient.getAsJsonObject("client_info").get("mobilesdk_app_id").asString
                    val apiKey = firstClient.getAsJsonArray("api_key").get(0).asJsonObject.get("current_key").asString
                    FirebaseSyncConfig(
                        enabled = true,
                        projectId = projectId,
                        apiKey = apiKey,
                        applicationId = appId,
                        coupleRoomCode = currentRoomCode.ifBlank { "dongho-heejung-card" },
                        kakaoRestApiKey = currentKakaoKey
                    )
                }.getOrNull()
            }

            // 3. Firebase Web SDK firebaseConfig 스니펫 또는 일반 JSON 지원
            val projectIdMatch = Regex("projectId\\s*[:=]\\s*[\"']([^\"']+)[\"']").find(trimmed)?.groupValues?.get(1)
            val apiKeyMatch = Regex("apiKey\\s*[:=]\\s*[\"']([^\"']+)[\"']").find(trimmed)?.groupValues?.get(1)
            val appIdMatch = Regex("(appId|applicationId)\\s*[:=]\\s*[\"']([^\"']+)[\"']").find(trimmed)?.groupValues?.get(2)

            if (!projectIdMatch.isNullOrBlank() && !apiKeyMatch.isNullOrBlank()) {
                return FirebaseSyncConfig(
                    enabled = true,
                    projectId = projectIdMatch.trim(),
                    apiKey = apiKeyMatch.trim(),
                    applicationId = appIdMatch?.trim().takeUnless { it.isNullOrBlank() }
                        ?: "1:000000000000:web:couplecardmanager",
                    coupleRoomCode = currentRoomCode.ifBlank { "dongho-heejung-card" },
                    kakaoRestApiKey = currentKakaoKey
                )
            }
            return null
        }

        fun exportCoupleShareCode(config: FirebaseSyncConfig): String {
            val json = Gson().toJson(config.copy(enabled = true))
            val encoded = Base64.encodeToString(json.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            return "$SYNC_PREFIX$encoded"
        }
    }

    fun connect(
        config: FirebaseSyncConfig,
        onMetaChanged: (List<CardProfile>?, List<CustomMessagePattern>?, TaxSettings?) -> Unit,
        onTransactionsChanged: (List<CardTransaction>) -> Unit,
        onSyncStatus: (String) -> Unit
    ): Boolean {
        disconnect()
        if (!config.enabled || config.projectId.isBlank() || config.apiKey.isBlank()) {
            onSyncStatus("오프라인 (로컬 전용 모드)")
            return false
        }

        return try {
            FirebaseApp.getApps(context)
                .firstOrNull { it.name == APP_INSTANCE_NAME }
                ?.delete()

            val options = FirebaseOptions.Builder()
                .setProjectId(config.projectId.trim())
                .setApiKey(config.apiKey.trim())
                .setApplicationId(config.applicationId.trim().ifBlank { "1:000000000000:android:couplecard" })
                .build()

            val app = FirebaseApp.initializeApp(context, options, APP_INSTANCE_NAME)
            val db = FirebaseFirestore.getInstance(app)
            firestore = db
            activeRoomCode = config.coupleRoomCode.trim().ifBlank { "dongho-heejung-card" }

            val roomRef = db.collection("couple_rooms").document(activeRoomCode)

            metaListener = roomRef.collection("meta").document("shared_config")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        onSyncStatus("동기화 오류: ${error.localizedMessage ?: "권한/네트워크 확인"}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null && snapshot.exists()) {
                        val cardsJson = snapshot.getString("cardsJson")
                        val patternsJson = snapshot.getString("patternsJson")
                        val taxJson = snapshot.getString("taxJson")

                        val cards: List<CardProfile>? = cardsJson?.let {
                            runCatching {
                                val t = object : TypeToken<List<CardProfile>>() {}.type
                                gson.fromJson<List<CardProfile>>(it, t)
                            }.getOrNull()
                        }
                        val patterns: List<CustomMessagePattern>? = patternsJson?.let {
                            runCatching {
                                val t = object : TypeToken<List<CustomMessagePattern>>() {}.type
                                gson.fromJson<List<CustomMessagePattern>>(it, t)
                            }.getOrNull()
                        }
                        val tax: TaxSettings? = taxJson?.let {
                            runCatching { gson.fromJson(it, TaxSettings::class.java) }.getOrNull()
                        }
                        onMetaChanged(cards, patterns, tax)
                        onSyncStatus("실시간 부부 연동 중 (${activeRoomCode})")
                    } else {
                        onSyncStatus("연결 완료 · 초기 데이터 업로드 대기 (${activeRoomCode})")
                    }
                }

            txListener = roomRef.collection("transactions")
                .addSnapshotListener { snapshots, error ->
                    if (error != null) return@addSnapshotListener
                    if (snapshots != null) {
                        val list = snapshots.documents.mapNotNull { doc ->
                            val raw = doc.getString("payloadJson") ?: return@mapNotNull null
                            runCatching { gson.fromJson(raw, CardTransaction::class.java) }.getOrNull()
                        }
                        onTransactionsChanged(list)
                    }
                }

            onSyncStatus("실시간 부부 연동 연결됨 (${activeRoomCode})")
            true
        } catch (e: Exception) {
            onSyncStatus("Firebase 초기화 실패: ${e.localizedMessage ?: "설정값 확인"}")
            false
        }
    }

    fun disconnect() {
        metaListener?.remove()
        txListener?.remove()
        metaListener = null
        txListener = null
        firestore = null
    }

    suspend fun pushMetaState(
        cards: List<CardProfile>,
        patterns: List<CustomMessagePattern>,
        taxSettings: TaxSettings
    ) {
        val db = firestore ?: return
        if (activeRoomCode.isBlank()) return
        runCatching {
            val data = mapOf(
                "cardsJson" to gson.toJson(cards),
                "patternsJson" to gson.toJson(patterns),
                "taxJson" to gson.toJson(taxSettings),
                "updatedAt" to System.currentTimeMillis()
            )
            db.collection("couple_rooms")
                .document(activeRoomCode)
                .collection("meta")
                .document("shared_config")
                .set(data, SetOptions.merge())
                .await()
        }
    }

    suspend fun upsertTransactions(transactions: List<CardTransaction>) {
        val db = firestore ?: return
        if (activeRoomCode.isBlank() || transactions.isEmpty()) return
        val col = db.collection("couple_rooms").document(activeRoomCode).collection("transactions")

        // Firestore WriteBatch 최대 500건 제한에 맞춰 400건 단위로 안전 전송
        transactions.chunked(400).forEach { chunk ->
            runCatching {
                val batch = db.batch()
                for (tx in chunk) {
                    val docRef = col.document(tx.id)
                    batch.set(
                        docRef,
                        mapOf(
                            "payloadJson" to gson.toJson(tx),
                            "timestamp" to tx.timestamp,
                            "owner" to tx.owner.name
                        )
                    )
                }
                batch.commit().await()
            }
        }
    }

    suspend fun deleteTransaction(txId: String) {
        val db = firestore ?: return
        if (activeRoomCode.isBlank()) return
        runCatching {
            db.collection("couple_rooms")
                .document(activeRoomCode)
                .collection("transactions")
                .document(txId)
                .delete()
                .await()
        }
    }

    suspend fun deleteTransactionsByIds(txIds: List<String>) {
        val db = firestore ?: return
        if (activeRoomCode.isBlank() || txIds.isEmpty()) return
        val col = db.collection("couple_rooms").document(activeRoomCode).collection("transactions")
        txIds.chunked(400).forEach { chunk ->
            runCatching {
                val batch = db.batch()
                for (id in chunk) {
                    batch.delete(col.document(id))
                }
                batch.commit().await()
            }
        }
    }
}

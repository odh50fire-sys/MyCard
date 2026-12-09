package com.couplecard.manager.data.remote

import com.couplecard.manager.data.model.BenefitCategory
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class ResolvedPlaceInfo(
    val placeName: String,
    val categoryName: String,
    val addressName: String,
    val mappedCategory: BenefitCategory
)

/**
 * 카카오 로컬 키워드 장소 검색 REST API (일 100,000건 무료 쿼터) 보조 도우미.
 * API 키가 입력되어 있을 때만 동네 상호명("범어동 뭉티기" 등)을 실제 업종으로 변환해 카드 혜택과 매칭합니다.
 */
object KakaoPlaceHelper {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    suspend fun searchPlaceCategory(query: String, kakaoRestApiKey: String): List<ResolvedPlaceInfo> =
        withContext(Dispatchers.IO) {
            if (query.isBlank() || kakaoRestApiKey.isBlank()) return@withContext emptyList()

            val url = "https://dapi.kakao.com/v2/local/search/keyword.json"
                .toHttpUrlOrNull()
                ?.newBuilder()
                ?.addQueryParameter("query", query.trim())
                ?.addQueryParameter("size", "5")
                ?.build() ?: return@withContext emptyList()

            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "KakaoAK ${kakaoRestApiKey.trim()}")
                .build()

            runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList()
                    val body = resp.body?.string().orEmpty()
                    val docs = JsonParser.parseString(body).asJsonObject.getAsJsonArray("documents")
                    docs.mapNotNull { elem ->
                        val obj = elem.asJsonObject
                        val name = obj.get("place_name")?.asString.orEmpty()
                        val catCode = obj.get("category_group_code")?.asString.orEmpty()
                        val catName = obj.get("category_name")?.asString.orEmpty()
                        val addr = obj.get("road_address_name")?.asString
                            ?.ifBlank { obj.get("address_name")?.asString.orEmpty() }.orEmpty()

                        val mapped = mapKakaoCategory(catCode, catName, name)
                        ResolvedPlaceInfo(
                            placeName = name,
                            categoryName = catName,
                            addressName = addr,
                            mappedCategory = mapped
                        )
                    }
                }
            }.getOrDefault(emptyList())
        }

    private fun mapKakaoCategory(groupCode: String, categoryName: String, placeName: String): BenefitCategory {
        val combined = "$categoryName $placeName"
        if (combined.contains("코스트코", ignoreCase = true)) return BenefitCategory.COSTCO
        if (combined.contains("백화점") || combined.contains("아울렛")) return BenefitCategory.DEPARTMENT
        return when (groupCode) {
            "OL7" -> BenefitCategory.FUEL
            "PK6" -> BenefitCategory.AUTO
            "MT1" -> BenefitCategory.MART
            "CS2" -> BenefitCategory.CONVENIENCE
            "CE7" -> BenefitCategory.CAFE
            "FD6" -> BenefitCategory.DINING
            "HP8", "PM9", "AC5", "PS3" -> BenefitCategory.MEDICAL_EDU
            "CT1", "AT4" -> BenefitCategory.CULTURE
            "SW8" -> BenefitCategory.TRANSIT
            else -> when {
                combined.contains("세차") || combined.contains("정비") || combined.contains("카센터") -> BenefitCategory.AUTO
                combined.contains("영화") || combined.contains("수영") || combined.contains("미술관") -> BenefitCategory.CULTURE
                else -> BenefitCategory.ALL
            }
        }
    }
}

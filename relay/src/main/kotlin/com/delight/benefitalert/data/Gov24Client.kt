package com.delight.benefitalert.data

import com.delight.benefitalert.model.Program
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 공공데이터포털(api.odcloud.kr)에서 지원사업 목록과 지원조건을 받아 옵니다. 중계 작업만 씁니다.
 *
 * 전체를 받으면 약 25MB(목록 17MB + 지원조건 8MB, 2026-12-14 기준 10,877건), 호출은 22번 안팎입니다.
 * 매일 전체를 받아 어제 목록과 비교하므로, 수정일시가 없는 지원조건의 변경이나 사라진 사업도 놓치지 않습니다.
 */
class Gov24Client(private val serviceKey: String) {

    /**
     * 전체 목록과 지원조건을 받아 앱이 쓰는 목록(개인·가구 대상)으로 바꿉니다.
     * 지원조건을 받지 못하면 나이 조건이 빈 목록이 올라가므로, 하나라도 실패하면 전체를 실패로 봅니다.
     */
    @Throws(IOException::class)
    fun fetchAll(): List<Program> {
        val services = fetchPages("serviceList", emptyMap()) { Gov24Mapper.parseServices(it) }
        if (services.isEmpty()) throw IOException("받아 온 지원사업이 없습니다.")
        val conditions = fetchPages("supportConditions", emptyMap()) { Gov24Mapper.parseConditions(it) }.toMap()
        return Gov24Mapper.assemble(emptyList(), services, conditions)
    }

    private fun <T> fetchPages(
        endpoint: String,
        conditions: Map<String, String>,
        parse: (String) -> Gov24Mapper.Page<T>,
    ): List<T> {
        val all = ArrayList<T>()
        for (page in 1..MAX_PAGES) {
            val body = get(endpoint, page, conditions)
            val parsed = try {
                parse(body)
            } catch (e: Exception) {
                throw IOException("응답을 읽지 못했습니다.", e)
            }
            all.addAll(parsed.items)
            if (parsed.currentCount < PER_PAGE) break
        }
        return all
    }

    /** 잠깐 끊기는 경우가 있어 세 번까지 다시 시도합니다. 인증키가 틀린 것(401)은 다시 해도 소용없어 바로 실패합니다. */
    private fun get(endpoint: String, page: Int, conditions: Map<String, String>): String {
        var last: IOException? = null
        for (attempt in 1..ATTEMPTS) {
            try {
                return getOnce(endpoint, page, conditions)
            } catch (e: Unauthorized) {
                throw e
            } catch (e: IOException) {
                last = e
                if (attempt < ATTEMPTS) Thread.sleep(attempt * 5_000L)
            }
        }
        throw last!!
    }

    private class Unauthorized : IOException("인증키가 올바르지 않습니다. (401)")

    private fun getOnce(endpoint: String, page: Int, conditions: Map<String, String>): String {
        val query = buildString {
            append("page=").append(page)
            append("&perPage=").append(PER_PAGE)
            append("&returnType=JSON")
            for ((name, value) in conditions) {
                append('&').append(enc(name)).append('=').append(enc(value))
            }
            append("&serviceKey=").append(encodedKey())
        }
        val conn = URL("$BASE/$endpoint?$query").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 60_000
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_UNAUTHORIZED) throw Unauthorized()
            if (code != HttpURLConnection.HTTP_OK) {
                throw IOException(
                    when (code) {
                        429 -> "오늘 호출 한도를 넘었습니다. (429)"
                        else -> "서버가 오류를 돌려주었습니다. ($code)"
                    }
                )
            }
            return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    /**
     * 공공데이터포털은 인증키를 두 가지로 줍니다. 이미 URL 인코딩된 것("%"가 들어 있음)은 그대로 쓰고,
     * 아닌 것은 여기서 인코딩합니다.
     */
    private fun encodedKey(): String = if (serviceKey.contains('%')) serviceKey else enc(serviceKey)

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private companion object {
        const val BASE = "https://api.odcloud.kr/api/gov24/v3"

        /** 한 쪽에 1,000건이면 약 1.9MB 입니다. 2,000건까지는 받아 주지만 5,000건은 빈 응답이 옵니다. */
        const val PER_PAGE = 1000

        /** 응답이 끝나지 않는 경우를 막는 안전장치(최대 4만 건). */
        const val MAX_PAGES = 40

        const val ATTEMPTS = 3
    }
}

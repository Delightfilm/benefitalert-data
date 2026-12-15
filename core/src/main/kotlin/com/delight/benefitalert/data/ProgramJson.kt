package com.delight.benefitalert.data

import com.delight.benefitalert.model.Program
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.Writer
import java.time.LocalDate

/**
 * 지원사업 한 건의 JSON 형식. 앱에 내장한 예시 목록(한 줄에 한 건)과 중계 서버의 하루 변경분([RelayFormat])이 씁니다.
 * 기기에 저장하는 전체 목록은 더 빨리 읽히는 [ProgramBinary] 를 씁니다.
 */
object ProgramJson {

    /** 목록 화면에는 요약만, 상세 화면에도 이만큼만 보여 주고 나머지는 공식 페이지로 넘깁니다. */
    const val MAX_SUMMARY = 200
    const val MAX_BODY = 700

    fun toLine(p: Program): String = toJson(p).toString()

    fun toJson(p: Program): JSONObject = JSONObject().apply {
        put("id", p.id)
        put("title", p.title)
        put("summary", p.summary)
        put("category", p.category)
        put("supportType", p.supportType)
        put("org", p.org)
        p.sido?.let { put("sido", it) }
        p.sigungu?.let { put("sigungu", it) }
        p.minAge?.let { put("minAge", it) }
        p.maxAge?.let { put("maxAge", it) }
        if (p.tags.isNotEmpty()) put("tags", JSONArray(p.tags))
        put("target", p.target)
        put("criteria", p.criteria)
        put("content", p.content)
        put("howToApply", p.howToApply)
        put("periodText", p.periodText)
        p.deadline?.let { put("deadline", it.toString()) }
        put("contact", p.contact)
        put("url", p.url)
        if (p.orgType.isNotEmpty()) put("orgType", p.orgType)
        if (p.personTargets.isNotEmpty()) put("personTargets", JSONArray(p.personTargets))
        if (p.householdTargets.isNotEmpty()) put("householdTargets", JSONArray(p.householdTargets))
        if (p.alsoForBusiness) put("alsoForBusiness", true)
        p.registered?.let { put("registered", it.toString()) }
    }

    private fun date(o: JSONObject, key: String): LocalDate? =
        o.optString(key).ifEmpty { null }?.let {
            try {
                LocalDate.parse(it)
            } catch (e: Exception) {
                null
            }
        }

    private fun strings(o: JSONObject, key: String): List<String> =
        o.optJSONArray(key)?.let { arr -> List(arr.length()) { arr.optString(it) } } ?: emptyList()

    fun fromLine(line: String): Program? {
        val o = try {
            JSONObject(line)
        } catch (e: Exception) {
            return null
        }
        return fromJson(o)
    }

    /** id 나 제목이 없으면 null. */
    fun fromJson(o: JSONObject): Program? {
        val id = o.optString("id")
        val title = o.optString("title")
        if (id.isEmpty() || title.isEmpty()) return null
        val tags = strings(o, "tags")
        return Program(
            id = id,
            title = title,
            summary = o.optString("summary"),
            category = o.optString("category"),
            supportType = o.optString("supportType"),
            org = o.optString("org"),
            sido = o.optString("sido").ifEmpty { null },
            sigungu = o.optString("sigungu").ifEmpty { null },
            minAge = if (o.has("minAge")) o.optInt("minAge") else null,
            maxAge = if (o.has("maxAge")) o.optInt("maxAge") else null,
            tags = tags,
            target = o.optString("target"),
            criteria = o.optString("criteria"),
            content = o.optString("content"),
            howToApply = o.optString("howToApply"),
            periodText = o.optString("periodText"),
            deadline = date(o, "deadline"),
            contact = o.optString("contact"),
            url = o.optString("url"),
            orgType = o.optString("orgType"),
            personTargets = strings(o, "personTargets"),
            householdTargets = strings(o, "householdTargets"),
            alsoForBusiness = o.optBoolean("alsoForBusiness", false),
            registered = date(o, "registered"),
        )
    }

    fun write(programs: List<Program>, out: Writer) {
        for (p in programs) {
            out.write(toLine(p))
            out.write("\n")
        }
    }

    /** 빈 줄과 `#` 로 시작하는 줄, 읽지 못한 줄은 건너뜁니다. */
    fun read(reader: BufferedReader): List<Program> {
        val result = ArrayList<Program>()
        reader.forEachLine { raw ->
            val line = raw.trim()
            if (line.isNotEmpty() && !line.startsWith("#")) fromLine(line)?.let(result::add)
        }
        return result
    }

    fun clip(text: String, max: Int): String {
        val t = text.trim()
        return if (t.length <= max) t else t.take(max).trimEnd() + "…"
    }
}

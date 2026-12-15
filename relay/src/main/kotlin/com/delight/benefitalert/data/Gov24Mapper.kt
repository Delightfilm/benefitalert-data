package com.delight.benefitalert.data

import com.delight.benefitalert.model.Deadlines
import com.delight.benefitalert.model.Program
import com.delight.benefitalert.model.Regions
import com.delight.benefitalert.model.Targets
import org.json.JSONObject
import java.time.LocalDate

/**
 * 행정안전부 "대한민국 공공서비스(혜택) 정보" API 의 응답을 [Program] 으로 바꿉니다.
 *
 * 명세: https://www.data.go.kr/data/15113968/openapi.do
 * 필드 이름과 값의 생김새는 2026-12-14 에 받은 실제 응답(10,877건)으로 확인했습니다.
 */
object Gov24Mapper {

    /** 한 쪽 분량의 응답. */
    data class Page<T>(val items: List<T>, val currentCount: Int)

    /**
     * serviceList 한 건. 지역은 목록 전체를 보아야 정할 수 있어서 여기서는 비워 둡니다([assemble] 이 채웁니다).
     *
     * @param forPeople 개인이나 가구가 받는 서비스인지(법인·단체·소상공인 전용이 아닌지)
     * @param modified 수정일시("20261110202941"). 다음에 바뀐 것만 받을 때 기준으로 씁니다.
     */
    data class Service(val program: Program, val forPeople: Boolean, val modified: String)

    /**
     * supportConditions 한 건에서 앱이 쓰는 부분.
     *
     * @param personTargets 겨냥하는 사람 특성. 비어 있으면 가리지 않음.
     * @param householdTargets 겨냥하는 가구 특성. 비어 있으면 가리지 않음.
     * @param tags 화면에 꼬리표로 보여 줄 것(대상이 한두 가지로 좁을 때만)
     */
    data class Condition(
        val minAge: Int?,
        val maxAge: Int?,
        val tags: List<String>,
        val personTargets: List<String> = emptyList(),
        val householdTargets: List<String> = emptyList(),
    )

    /** 겨냥하는 대상이 이보다 많으면 꼬리표로는 보여 주지 않습니다(걸러 내는 데는 그대로 씁니다). */
    private const val MAX_TAGS_PER_GROUP = 2

    /** 개인 사업자 쪽 조건이라 걸러 내는 데는 쓰지 않고 꼬리표로만 보여 줍니다. */
    private const val CODE_STARTUP = "JA1101"

    /** 기관 이름이 "경기도 수원시" 꼴로 오는 유형. 시·군·구 이름을 여기서 배웁니다. */
    private const val TYPE_SIGUNGU = "시군구"

    /** 사용자구분 값 가운데 사람이 받는 것. 나머지는 "소상공인", "법인/시설/단체" 입니다. */
    private val PEOPLE = setOf("개인", "가구")

    fun parseServices(json: String): Page<Service> {
        val root = JSONObject(json)
        val data = root.optJSONArray("data")
        val items = ArrayList<Service>()
        if (data != null) {
            for (i in 0 until data.length()) {
                val o = data.optJSONObject(i) ?: continue
                toService(o)?.let(items::add)
            }
        }
        return Page(items, root.optInt("currentCount", data?.length() ?: 0))
    }

    /** 서비스ID → 지원조건. */
    fun parseConditions(json: String): Page<Pair<String, Condition>> {
        val root = JSONObject(json)
        val data = root.optJSONArray("data")
        val items = ArrayList<Pair<String, Condition>>()
        if (data != null) {
            for (i in 0 until data.length()) {
                val o = data.optJSONObject(i) ?: continue
                val id = text(o, "서비스ID")
                if (id.isEmpty()) continue
                val (min, max) = normalizeAge(intOrNull(o, "JA0110"), intOrNull(o, "JA0111"))
                val person = targetsOf(o, Targets.PERSON, Targets.PERSON_ANYONE)
                val household = targetsOf(o, Targets.HOUSEHOLD, Targets.HOUSEHOLD_ANYONE)
                val tags = person.takeIf { it.size <= MAX_TAGS_PER_GROUP }.orEmpty() +
                    (if (isYes(o, CODE_STARTUP)) listOf("예비창업자") else emptyList()) +
                    household.takeIf { it.size <= MAX_TAGS_PER_GROUP }.orEmpty()
                items.add(id to Condition(min, max, tags, person, household))
            }
        }
        return Page(items, root.optInt("currentCount", data?.length() ?: 0))
    }

    /**
     * 한 묶음에서 이 사업이 겨냥하는 특성들. 가리지 않으면 빈 목록입니다.
     *
     * 실제 응답은 "가리지 않음"을 두 가지로 적습니다. "해당사항 없음" 코드([anyoneCode])에 Y 를 적거나,
     * 묶음의 모든 특성에 Y 를 적습니다(보통은 둘 다). 어느 쪽이든 누구나 대상입니다.
     */
    private fun targetsOf(o: JSONObject, group: List<Pair<String, String>>, anyoneCode: String): List<String> {
        if (isYes(o, anyoneCode)) return emptyList()
        val targets = group.filter { (code, _) -> isYes(o, code) }.map { it.second }
        return if (targets.size == group.size) emptyList() else targets
    }

    private fun toService(o: JSONObject): Service? {
        val id = text(o, "서비스ID")
        val title = text(o, "서비스명")
        if (id.isEmpty() || title.isEmpty()) return null
        // 운영 중인 목록에 시험용 항목이 섞여 있습니다(2026-12 기준 "온라인 신청 시연 테스트(운영)", 요약 "내용요약").
        if (text(o, "서비스목적요약") == "내용요약" || "시연 테스트" in title) return null

        val period = text(o, "신청기한")
        val content = text(o, "지원내용")
        val program = Program(
            id = id,
            title = title,
            summary = ProgramJson.clip(text(o, "서비스목적요약").ifEmpty { content }, ProgramJson.MAX_SUMMARY),
            category = text(o, "서비스분야"),
            supportType = text(o, "지원유형").replace("||", "·"),
            org = text(o, "소관기관명"),
            sido = null,
            sigungu = null,
            minAge = null,
            maxAge = null,
            tags = emptyList(),
            target = ProgramJson.clip(text(o, "지원대상"), ProgramJson.MAX_BODY),
            criteria = ProgramJson.clip(text(o, "선정기준"), ProgramJson.MAX_BODY),
            content = ProgramJson.clip(content, ProgramJson.MAX_BODY),
            howToApply = ProgramJson.clip(text(o, "신청방법").replace("||", ", "), ProgramJson.MAX_BODY),
            periodText = ProgramJson.clip(period, ProgramJson.MAX_SUMMARY),
            deadline = Deadlines.parse(period),
            contact = ProgramJson.clip(text(o, "전화문의"), ProgramJson.MAX_SUMMARY),
            url = text(o, "상세조회URL"),
            orgType = text(o, "소관기관유형"),
        )
        val users = text(o, "사용자구분").split("||").map { it.trim() }.filter { it.isNotEmpty() }
        val forPeople = users.any { it in PEOPLE }
        val withBusiness = program.copy(
            alsoForBusiness = forPeople && users.any { it !in PEOPLE },
            registered = dateOf(text(o, "등록일시")),
        )
        return Service(withBusiness, forPeople, text(o, "수정일시"))
    }

    /** "20201217142613" 의 앞 여덟 자리를 날짜로. 읽지 못하면 null. */
    private fun dateOf(stamp: String): LocalDate? {
        if (stamp.length < 8 || !stamp.take(8).all { it.isDigit() }) return null
        return try {
            LocalDate.of(stamp.substring(0, 4).toInt(), stamp.substring(4, 6).toInt(), stamp.substring(6, 8).toInt())
        } catch (e: java.time.DateTimeException) {
            null
        }
    }

    /**
     * 저장해 둔 목록([base])에 새로 받은 것([changed])을 반영해 완성된 목록을 만듭니다.
     * 처음 받을 때는 [base] 가 비어 있고 [changed] 가 전체입니다.
     *
     * - 개인·가구 대상이 아닌 것은 빼고(전에는 대상이었다가 바뀐 것도 뺍니다),
     * - 새로 받은 것에는 지원조건(나이·대상 특성)을 붙이고,
     * - 지역은 목록 전체에서 배운 시·군·구 이름으로 다시 판별합니다.
     */
    fun assemble(base: List<Program>, changed: List<Service>, conditions: Map<String, Condition>): List<Program> {
        val byId = LinkedHashMap<String, Program>()
        base.forEach { byId[it.id] = it }
        for (s in changed) {
            if (!s.forPeople) {
                byId.remove(s.program.id)
                continue
            }
            val c = conditions[s.program.id]
            byId[s.program.id] = if (c == null) s.program else s.program.copy(
                minAge = c.minAge,
                maxAge = c.maxAge,
                tags = c.tags,
                personTargets = c.personTargets,
                householdTargets = c.householdTargets,
            )
        }

        // 시·군·구 이름은 대상이 아니어서 뺀 사업의 기관에서도 배웁니다.
        val sigunguOrgs = HashSet<String>()
        base.forEach { if (it.orgType == TYPE_SIGUNGU) sigunguOrgs.add(it.org) }
        changed.forEach { if (it.program.orgType == TYPE_SIGUNGU) sigunguOrgs.add(it.program.org) }
        val resolver = Regions.Resolver(sigunguOrgs)

        return byId.values.map { p ->
            val region = resolver.infer(p.orgType, p.org)
            if (region.sido == p.sido && region.sigungu == p.sigungu) p
            else p.copy(sido = region.sido, sigungu = region.sigungu)
        }
    }

    /**
     * 실제 응답은 "제한 없음"을 시작 0, 종료 120(드물게 200)으로 적습니다. 그런 값은 제한이 없는 것(null)으로 바꿉니다.
     * 종료 0 은 "0세"라는 뜻이라 살립니다(시작 0, 종료 0 → 만 0세 이하).
     */
    fun normalizeAge(start: Int?, end: Int?): Pair<Int?, Int?> {
        val min = start?.takeIf { it in 1 until NO_LIMIT_AGE }
        val max = end?.takeIf { it in 0 until NO_LIMIT_AGE }
        // 끝 나이가 시작 나이보다 작으면 믿을 수 없는 값이므로 둘 다 버립니다.
        if (min != null && max != null && max < min) return null to null
        return min to max
    }

    private const val NO_LIMIT_AGE = 120

    private fun text(o: JSONObject, key: String): String {
        if (!o.has(key) || o.isNull(key)) return ""
        return o.optString(key).trim()
    }

    /** 실제 응답에서는 숫자로 오지만, 숫자가 적힌 문자열로 와도 받습니다. */
    private fun intOrNull(o: JSONObject, key: String): Int? {
        if (!o.has(key) || o.isNull(key)) return null
        return when (val v = o.opt(key)) {
            is Number -> v.toInt()
            is String -> v.trim().toIntOrNull()
            else -> null
        }
    }

    private fun isYes(o: JSONObject, key: String): Boolean {
        if (!o.has(key) || o.isNull(key)) return false
        return o.optString(key).trim().equals("Y", ignoreCase = true)
    }
}

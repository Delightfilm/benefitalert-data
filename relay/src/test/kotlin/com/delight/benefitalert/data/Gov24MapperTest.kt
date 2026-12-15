package com.delight.benefitalert.data

import com.delight.benefitalert.model.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringWriter
import java.time.LocalDate

/**
 * `src/test/resources/gov24/` 의 두 파일은 2026-12-14 에 실제 API 에서 받은 응답에서 19건을 그대로 골라 낸 것입니다
 * (serviceList 와, 같은 서비스의 supportConditions). 값은 손대지 않았습니다.
 */
class Gov24MapperTest {

    private fun resource(name: String): String =
        javaClass.getResourceAsStream("/gov24/$name")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }

    private val services = Gov24Mapper.parseServices(resource("services.json"))
    private val conditions = Gov24Mapper.parseConditions(resource("conditions.json"))
    private val programs = Gov24Mapper.assemble(emptyList(), services.items, conditions.items.toMap())

    private fun program(id: String): Program = programs.first { it.id == id }

    @Test
    fun `목록 응답을 읽는다`() {
        assertEquals(19, services.currentCount)
        assertEquals(19, services.items.size)
        assertEquals(19, conditions.items.size)

        val s = services.items.first { it.program.id == "105100000001" }
        assertEquals("20261110202941", s.modified)
        assertTrue(s.forPeople)

        val p = s.program
        assertEquals("근로·자녀장려금", p.title)
        assertEquals("주거·자립", p.category)
        assertEquals("현금", p.supportType)
        assertEquals("국세청", p.org)
        assertEquals("중앙행정기관", p.orgType)
        assertTrue(p.summary.isNotEmpty())
        assertTrue(p.url.startsWith("https://"))
        // 월·일만 적힌 기한("5.1.~5.31.")은 마감일로 읽지 않는다.
        assertNull(p.deadline)
    }

    @Test
    fun `개인이나 가구가 받는 서비스만 남긴다`() {
        // 사용자구분이 "법인_시설_단체" 뿐인 것과 "소상공인" 뿐인 것, 두 건이 빠진다.
        assertEquals(17, programs.size)
        assertFalse(programs.any { it.id == "119200000008" })
        assertFalse(programs.any { it.id == "142000000072" })
        // "가구" 만 적힌 것과 "개인||법인/시설/단체" 는 남는다.
        assertTrue(programs.any { it.id == "105100000001" })
        assertTrue(programs.any { it.id == "O00046700002" })
    }

    @Test
    fun `사업자도 받는 사업과 등록일을 읽는다`() {
        // 사용자구분 "개인||법인/시설/단체"
        assertTrue(program("O00046700002").alsoForBusiness)
        assertTrue(program("B37003100003").alsoForBusiness)
        // "개인", "가구"
        assertFalse(program("484000000101").alsoForBusiness)
        assertFalse(program("105100000001").alsoForBusiness)
        assertEquals(LocalDate.of(2020, 12, 17), program("105100000001").registered)  // 20201217142613
        assertEquals(LocalDate.of(2022, 7, 15), program("O00046700002").registered)
    }

    @Test
    fun `운영 목록에 섞인 시험용 항목은 뺀다`() {
        // 2026-12 실제 목록에 있던 항목의 모양을 그대로 따랐습니다.
        val json = """{"currentCount":2,"data":[
            {"서비스ID":"174100000034","서비스명":"온라인 신청 시연 테스트(운영)","서비스목적요약":"내용요약","사용자구분":"개인","소관기관명":"행정안전부"},
            {"서비스ID":"174100000035","서비스명":"청년 월세 지원","서비스목적요약":"월세를 지원합니다","사용자구분":"개인","소관기관명":"국토교통부"}
        ]}"""
        assertEquals(listOf("174100000035"), Gov24Mapper.parseServices(json).items.map { it.program.id })
    }

    @Test
    fun `여러 값은 읽기 좋게 잇는다`() {
        assertEquals("기타(교육)·기타(상담)·현금", program("O00046700002").supportType)
        assertEquals("정부24온라인신청, 방문신청", program("484000000101").howToApply)
    }

    @Test
    fun `기관 유형과 이름으로 지역을 정한다`() {
        fun region(id: String) = program(id).let { it.sido to it.sigungu }

        // 중앙행정기관과 공공기관은 전국("서울올림픽기념국민체육진흥공단"도 전국이다).
        assertEquals(null to null, region("105100000001"))
        assertEquals(null to null, region("B37003100003"))
        // 광역시도, 교육청
        assertEquals("제주특별자치도" to null, region("650000000214"))
        assertEquals("전남광주통합특별시" to null, region("629000000101"))
        assertEquals("경기도" to null, region("753000000006"))
        // 시군구
        assertEquals("전남광주통합특별시" to "광양시", region("484000000101"))
        assertEquals("충청남도" to "아산시", region("452000000108"))
        assertEquals("부산광역시" to "금정구", region("335000000104"))
        // 지방공기업·출연기관은 목록에서 배운 시·군·구 이름으로 맞춘다.
        assertEquals("서울특별시" to "용산구", region("O00024000001"))  // 용산구시설관리공단
        assertEquals("경기도" to "고양시", region("O00046700002"))  // 고양산업진흥원
        assertEquals("전남광주통합특별시" to null, region("O00093000001"))  // 전남신용보증재단
    }

    @Test
    fun `지원조건에서 나이를 읽는다`() {
        fun age(id: String) = program(id).let { it.minAge to it.maxAge }

        assertEquals(18 to 65, age("105100000001"))
        assertEquals(13 to 18, age("335000000104"))
        // 종료 120 은 "위로 제한 없음", 시작 0 은 "아래로 제한 없음".
        assertEquals(65 to null, age("135200000082"))
        assertEquals(null to null, age("650000000214"))
        assertEquals(100 to null, age("300000000109"))  // 장수축하금
        assertEquals(null to 0, age("452000000108"))  // 출생축하금: 0세
    }

    @Test
    fun `지원조건에서 겨냥하는 대상을 읽는다`() {
        fun targets(id: String) = program(id).let { it.personTargets to it.householdTargets }

        // "해당사항 없음"까지 모두 Y → 대상을 가리지 않는다.
        assertEquals(emptyList<String>() to emptyList<String>(), targets("105100000001"))
        // 사람 특성 하나만 Y, 가구 특성은 가리지 않음.
        assertEquals(listOf("국가보훈대상자") to emptyList<String>(), targets("484000000101"))
        assertEquals(listOf("구직자") to emptyList<String>(), targets("B37003100003"))
        assertEquals(listOf("임산부") to emptyList<String>(), targets("394000000127"))
        assertEquals(listOf("고등학생", "중학생", "초등학생") to emptyList<String>(), targets("629000000101"))
        // 가구 특성 하나만 Y, 사람 특성은 가리지 않음.
        assertEquals(emptyList<String>() to listOf("다자녀가구"), targets("O00024000001"))
        assertEquals(emptyList<String>() to listOf("1인가구"), targets("302000000101"))
    }

    @Test
    fun `대상이 한두 가지로 좁을 때만 꼬리표로 보여 준다`() {
        assertEquals(emptyList<String>(), program("105100000001").tags)
        assertEquals(listOf("국가보훈대상자"), program("484000000101").tags)
        assertEquals(listOf("다자녀가구"), program("O00024000001").tags)
        // 셋 이상이면 꼬리표는 없지만 걸러 내는 데는 쓴다.
        assertEquals(emptyList<String>(), program("629000000101").tags)
    }

    @Test
    fun `신청기한에서 마감일을 읽는다`() {
        assertEquals(LocalDate.of(2026, 12, 31), program("335000000104").deadline)  // 2026.03.01~2026.12.31
        assertEquals(LocalDate.of(2026, 11, 30), program("129000000081").deadline)  // 2026. 2. 2.~11. 30.(…)
        assertNull(program("484000000101").deadline)  // 상시신청
        // "…5년 이내(2012. 7. 1. 이후 …)" 의 날짜는 마감일이 아니다.
        assertNull(program("129000000007").deadline)
    }

    @Test
    fun `바뀐 것만 받아 저장된 목록에 반영한다`() {
        val conds = conditions.items.toMap()
        val base = programs

        val edited = services.items.first { it.program.id == "484000000101" }
            .let { it.copy(program = it.program.copy(title = "이름이 바뀐 사업")) }
        val noLongerForPeople = services.items.first { it.program.id == "650000000214" }.copy(forPeople = false)
        val added = services.items.first { it.program.id == "119200000008" }
            .let { it.copy(program = it.program.copy(id = "NEW1", orgType = "지방공기업", org = "광양시시설관리공단"), forPeople = true) }

        val result = Gov24Mapper.assemble(base, listOf(edited, noLongerForPeople, added), conds)

        assertEquals(17, result.size)
        val changed = result.first { it.id == "484000000101" }
        assertEquals("이름이 바뀐 사업", changed.title)
        assertEquals("광양시", changed.sigungu)
        assertEquals(listOf("국가보훈대상자"), changed.tags)
        assertFalse(result.any { it.id == "650000000214" })
        // 새로 들어온 것의 지역도, 저장돼 있던 목록에서 배운 이름으로 정한다.
        assertEquals("전남광주통합특별시" to "광양시", result.first { it.id == "NEW1" }.let { it.sido to it.sigungu })
        // 손대지 않은 것은 그대로다.
        assertEquals(base.first { it.id == "105100000001" }, result.first { it.id == "105100000001" })
    }

    @Test
    fun `나이 값 정리`() {
        assertEquals(19 to 34, Gov24Mapper.normalizeAge(19, 34))
        assertEquals(null to null, Gov24Mapper.normalizeAge(0, 120))
        assertEquals(null to null, Gov24Mapper.normalizeAge(0, 200))
        assertEquals(null to 18, Gov24Mapper.normalizeAge(0, 18))
        assertEquals(65 to null, Gov24Mapper.normalizeAge(65, 120))
        assertEquals(100 to 100, Gov24Mapper.normalizeAge(100, 100))
        assertEquals(null to 0, Gov24Mapper.normalizeAge(0, 0))
        assertEquals(null to null, Gov24Mapper.normalizeAge(null, null))
        assertEquals(null to null, Gov24Mapper.normalizeAge(40, 20))
    }

    @Test
    fun `data 가 없는 응답도 죽지 않는다`() {
        assertTrue(Gov24Mapper.parseServices("""{"code":-401,"msg":"인증키는 필수 항목 입니다."}""").items.isEmpty())
        assertTrue(Gov24Mapper.parseConditions("{}").items.isEmpty())
    }

    @Test
    fun `저장 형식으로 썼다가 읽으면 그대로다`() {
        val out = StringWriter()
        ProgramJson.write(programs, out)
        val text = "# 주석 줄\n\n" + out.toString() + "깨진 줄{\n"
        assertEquals(programs, ProgramJson.read(text.reader().buffered()))
    }

    @Test
    fun `긴 글은 잘라서 말줄임표를 붙인다`() {
        assertEquals("가나다", ProgramJson.clip("  가나다 ", 5))
        assertEquals("가나다라마…", ProgramJson.clip("가나다라마바사", 5))
    }
}

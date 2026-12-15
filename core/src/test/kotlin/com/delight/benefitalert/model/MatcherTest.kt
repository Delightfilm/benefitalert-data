package com.delight.benefitalert.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MatcherTest {

    private val today = LocalDate.of(2026, 12, 14)

    private fun program(
        id: String = "p",
        sido: String? = null,
        sigungu: String? = null,
        minAge: Int? = null,
        maxAge: Int? = null,
        deadline: LocalDate? = null,
        title: String = "사업 $id",
    ) = Program(
        id = id, title = title, summary = "", category = "", supportType = "", org = "",
        sido = sido, sigungu = sigungu, minAge = minAge, maxAge = maxAge, tags = emptyList(),
        target = "", criteria = "", content = "", howToApply = "", periodText = "",
        deadline = deadline, contact = "", url = "",
    )

    // ---- 만 나이 ----

    @Test
    fun `생일 전날까지는 한 살 적다`() {
        val birth = LocalDate.of(1992, 12, 15)
        assertEquals(33, Matcher.ageOn(birth, today))
        assertEquals(34, Matcher.ageOn(birth, today.plusDays(1)))
    }

    @Test
    fun `나이 범위의 양 끝은 포함된다`() {
        val p = program(minAge = 19, maxAge = 34)
        assertFalse(Matcher.ageMatches(p, 18))
        assertTrue(Matcher.ageMatches(p, 19))
        assertTrue(Matcher.ageMatches(p, 34))
        assertFalse(Matcher.ageMatches(p, 35))
    }

    @Test
    fun `나이 조건이 없는 사업은 누구에게나 맞는다`() {
        assertTrue(Matcher.ageMatches(program(), 5))
        assertTrue(Matcher.ageMatches(program(), 90))
        assertTrue(Matcher.ageMatches(program(minAge = 65), 70))
        assertFalse(Matcher.ageMatches(program(minAge = 65), 64))
    }

    // ---- 지역 ----

    @Test
    fun `전국 사업은 어느 지역에서나 맞는다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "부산광역시", "해운대구")
        assertTrue(Matcher.regionMatches(program(), me))
    }

    @Test
    fun `다른 시도 사업은 맞지 않는다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "부산광역시", null)
        assertFalse(Matcher.regionMatches(program(sido = "서울특별시"), me))
        assertTrue(Matcher.regionMatches(program(sido = "부산광역시"), me))
    }

    @Test
    fun `시군구를 골랐으면 다른 시군구 사업은 빠진다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "경기도", "수원시")
        assertTrue(Matcher.regionMatches(program(sido = "경기도"), me))
        assertTrue(Matcher.regionMatches(program(sido = "경기도", sigungu = "수원시"), me))
        assertFalse(Matcher.regionMatches(program(sido = "경기도", sigungu = "성남시"), me))
    }

    @Test
    fun `시군구를 고르지 않았으면 같은 시도의 시군구 사업을 모두 보여 준다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "경기도", null)
        assertTrue(Matcher.regionMatches(program(sido = "경기도", sigungu = "성남시"), me))
    }

    // ---- 마감 ----

    @Test
    fun `마감일이 지난 사업은 빠지고 오늘 마감은 남는다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", null)
        assertFalse(Matcher.matches(program(deadline = today.minusDays(1)), me, today))
        assertTrue(Matcher.matches(program(deadline = today), me, today))
        assertTrue(Matcher.matches(program(deadline = null), me, today))
    }

    @Test
    fun `맞춤 목록은 마감이 가까운 순이고 마감일 없는 것은 뒤에 온다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", "강남구")
        val list = listOf(
            program("always"),
            program("late", deadline = today.plusDays(30)),
            program("soon", deadline = today.plusDays(2)),
            program("closed", deadline = today.minusDays(3)),
            program("busan", sido = "부산광역시", deadline = today.plusDays(1)),
            program("old", minAge = 65, deadline = today.plusDays(1)),
        )
        assertEquals(listOf("soon", "late", "always"), Matcher.matching(list, me, today).map { it.id })
    }

    @Test
    fun `마감일이 같으면 내 지역 사업이 전국 사업보다 앞에 온다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", "강남구")
        val list = listOf(
            program("nation"),
            program("sido", sido = "서울특별시"),
            program("gu", sido = "서울특별시", sigungu = "강남구"),
        )
        assertEquals(listOf("gu", "sido", "nation"), Matcher.matching(list, me, today).map { it.id })
    }

    // ---- 그 밖 ----

    @Test
    fun `시군구 선택지는 목록에 나오는 것만 가나다순으로 중복 없이`() {
        val list = listOf(
            program("a", sido = "경기도", sigungu = "수원시"),
            program("b", sido = "경기도", sigungu = "성남시"),
            program("c", sido = "경기도", sigungu = "수원시"),
            program("d", sido = "경기도"),
            program("e", sido = "서울특별시", sigungu = "강남구"),
        )
        assertEquals(listOf("성남시", "수원시"), Matcher.sigunguOptions(list, "경기도"))
        assertEquals(emptyList<String>(), Matcher.sigunguOptions(list, "제주특별자치도"))
    }

    @Test
    fun `검색어는 띄어 쓴 낱말이 모두 들어 있어야 맞는다`() {
        val p = program(title = "청년월세 특별지원")
        assertTrue(Matcher.containsQuery(p, ""))
        assertTrue(Matcher.containsQuery(p, "  월세 "))
        assertTrue(Matcher.containsQuery(p, "청년 지원"))
        assertFalse(Matcher.containsQuery(p, "청년 전세"))
    }

    @Test
    fun `나이와 지역 표기`() {
        assertEquals("만 19~34세", program(minAge = 19, maxAge = 34).ageLabel)
        assertEquals("만 24세", program(minAge = 24, maxAge = 24).ageLabel)
        assertEquals("만 65세 이상", program(minAge = 65).ageLabel)
        assertEquals("만 18세 이하", program(maxAge = 18).ageLabel)
        assertNull(program().ageLabel)

        assertEquals("전국", program().regionLabel)
        assertEquals("경기", program(sido = "경기도").regionLabel)
        assertEquals("경기 수원시", program(sido = "경기도", sigungu = "수원시").regionLabel)
    }

    // ---- 대상 특성 ----

    private fun targeted(id: String, person: List<String> = emptyList(), household: List<String> = emptyList()) =
        program(id = id).copy(personTargets = person, householdTargets = household)

    @Test
    fun `겨냥하는 대상이 없는 사업은 누구에게나 맞는다`() {
        assertTrue(Matcher.targetMatches(targeted("a"), emptySet()))
        assertTrue(Matcher.targetMatches(targeted("a"), setOf("구직자")))
    }

    @Test
    fun `특정 대상 전용 사업은 내 상황 가운데 하나가 들어 있어야 맞는다`() {
        val farm = targeted("farm", person = listOf("농업인", "축산업인"))
        assertFalse(Matcher.targetMatches(farm, emptySet()))
        assertFalse(Matcher.targetMatches(farm, setOf("구직자", "무주택")))
        assertTrue(Matcher.targetMatches(farm, setOf("구직자", "축산업인")))
    }

    @Test
    fun `사람 특성과 가구 특성을 모두 겨냥하면 둘 다 맞아야 한다`() {
        val p = targeted("p", person = listOf("대학생"), household = listOf("다자녀가구", "한부모·조손"))
        assertFalse(Matcher.targetMatches(p, setOf("대학생")))
        assertFalse(Matcher.targetMatches(p, setOf("다자녀가구")))
        assertTrue(Matcher.targetMatches(p, setOf("대학생", "한부모·조손")))
    }

    @Test
    fun `맞춤 목록과 다른 대상 전용 목록으로 나눈다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", null, setOf("구직자"))
        val programs = listOf(
            targeted("open"),
            targeted("job", person = listOf("구직자")),
            targeted("farm", person = listOf("농업인")),
            targeted("single", household = listOf("1인가구")),
            targeted("old").copy(minAge = 65),
            targeted("busan", person = listOf("농업인")).copy(sido = "부산광역시"),
            targeted("closed").copy(deadline = today.minusDays(1)),
        )
        val split = Matcher.split(programs, me, today)
        assertEquals(setOf("open", "job"), split.mine.map { it.id }.toSet())
        // 나이·지역이 안 맞거나 마감된 것은 어느 쪽에도 넣지 않는다.
        assertEquals(setOf("farm", "single"), split.otherTargets.map { it.id }.toSet())
        assertEquals(split.mine, Matcher.matching(programs, me, today))
        assertTrue(Matcher.matches(programs[1], me, today))
        assertFalse(Matcher.matches(programs[2], me, today))
    }

    // ---- 정렬 ----

    @Test
    fun `추천순은 사업자도 받는 사업을 개인 사업 뒤에 둔다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", null)
        val list = listOf(
            program("led", deadline = today.plusDays(3)).copy(alsoForBusiness = true),
            program("rent", sido = "서울특별시"),
        )
        assertEquals(listOf("rent", "led"), Matcher.matching(list, me, today).map { it.id })
        // 마감 임박순에서는 마감일이 먼저입니다.
        assertEquals(listOf("led", "rent"), Matcher.sorted(list, Matcher.Sort.DEADLINE, me, today).map { it.id })
    }

    @Test
    fun `추천순은 내 상황을 겨냥한 사업과 곧 마감하는 사업을 앞에 둔다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", "마포구", setOf("구직자"))
        val list = listOf(
            program("gu", sido = "서울특별시", sigungu = "마포구"),
            program("soon", deadline = today.plusDays(Matcher.SOON_DAYS)),
            program("later", deadline = today.plusDays(Matcher.SOON_DAYS + 1)),
            program("job").copy(personTargets = listOf("구직자")),
        )
        assertEquals(listOf("job", "soon", "gu", "later"), Matcher.matching(list, me, today).map { it.id })
    }

    @Test
    fun `시군구를 고르지 않았으면 시도 전체 사업을 여러 구의 사업보다 앞에 둔다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", null)
        val list = listOf(
            program("gu", sido = "서울특별시", sigungu = "강남구"),
            program("nation"),
            program("sido", sido = "서울특별시"),
        )
        assertEquals(listOf("sido", "nation", "gu"), Matcher.matching(list, me, today).map { it.id })
    }

    @Test
    fun `최신 등록순은 등록일이 늦은 것부터이고 모르는 것은 뒤에 둔다`() {
        val me = Profile(LocalDate.of(2000, 1, 1), "서울특별시", null)
        val list = listOf(
            program("unknown"),
            program("old").copy(registered = LocalDate.of(2021, 9, 23)),
            program("new").copy(registered = LocalDate.of(2026, 11, 3)),
        )
        assertEquals(listOf("new", "old", "unknown"), Matcher.sorted(list, Matcher.Sort.NEWEST, me, today).map { it.id })
    }
}

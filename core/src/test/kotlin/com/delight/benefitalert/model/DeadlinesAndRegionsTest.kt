package com.delight.benefitalert.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class DeadlinesAndRegionsTest {

    // ---- 신청 기한 읽기 ----

    @Test
    fun `기간이 적혀 있으면 끝 날짜가 마감일이다`() {
        val end = LocalDate.of(2026, 12, 31)
        assertEquals(end, Deadlines.parse("2026.01.01 ~ 2026.12.31"))
        assertEquals(end, Deadlines.parse("2026-01-01~2026-12-31"))
        assertEquals(end, Deadlines.parse("2026.01.01 - 2026.12.31"))
        assertEquals(end, Deadlines.parse("2026년 1월 1일 ~ 2026년 12월 31일"))
        assertEquals(end, Deadlines.parse("20260101 ~ 20261231"))
        assertEquals(end, Deadlines.parse("2026/1/1부터 2026/12/31까지"))
    }

    @Test
    fun `날짜가 하나뿐이면 까지는 마감일이고 부터는 마감일이 아니다`() {
        assertEquals(LocalDate.of(2026, 3, 31), Deadlines.parse("2026.03.31까지"))
        assertEquals(LocalDate.of(2026, 3, 31), Deadlines.parse("~ 2026. 3. 31."))
        assertNull(Deadlines.parse("2026년 3월 2일부터"))
        assertNull(Deadlines.parse("2026.03.02 ~"))
        assertNull(Deadlines.parse("2026.03.02. ~ 예산 소진 시까지"))
    }

    @Test
    fun `날짜가 없거나 있을 수 없는 날짜면 마감일이 없다`() {
        assertNull(Deadlines.parse(""))
        assertNull(Deadlines.parse("상시신청"))
        assertNull(Deadlines.parse("접수기관 별 상이"))
        assertNull(Deadlines.parse("매년 3월"))
        assertNull(Deadlines.parse("2026.13.45"))
    }

    // 아래 세 테스트의 글은 실제 목록의 신청기한에서 그대로 옮긴 것입니다.

    @Test
    fun `실제 표기 - 끝 날짜를 읽는 것`() {
        assertEquals(LocalDate.of(2026, 3, 31), Deadlines.parse("2025.04.01~2026.03.31"))
        assertEquals(LocalDate.of(2026, 3, 31), Deadlines.parse("2025. 4. 1. ~ 2026. 3. 31."))
        assertEquals(LocalDate.of(2026, 11, 30), Deadlines.parse("2026.10.6.(화) ~ 2026.11.30.(월)"))
        assertEquals(LocalDate.of(2026, 8, 26), Deadlines.parse("2026. 8. 3.(월) ~ 2026. 8. 26.(수)"))
        assertEquals(LocalDate.of(2024, 3, 6), Deadlines.parse("2024-2-5 ~2024-3-6"))
        assertEquals(LocalDate.of(2025, 11, 30), Deadlines.parse("공고일~2025-11-30"))
        assertEquals(LocalDate.of(2025, 4, 30), Deadlines.parse("25년 신청기한 : 2025.2.1. ~ 2025.4.30."))
        assertEquals(LocalDate.of(2026, 11, 30), Deadlines.parse("2026.2.2.~2026.11.30. (예산 소진 시 발급 마감)"))
    }

    @Test
    fun `실제 표기 - 끝 날짜에 연도가 없는 것`() {
        assertEquals(LocalDate.of(2026, 8, 13), Deadlines.parse("2026. 7. 2. ~ 8. 13."))
        assertEquals(LocalDate.of(2026, 11, 30), Deadlines.parse("신청기간 : 2026. 1. 15. ~ 11. 30."))
        assertEquals(LocalDate.of(2025, 12, 10), Deadlines.parse("2025년 1월1일~12월 10일(예산 소진 시 조기 종료)"))
        // 접수가 여러 번이면 가장 늦은 끝 날짜
        assertEquals(LocalDate.of(2026, 7, 27), Deadlines.parse("1차: 2026.3.16.~4.9.  2차: 2026.7.9.~7.27."))
        assertEquals(
            LocalDate.of(2026, 9, 9),
            Deadlines.parse("(2026년 2학기) (1차) 2026년 5월 22일~6월 22일 (2차) 2026년 8월 12일~ 9월 9일"),
        )
        assertEquals(
            LocalDate.of(2026, 9, 15),
            Deadlines.parse(" (3분기) 2026.6.30.(화)~7.15.(수) / (4분기) 2026.8.31.(월)~9.15.(화)  ※ 예산 소진 시 조기 종료될 수 있음"),
        )
        // 끝이 시작보다 앞이면 해를 넘긴 것
        assertEquals(LocalDate.of(2027, 1, 9), Deadlines.parse("2026.12.17~1.9"))
    }

    @Test
    fun `실제 표기 - 마감일로 읽으면 안 되는 것`() {
        // 날짜가 신청 마감이 아니라 자격이나 보장 기간을 말한다.
        assertNull(
            Deadlines.parse(
                "급여의 사유가 발생한 날로부터 5년 이내(2012. 7. 1. 이후 군인사법 제54조의4 제1항에 따라 " +
                    "전공사상심사위원회의 재심사를 통하여 순직으로 인정된 경우에는 순직 결정일로부터 5년 이내)"
            )
        )
        assertNull(Deadlines.parse("생식세포 채취일로부터 6개월 (2025.1.1. 을 포함하여 그 이후에 생식세포를 채취한 자일 것)"))
        assertNull(Deadlines.parse("보장기간 : 2025. 1. 1. ~ 2025. 12. 31. (12개월간)"))
        assertNull(Deadlines.parse("2026. 3. 2.  ~ 2027. 3. 1. 기간 중에 발생한 사고에 대해 사고발생일로부터 3년 이내 청구 가능"))
        // 시작만 있다.
        assertNull(Deadlines.parse("2025.01.23.~"))
        assertNull(Deadlines.parse("2026.1.2. ~ 예산 소진시까지 "))
        assertNull(Deadlines.parse("2026. 1. 19. ~ 예산 소진 시"))
        // 날짜가 아니라 달만 있다.
        assertNull(Deadlines.parse("2026.1. ~ 2026.12."))
        assertNull(Deadlines.parse("2026. 4.  ~ 2026.  11."))
        assertNull(Deadlines.parse("2026년 7월 ~ 9월"))
        assertNull(Deadlines.parse("2025.10.~12월 중 신청,접수 기간 공고 참조"))
        assertNull(Deadlines.parse("○ 정기신청 : 5.1.~5.31.○ 반기신청 - 상반기분 신청 : 9.1.~9.15. - 하반기분 신청 : 3.1.~3.15."))
        // 읽지 못한 기간이 더 있어 어느 것이 마지막인지 알 수 없다.
        assertNull(Deadlines.parse("2026.3.4~3.20.,9.1.~9.23. "))
        // 끝이 시작보다 이르다(연도를 잘못 적은 글).
        assertNull(Deadlines.parse("2026.01.15.~2025.12.15."))
        // 6월 31일은 없는 날이다.
        assertNull(Deadlines.parse("1차-2026. 5. 11. ~ 6. 31. / 2차-2026. 9. 1. ~ 10. 30"))
    }

    @Test
    fun `남은 날과 배지`() {
        val today = LocalDate.of(2026, 12, 14)
        assertEquals("D-7", Deadlines.badge(today.plusDays(7), today))
        assertEquals("오늘 마감", Deadlines.badge(today, today))
        assertEquals("마감", Deadlines.badge(today.minusDays(1), today))
        assertEquals("상시·공고 확인", Deadlines.badge(null, today))
        assertEquals(17L, Deadlines.daysLeft(LocalDate.of(2026, 12, 31), today))
        assertNull(Deadlines.daysLeft(null, today))
    }

    // ---- 기관 이름에서 지역 읽기 ----
    // 기관 이름은 모두 실제 목록에 나오는 것입니다.

    private val resolver = Regions.Resolver(
        listOf(
            "서울특별시 용산구", "서울특별시 영등포구", "서울특별시 중구", "서울특별시 강서구",
            "부산광역시 중구", "부산광역시 강서구", "부산광역시 부산진구", "대구광역시 동구", "대구광역시 달성군",
            "경기도 수원시", "경기도 고양시", "경기도 광주시", "경기도 평택시",
            "강원특별자치도 고성군", "강원특별자치도 영월군", "경상남도 고성군", "충청남도 천안시",
            "전남광주통합특별시 광양시", "전남광주통합특별시 목포시", "전남광주통합특별시 동구",
        )
    )

    private fun region(type: String, name: String) = resolver.infer(type, name)

    @Test
    fun `중앙행정기관과 공공기관은 이름과 상관없이 전국이다`() {
        assertEquals(Regions.Region.NATIONWIDE, region("중앙행정기관", "보건복지부"))
        assertEquals(Regions.Region.NATIONWIDE, region("공공기관", "한국장학재단"))
        assertEquals(Regions.Region.NATIONWIDE, region("공공기관", "서울올림픽기념국민체육진흥공단"))
    }

    @Test
    fun `광역시도와 교육청은 시도만 읽는다`() {
        assertEquals(Regions.Region("서울특별시", null), region("광역시도", "서울특별시"))
        assertEquals(Regions.Region("전남광주통합특별시", null), region("광역시도", "전남광주통합특별시"))
        assertEquals(Regions.Region("경기도", null), region("교육청", "경기도교육청"))
        assertEquals(Regions.Region("전남광주통합특별시", null), region("교육청", "전남광주통합특별시교육청"))
    }

    @Test
    fun `시군구는 시군구까지 읽는다`() {
        assertEquals(Regions.Region("경기도", "수원시"), region("시군구", "경기도 수원시"))
        assertEquals(Regions.Region("경기도", "광주시"), region("시군구", "경기도 광주시"))
        assertEquals(Regions.Region("서울특별시", "중구"), region("시군구", "서울특별시 중구"))
        assertEquals(Regions.Region("전남광주통합특별시", "광양시"), region("시군구", "전남광주통합특별시 광양시"))
        assertEquals(Regions.Region("전남광주통합특별시", "동구"), region("시군구", "전남광주통합특별시 동구"))
    }

    @Test
    fun `예전 시도 이름은 지금 이름으로 바꾼다`() {
        assertEquals(Regions.Region("강원특별자치도", "영월군"), region("시군구", "강원도 영월군"))
        assertEquals(Regions.Region("전남광주통합특별시", "목포시"), region("시군구", "전라남도 목포시"))
        assertEquals(Regions.Region("전남광주통합특별시", "동구"), region("시군구", "광주광역시 동구"))
        assertEquals("전남광주통합특별시", Regions.canonical("광주광역시"))
        assertEquals("전남광주통합특별시", Regions.canonical("전라남도"))
        assertEquals("경기도", Regions.canonical("경기도"))
        assertNull(Regions.canonical("없는도"))
        assertEquals("광주·전남", Regions.shortName("전남광주통합특별시"))
    }

    @Test
    fun `지방 기관 - 시도 이름으로 시작하는 것`() {
        assertEquals(Regions.Region("경기도", null), region("지방출자_출연기관", "경기도의료원"))
        assertEquals(Regions.Region("경기도", null), region("지방출자_출연기관", "재단법인경기도시장상권진흥원"))
        assertEquals(Regions.Region("충청남도", "천안시"), region("지방출자_출연기관", "충청남도천안의료원"))
        assertEquals(Regions.Region("강원특별자치도", "영월군"), region("지방출자_출연기관", "강원특별자치도영월의료원"))
        assertEquals(Regions.Region("경상북도", null), region("지방공기업", "경상북도문화관광공사"))
    }

    @Test
    fun `지방 기관 - 시군구 이름으로 시작하는 것`() {
        assertEquals(Regions.Region("서울특별시", "용산구"), region("지방공기업", "용산구시설관리공단"))
        assertEquals(Regions.Region("대구광역시", "달성군"), region("지방공기업", "달성군시설관리공단"))
        assertEquals(Regions.Region("경기도", "광주시"), region("지방출자_출연기관", "재단법인광주시문화재단"))
        assertEquals(Regions.Region("부산광역시", "부산진구"), region("지방출자_출연기관", "재단법인부산진구장학회"))
        // 구·시·군을 뗀 이름으로 시작하는 것
        assertEquals(Regions.Region("경기도", "고양시"), region("지방출자_출연기관", "고양산업진흥원"))
        assertEquals(Regions.Region("대구광역시", "달성군"), region("지방출자_출연기관", "(재)달성교육재단"))
        assertEquals(Regions.Region("서울특별시", "영등포구"), region("지방출자_출연기관", "재단법인영등포문화재단"))
        assertEquals(Regions.Region("전남광주통합특별시", "목포시"), region("지방출자_출연기관", "재단법인목포인재육성재단"))
    }

    @Test
    fun `지방 기관 - 시도 줄임말로 시작하는 것`() {
        assertEquals(Regions.Region("부산광역시", null), region("지방공기업", "부산시설공단"))
        assertEquals(Regions.Region("전남광주통합특별시", null), region("지방출자_출연기관", "전남신용보증재단"))
        assertEquals(Regions.Region("전남광주통합특별시", null), region("지방공기업", "광주도시관리공사"))
        assertEquals(Regions.Region("충청북도", null), region("지방출자_출연기관", "(재)충북문화재단"))
        assertEquals(Regions.Region("서울특별시", null), region("지방출자_출연기관", "서울시복지재단"))
        assertEquals(Regions.Region("경기도", "평택시"), region("지방공기업", "경기평택항만공사"))
        assertEquals(Regions.Region("부산광역시", "강서구"), region("지방출자_출연기관", "부산강서구장학회"))
        assertEquals(Regions.Region("대구광역시", "동구"), region("지방출자_출연기관", "(재)대구동구교육재단"))
    }

    @Test
    fun `이름만으로 정할 수 없으면 전국으로 둔다`() {
        // 고성군은 강원과 경남에 모두 있다.
        assertEquals(Regions.Region.NATIONWIDE, region("지방출자_출연기관", "재단법인고성교육재단"))
        assertEquals(Regions.Region.NATIONWIDE, region("지방출자_출연기관", "(주)벡스코"))
        assertEquals(Regions.Region.NATIONWIDE, region("", ""))
        // 세종문화회관은 서울시 기관이다.
        assertEquals(Regions.Region("서울특별시", null), region("지방출자_출연기관", "재단법인세종문화회관"))
    }
}

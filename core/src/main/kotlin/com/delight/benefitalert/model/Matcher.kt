package com.delight.benefitalert.model

import java.time.LocalDate
import java.time.Period

/** 사용자의 나이·지역에 맞는 지원사업을 고릅니다. */
object Matcher {

    /** 만 나이. */
    fun ageOn(birth: LocalDate, today: LocalDate): Int = Period.between(birth, today).years

    /** 나이 조건을 모르는 사업은 맞는 것으로 봅니다. */
    fun ageMatches(program: Program, age: Int): Boolean {
        if (program.minAge != null && age < program.minAge) return false
        if (program.maxAge != null && age > program.maxAge) return false
        return true
    }

    /**
     * 전국 사업은 누구에게나 맞습니다.
     * 시·군·구 사업은 사용자가 시·군·구를 고르지 않았으면 같은 시·도이기만 해도 보여 줍니다.
     */
    fun regionMatches(program: Program, profile: Profile): Boolean {
        val sido = program.sido ?: return true
        if (sido != profile.sido) return false
        val sigungu = program.sigungu ?: return true
        val mine = profile.sigungu ?: return true
        return sigungu == mine
    }

    fun isClosed(program: Program, today: LocalDate): Boolean =
        program.deadline != null && program.deadline.isBefore(today)

    /**
     * 사업이 특정 대상(농업인, 장애인, 다자녀가구 …)만 겨냥하면, 내 상황 가운데 하나가 거기 들어 있어야 맞습니다.
     * 사람 특성과 가구 특성은 따로 보고, 둘 다 맞아야 합니다. 겨냥하는 대상이 없는 사업은 누구에게나 맞습니다.
     */
    fun targetMatches(program: Program, situations: Set<String>): Boolean =
        (program.personTargets.isEmpty() || program.personTargets.any { it in situations }) &&
            (program.householdTargets.isEmpty() || program.householdTargets.any { it in situations })

    /** 마감 전이고 나이·지역이 맞는지. 대상 특성은 보지 않습니다. */
    fun fitsAgeAndRegion(program: Program, profile: Profile, today: LocalDate): Boolean =
        !isClosed(program, today) &&
            ageMatches(program, ageOn(profile.birth, today)) &&
            regionMatches(program, profile)

    fun matches(program: Program, profile: Profile, today: LocalDate): Boolean =
        fitsAgeAndRegion(program, profile, today) && targetMatches(program, profile.situations)

    /** 맞춤 목록. [split] 의 설명과 같은 추천순입니다. */
    fun matching(programs: List<Program>, profile: Profile, today: LocalDate): List<Program> =
        split(programs, profile, today).mine

    /**
     * @param mine 나이·지역·내 상황이 모두 맞는 사업
     * @param otherTargets 나이·지역은 맞지만 내가 고르지 않은 대상만 겨냥하는 사업
     */
    data class Split(val mine: List<Program>, val otherTargets: List<Program>)

    /** 두 목록 모두 [Sort.RECOMMENDED] 순서로 돌려줍니다. 다른 순서는 [sorted] 로 다시 늘어놓습니다. */
    fun split(programs: List<Program>, profile: Profile, today: LocalDate): Split {
        // 만 건 가까이 거르므로 나이는 한 번만 셉니다.
        val age = ageOn(profile.birth, today)
        val (mine, others) = programs.asSequence()
            .filter { !isClosed(it, today) && ageMatches(it, age) && regionMatches(it, profile) }
            .partition { targetMatches(it, profile.situations) }
        val order = recommended(profile, today)
        return Split(mine.sortedWith(order), others.sortedWith(order))
    }

    enum class Sort(val label: String, val description: String) {
        RECOMMENDED("추천순", "나만 겨냥한 사업·우리 동네 사업을 먼저, 사업자도 받는 사업은 뒤에"),
        DEADLINE("마감 임박순", "마감일이 가까운 것부터, 상시 모집은 맨 뒤에"),
        NEWEST("최신 등록순", "새로 등록된 사업부터"),
    }

    /** 이만큼 남은 사업은 추천순에서도 앞으로 당깁니다. */
    const val SOON_DAYS = 14L

    fun sorted(programs: List<Program>, sort: Sort, profile: Profile, today: LocalDate): List<Program> =
        when (sort) {
            Sort.RECOMMENDED -> programs.sortedWith(recommended(profile, today))
            Sort.DEADLINE -> programs.sortedWith(ORDER)
            Sort.NEWEST -> programs.sortedWith(
                compareByDescending<Program> { it.registered ?: LocalDate.MIN }.then(ORDER),
            )
        }

    /**
     * 추천순. 앞에서부터 차례로 비교합니다.
     * 1. 개인·가구만 받는 사업을, 사업자·단체도 함께 받는 사업보다 앞에
     * 2. 내가 고른 상황(구직자, 무주택 …)을 겨냥한 사업을 앞에
     * 3. 마감이 [SOON_DAYS] 일 안에 다가온 사업을 앞에
     * 4. 내 시·군·구 → 시·도 전체 → 전국. 시·군·구를 고르지 않았으면 시·도 전체 → 전국 → 시·도 안 여러 시·군·구
     *    (어느 구에 사는지 모르니, 다른 구 사업일 수도 있는 것은 뒤로)
     * 5. 그다음은 마감 임박순
     */
    fun recommended(profile: Profile, today: LocalDate): Comparator<Program> {
        val soon = today.plusDays(SOON_DAYS)
        return compareBy<Program> { it.alsoForBusiness }
            .thenBy { !targetsMe(it, profile.situations) }
            .thenBy { p -> p.deadline == null || p.deadline.isAfter(soon) }
            .thenBy { nearness(it, profile) }
            .then(ORDER)
    }

    private fun nearness(p: Program, profile: Profile): Int = when {
        profile.sigungu != null -> regionRank(p)
        p.sigungu != null -> 2
        p.sido != null -> 0
        else -> 1
    }

    /** 이 사업이 내 상황 가운데 하나를 콕 집어 겨냥하는지. */
    fun targetsMe(program: Program, situations: Set<String>): Boolean =
        situations.isNotEmpty() &&
            (program.personTargets.any { it in situations } || program.householdTargets.any { it in situations })

    /** 마감 임박순. 마감일이 없는 것은 뒤에, 같은 날이면 개인만 받는 사업과 동네 사업을 앞에. */
    val ORDER: Comparator<Program> =
        compareBy<Program> { it.deadline == null }
            .thenBy { it.deadline ?: LocalDate.MAX }
            .thenBy { it.alsoForBusiness }
            .thenBy { regionRank(it) }
            .thenBy { it.title }

    private fun regionRank(p: Program): Int = when {
        p.sigungu != null -> 0
        p.sido != null -> 1
        else -> 2
    }

    /** 고른 시·도 안에서, 목록에 실제로 나오는 시·군·구 이름들. */
    fun sigunguOptions(programs: List<Program>, sido: String): List<String> =
        programs.asSequence()
            .filter { it.sido == sido }
            .mapNotNull { it.sigungu }
            .distinct()
            .sorted()
            .toList()

    /** 제목·요약·기관 이름에 검색어가 모두 들어 있는지. */
    fun containsQuery(program: Program, query: String): Boolean {
        val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return true
        val haystack = "${program.title} ${program.summary} ${program.org} ${program.category}"
        return words.all { haystack.contains(it, ignoreCase = true) }
    }
}

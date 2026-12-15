package com.delight.benefitalert.model

import java.time.LocalDate

/**
 * 지원사업 한 건.
 *
 * 긴 본문(지원 대상·내용 등)은 저장할 때 [ProgramJson] 이 길이를 잘라 둡니다.
 * 전체 내용은 [url] 의 공식 페이지에서 보게 합니다.
 */
data class Program(
    val id: String,
    val title: String,
    val summary: String,
    /** 서비스 분야. 예: "주거·자립", "고용·창업". 모르면 빈 문자열. */
    val category: String,
    /** 지원 유형. 예: "현금", "이용권". */
    val supportType: String,
    /** 소관기관 이름. */
    val org: String,
    /** 시·도 정식 이름([Regions.SIDO] 의 값). null 이면 전국 사업. */
    val sido: String?,
    /** 시·군·구 이름. null 이면 그 시·도 전체가 대상. */
    val sigungu: String?,
    /** 대상 나이(만). null 이면 그쪽 제한이 없거나 알 수 없음. */
    val minAge: Int?,
    val maxAge: Int?,
    /** "대학생", "구직자" 같은 대상 특성. */
    val tags: List<String>,
    val target: String,
    val criteria: String,
    val content: String,
    val howToApply: String,
    /** 신청 기한 원문. */
    val periodText: String,
    /** 원문에서 읽어 낸 마감일. 상시 모집이거나 읽지 못했으면 null. */
    val deadline: LocalDate?,
    val contact: String,
    val url: String,
    /** 소관기관 유형("시군구", "중앙행정기관" …). 지역을 다시 판별할 때 씁니다. 내장 예시에는 없습니다. */
    val orgType: String = "",
    /**
     * 이 사업이 겨냥하는 사람 특성([Targets.PERSON] 의 이름). 이 가운데 하나라도 해당해야 대상입니다.
     * 비어 있으면 사람 특성으로는 가리지 않습니다.
     */
    val personTargets: List<String> = emptyList(),
    /** 이 사업이 겨냥하는 가구 특성([Targets.HOUSEHOLD] 의 이름). 뜻은 [personTargets] 와 같습니다. */
    val householdTargets: List<String> = emptyList(),
    /**
     * 개인·가구뿐 아니라 소상공인이나 법인·단체도 받는 사업인지. 한전 고효율 기기 지원처럼 사업자를 주로 겨냥하는
     * 사업이 많아서, 추천순에서는 개인만 받는 사업 뒤에 둡니다.
     */
    val alsoForBusiness: Boolean = false,
    /** 처음 등록된 날. 최신순 정렬에 씁니다. 모르면 null. */
    val registered: LocalDate? = null,
) {
    val isNationwide: Boolean get() = sido == null

    /** 화면에 보여 줄 지역 이름. */
    val regionLabel: String
        get() = when {
            sido == null -> "전국"
            sigungu == null -> Regions.shortName(sido)
            else -> "${Regions.shortName(sido)} $sigungu"
        }

    /** 화면에 보여 줄 나이 조건. 제한이 없으면 null. */
    val ageLabel: String?
        get() = when {
            minAge != null && maxAge != null && minAge == maxAge -> "만 ${minAge}세"
            minAge != null && maxAge != null -> "만 ${minAge}~${maxAge}세"
            minAge != null -> "만 ${minAge}세 이상"
            maxAge != null -> "만 ${maxAge}세 이하"
            else -> null
        }
}

/** 사용자가 입력한 조건. */
data class Profile(
    val birth: LocalDate,
    /** [Regions.SIDO] 의 값. */
    val sido: String,
    /** 고르지 않았으면 null. 그때는 시·도 안의 모든 시·군·구 사업을 보여 줍니다. */
    val sigungu: String?,
    /** 내 상황. [Targets] 의 이름들("구직자", "무주택" …). 아무것도 고르지 않았으면 비어 있습니다. */
    val situations: Set<String> = emptySet(),
)

package com.delight.benefitalert.model

/**
 * 지원사업이 겨냥하는 대상 특성("농업인", "장애인", "다자녀가구" …).
 *
 * 코드는 supportConditions 응답의 필드 이름입니다. 뜻은 2026-12-14 실제 목록에서 그 코드만 Y 인 사업들의
 * 이름을 보고 확인했습니다(JA0313 만 Y → "농촌 폐비닐 수거보상금", JA0414 만 Y → "효도수당" 등).
 * 이름은 사업에도, 사용자가 고른 "내 상황"에도 그대로 저장하므로 바꾸면 저장된 값과 어긋납니다.
 */
object Targets {

    /** 사람에 관한 특성. 화면에 보여 줄 순서입니다. */
    val PERSON: List<Pair<String, String>> = listOf(
        "JA0326" to "근로자",
        "JA0327" to "구직자",
        "JA0320" to "대학생",
        "JA0319" to "고등학생",
        "JA0318" to "중학생",
        "JA0317" to "초등학생",
        "JA0302" to "임산부",
        "JA0303" to "출산·입양",
        "JA0301" to "난임",
        "JA0328" to "장애인",
        "JA0330" to "질병·질환자",
        "JA0329" to "국가보훈대상자",
        "JA0313" to "농업인",
        "JA0314" to "어업인",
        "JA0315" to "축산업인",
        "JA0316" to "임업인",
    )

    /** 가구에 관한 특성. */
    val HOUSEHOLD: List<Pair<String, String>> = listOf(
        "JA0404" to "1인가구",
        "JA0411" to "다자녀가구",
        "JA0412" to "무주택",
        "JA0403" to "한부모·조손",
        "JA0401" to "다문화가족",
        "JA0402" to "북한이탈주민",
        "JA0413" to "신규 전입",
        "JA0414" to "부모 부양 가구",
    )

    /** 이 코드가 Y 이면 그 묶음의 특성이 없는 사람도 대상입니다(= 그 묶음으로는 가리지 않음). */
    const val PERSON_ANYONE = "JA0322"
    const val HOUSEHOLD_ANYONE = "JA0410"

    val PERSON_NAMES: List<String> = PERSON.map { it.second }
    val HOUSEHOLD_NAMES: List<String> = HOUSEHOLD.map { it.second }
}

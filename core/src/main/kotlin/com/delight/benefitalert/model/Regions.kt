package com.delight.benefitalert.model

/**
 * 시·도 이름과, 기관 이름에서 지역을 읽어 내는 규칙.
 *
 * 이름과 규칙은 2026-12-14 에 받은 실제 목록(10,877건)에 맞춘 것입니다.
 * 그 목록에서 광주광역시와 전라남도는 "전남광주통합특별시" 하나로 들어옵니다.
 */
object Regions {

    /** 정식 이름 → 화면에 쓰는 줄인 이름. 순서는 화면에 보여 줄 순서입니다. */
    private val SIDO_SHORT: Map<String, String> = linkedMapOf(
        "서울특별시" to "서울",
        "부산광역시" to "부산",
        "대구광역시" to "대구",
        "인천광역시" to "인천",
        "대전광역시" to "대전",
        "울산광역시" to "울산",
        "세종특별자치시" to "세종",
        "경기도" to "경기",
        "강원특별자치도" to "강원",
        "충청북도" to "충북",
        "충청남도" to "충남",
        "전북특별자치도" to "전북",
        "전남광주통합특별시" to "광주·전남",
        "경상북도" to "경북",
        "경상남도" to "경남",
        "제주특별자치도" to "제주",
    )

    /** 예전 이름이나 달리 적힌 이름 → 정식 이름. */
    private val OLD_NAMES: Map<String, String> = mapOf(
        "강원도" to "강원특별자치도",
        "전라북도" to "전북특별자치도",
        "제주도" to "제주특별자치도",
        "세종시" to "세종특별자치시",
        "전라남도" to "전남광주통합특별시",
        "광주광역시" to "전남광주통합특별시",
    )

    /** 기관 이름 앞에 붙는 두 글자 줄임말 → 정식 이름. "부산시설공단", "전남신용보증재단" 같은 이름에 씁니다. */
    private val PREFIX_SHORT: Map<String, String> = linkedMapOf(
        "서울" to "서울특별시", "부산" to "부산광역시", "대구" to "대구광역시", "인천" to "인천광역시",
        "대전" to "대전광역시", "울산" to "울산광역시", "세종" to "세종특별자치시", "경기" to "경기도",
        "강원" to "강원특별자치도", "충북" to "충청북도", "충남" to "충청남도", "전북" to "전북특별자치도",
        "전남" to "전남광주통합특별시", "광주" to "전남광주통합특별시", "경북" to "경상북도",
        "경남" to "경상남도", "제주" to "제주특별자치도",
    )

    /** 정식 이름과 예전 이름을 긴 것부터. 앞부분 맞추기에 씁니다. */
    private val FULL_NAMES: List<Pair<String, String>> =
        (SIDO_SHORT.keys.map { it to it } + OLD_NAMES.toList()).sortedByDescending { it.first.length }

    /** 기관 이름 앞에 붙는 법인 형태 표기. 지역을 읽기 전에 떼어 냅니다. */
    private val ORG_PREFIXES = listOf("재단법인", "사단법인", "농업회사법인", "주식회사", "(재단)", "(재)", "(사)", "(주)", "재)")

    /** 규칙으로는 틀리게 읽히는 기관. 세종문화회관은 세종시가 아니라 서울시 기관입니다. */
    private val OVERRIDES: Map<String, Region> = mapOf(
        "세종문화회관" to Region("서울특별시", null),
    )

    val SIDO: List<String> = SIDO_SHORT.keys.toList()

    fun shortName(sido: String): String = SIDO_SHORT[sido] ?: sido

    /** 예전 이름으로 저장된 값을 지금 이름으로 바꿉니다. 모르는 이름이면 null. */
    fun canonical(sido: String): String? = when {
        sido in SIDO_SHORT -> sido
        else -> OLD_NAMES[sido]
    }

    data class Region(val sido: String?, val sigungu: String?) {
        companion object {
            val NATIONWIDE = Region(null, null)
        }
    }

    /**
     * 기관 유형과 이름으로 사업 지역을 추정합니다.
     *
     * 시·군·구 이름은 따로 표를 들고 있지 않고, 목록에 나오는 "시군구" 유형 기관의 이름
     * ("경기도 수원시")에서 배웁니다. 그래서 행정구역이 바뀌어도 목록을 따라갑니다.
     *
     * @param sigunguOrgNames 목록에 나오는 "시군구" 유형 기관 이름들
     */
    class Resolver(sigunguOrgNames: Collection<String>) {

        /** 시·도 → 그 안의 시·군·구 이름들(긴 것부터). */
        private val bySido: Map<String, List<String>>

        /** 전국에 하나뿐인 시·군·구 이름 → 시·도. "용산구", "고양시". */
        private val uniqueName: List<Pair<String, String>>

        /** 전국에 하나뿐인 어간 → (시·도, 시·군·구). "고양" → 경기도 고양시, "영등포" → 서울특별시 영등포구. */
        private val uniqueStem: List<Pair<String, Region>>

        init {
            val sidosOfName = HashMap<String, MutableSet<String>>()
            for (org in sigunguOrgNames) {
                val region = splitFullName(org.trim()) ?: continue
                val sigungu = region.sigungu ?: continue
                sidosOfName.getOrPut(sigungu) { HashSet() }.add(region.sido!!)
            }

            val grouped = HashMap<String, MutableList<String>>()
            for ((name, sidos) in sidosOfName) for (sido in sidos) grouped.getOrPut(sido) { ArrayList() }.add(name)
            bySido = grouped.mapValues { (_, names) -> names.sortedByDescending { it.length } }

            uniqueName = sidosOfName.filter { it.value.size == 1 }
                .map { it.key to it.value.first() }
                .sortedByDescending { it.first.length }

            // 어간은 두 글자 이상이고, 시·도 줄임말("광주", "제주")과 겹치지 않으며, 전국에 하나뿐일 때만 씁니다.
            val regionsOfStem = HashMap<String, MutableSet<Region>>()
            for ((name, sidos) in sidosOfName) {
                val stem = stemOf(name) ?: continue
                for (sido in sidos) regionsOfStem.getOrPut(stem) { HashSet() }.add(Region(sido, name))
            }
            uniqueStem = regionsOfStem.filter { it.value.size == 1 && it.key !in PREFIX_SHORT }
                .map { it.key to it.value.first() }
                .sortedByDescending { it.first.length }
        }

        fun infer(orgType: String, orgName: String): Region {
            // 중앙 부처와 전국 단위 공공기관은 이름과 상관없이 전국입니다
            // ("서울지방보훈청", "서울올림픽기념국민체육진흥공단" 같은 이름에 속지 않기 위해).
            if (orgType == TYPE_CENTRAL || orgType == TYPE_PUBLIC) return Region.NATIONWIDE

            val name = stripOrgPrefix(orgName)
            if (name.isEmpty()) return Region.NATIONWIDE
            OVERRIDES[name]?.let { return it }

            // "경기도 수원시", "충청남도천안의료원", "서울특별시교육청"
            for ((written, sido) in FULL_NAMES) {
                if (name.startsWith(written)) {
                    return Region(sido, sigunguAtStart(name.removePrefix(written).trim(), sido))
                }
            }

            // 아래 규칙은 이름만으로 짐작하는 것이라, 지방 기관임이 분명한 유형에만 씁니다.
            if (orgType != TYPE_LOCAL_FUNDED && orgType != TYPE_LOCAL_CORP) return Region.NATIONWIDE

            // "용산구시설관리공단", "남양주시복지재단"
            for ((sigungu, sido) in uniqueName) {
                if (name.startsWith(sigungu)) return Region(sido, sigungu)
            }
            // "부산시설공단", "전남신용보증재단", "서울시복지재단", "부산강서구장학회"
            for ((short, sido) in PREFIX_SHORT) {
                if (name.startsWith(short)) {
                    val rest = name.removePrefix(short).removePrefix("시").removePrefix("도").trim()
                    return Region(sido, sigunguAtStart(rest, sido))
                }
            }
            // "고양산업진흥원", "영등포문화재단"
            for ((stem, region) in uniqueStem) {
                if (name.startsWith(stem)) return region
            }
            // 지역을 읽지 못한 지방 기관은 전국으로 둡니다. 맞는 사업을 숨기는 것보다 덜 나쁜 쪽입니다.
            return Region.NATIONWIDE
        }

        /** [rest] 가 그 시·도의 시·군·구 이름이나 어간으로 시작하면 그 이름. */
        private fun sigunguAtStart(rest: String, sido: String): String? {
            if (rest.isEmpty()) return null
            val names = bySido[sido] ?: return null
            names.firstOrNull { rest.startsWith(it) }?.let { return it }
            return names.firstOrNull { name -> stemOf(name)?.let { rest.startsWith(it) } == true }
        }
    }

    private const val TYPE_CENTRAL = "중앙행정기관"
    private const val TYPE_PUBLIC = "공공기관"
    private const val TYPE_LOCAL_FUNDED = "지방출자_출연기관"
    private const val TYPE_LOCAL_CORP = "지방공기업"

    /** "경기도 수원시" → (경기도, 수원시). 시·도 이름으로 시작하지 않으면 null. */
    private fun splitFullName(name: String): Region? {
        for ((written, sido) in FULL_NAMES) {
            if (name.startsWith(written)) {
                val token = name.removePrefix(written).trim().split(' ').firstOrNull { it.isNotBlank() }
                val sigungu = token?.takeIf { it.length >= 2 && it.last() in "시군구" }
                return Region(sido, sigungu)
            }
        }
        return null
    }

    /** "고양시" → "고양", "영등포구" → "영등포". 어간이 한 글자면("중구") 쓰지 않습니다. */
    private fun stemOf(sigungu: String): String? =
        sigungu.dropLast(1).takeIf { it.length >= 2 && sigungu.last() in "시군구" }

    private fun stripOrgPrefix(orgName: String): String {
        var name = orgName.trim()
        while (true) {
            val prefix = ORG_PREFIXES.firstOrNull { name.startsWith(it) } ?: return name
            name = name.removePrefix(prefix).trim()
        }
    }
}

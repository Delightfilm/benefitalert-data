package com.delight.benefitalert.data

import com.delight.benefitalert.model.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

class RelayFormatTest {

    private fun program(id: String, title: String = "사업 $id", maxAge: Int? = null) = Program(
        id = id, title = title, summary = "요약", category = "생활안정", supportType = "현금", org = "기관",
        sido = null, sigungu = null, minAge = null, maxAge = maxAge, tags = emptyList(), target = "", criteria = "",
        content = "", howToApply = "", periodText = "", deadline = LocalDate.of(2026, 12, 31), contact = "", url = "",
    )

    private val old = listOf(program("a"), program("b"), program("c"), program("d"))
    private val new = listOf(
        program("a"),
        program("b", title = "이름이 바뀐 사업"),
        program("c", maxAge = 39), // 지원조건(나이)만 바뀐 경우
        program("e"),
    )

    @Test
    fun `차이를 구해 적용하면 새 목록이 된다`() {
        val delta = RelayFormat.diff("1", "2", old, new)
        assertEquals(listOf("b", "c", "e"), delta.upsert.map { it.id })
        assertEquals(listOf("d"), delta.remove)
        assertEquals(new.sortedBy { it.id }, RelayFormat.apply(old, delta))
    }

    @Test
    fun `변경분을 글로 썼다가 읽으면 그대로다`() {
        val delta = RelayFormat.diff("202612140500", "202612150500", old, new)
        assertEquals(delta, RelayFormat.readDelta(RelayFormat.writeDelta(delta)))
    }

    @Test
    fun `바뀐 것이 없으면 빈 변경분이다`() {
        val delta = RelayFormat.diff("1", "2", old, old.reversed())
        assertTrue(delta.upsert.isEmpty())
        assertTrue(delta.remove.isEmpty())
    }

    @Test
    fun `meta 를 썼다가 읽으면 그대로다`() {
        val meta = RelayFormat.Meta(
            format = 1,
            version = "202612150503",
            generatedAt = "2026-12-15T05:03:12+09:00",
            count = 9875,
            full = RelayFormat.FileRef("full-202612150503.bin.gz", 2_500_000, "ab".repeat(32)),
            deltas = listOf(
                RelayFormat.DeltaRef("202612140500", "202612150503", RelayFormat.FileRef("delta-202612140500-202612150503.json.gz", 18_000, "cd".repeat(32))),
            ),
            source = "출처",
        )
        assertEquals(meta, RelayFormat.readMeta(RelayFormat.writeMeta(meta)))
    }

    @Test(expected = IOException::class)
    fun `다른 폴더를 가리키는 파일 이름은 받지 않는다`() {
        RelayFormat.readMeta(
            """{"format":1,"version":"1","count":1,"deltas":[],
               "full":{"path":"../../evil.bin.gz","bytes":1,"sha256":"00"}}""",
        )
    }

    @Test(expected = IOException::class)
    fun `깨진 meta 는 IOException 이다`() {
        RelayFormat.readMeta("{\"format\":")
    }
}

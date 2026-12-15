package com.delight.benefitalert.relay

import com.delight.benefitalert.data.ProgramBinary
import com.delight.benefitalert.data.RelayFormat
import com.delight.benefitalert.model.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.zip.GZIPInputStream

class PublisherTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun program(n: Int, title: String = "사업 $n") = Program(
        id = "%06d".format(n), title = title, summary = "", category = "", supportType = "", org = "",
        sido = null, sigungu = null, minAge = null, maxAge = null, tags = emptyList(), target = "", criteria = "",
        content = "", howToApply = "", periodText = "", deadline = LocalDate.of(2026, 12, 31), contact = "", url = "",
    )

    private val base = (1..6000).map { program(it) }
    private val seoul = ZoneId.of("Asia/Seoul")
    private fun day(d: Int) = ZonedDateTime.of(2026, 12, d, 5, 0, 0, 0, seoul)

    private fun readFull(dir: File, meta: RelayFormat.Meta): List<Program> =
        GZIPInputStream(File(dir, "v1/" + meta.full.path).inputStream()).use { ProgramBinary.read(it) }

    private fun readDelta(dir: File, ref: RelayFormat.DeltaRef): RelayFormat.Delta =
        RelayFormat.readDelta(GZIPInputStream(File(dir, "v1/" + ref.file.path).inputStream()).use { String(it.readBytes()) })

    @Test
    fun `처음에는 전체만 올리고, 다음 날부터 변경분이 쌓인다`() {
        val d1 = tmp.newFolder("d1")
        val first = Publisher.publish(base.shuffled(), day(1), null, d1)
        assertEquals("202612010500", first.meta.version)
        assertTrue(first.meta.deltas.isEmpty())
        assertEquals(base, readFull(d1, first.meta))
        assertTrue(File(d1, ".nojekyll").exists())

        // 2일: 한 건 바뀌고, 한 건 없어지고, 한 건 생김
        val day2 = base.filter { it.id != "000002" }.map { if (it.id == "000001") program(1, "바뀐 이름") else it } + program(9001)
        val d2 = tmp.newFolder("d2")
        val second = Publisher.publish(day2, day(2), d1, d2)
        assertEquals(1, second.meta.deltas.size)
        assertEquals(2, second.upserted)
        assertEquals(1, second.removed)
        val delta = readDelta(d2, second.meta.deltas.single())
        assertEquals(readFull(d2, second.meta), RelayFormat.apply(base, delta))

        // 3일: 바뀐 것 없음. 지난 변경분이 함께 옮겨져 1일부터 3일까지 이어진다.
        val d3 = tmp.newFolder("d3")
        val third = Publisher.publish(day2, day(3), d2, d3)
        assertEquals(listOf("202612010500", "202612020500"), third.meta.deltas.map { it.from })
        assertEquals(0, third.upserted + third.removed)
        var list = base
        third.meta.deltas.forEach { list = RelayFormat.apply(list, readDelta(d3, it)) }
        assertEquals(readFull(d3, third.meta), list)
        // 옛 전체 파일은 옮기지 않는다
        assertFalse(File(d3, "v1/" + first.meta.full.path).exists())
    }

    @Test
    fun `sha256 과 크기가 실제 파일과 같다`() {
        val out = tmp.newFolder()
        val meta = Publisher.publish(base, day(1), null, out).meta
        val bytes = File(out, "v1/" + meta.full.path).readBytes()
        assertEquals(bytes.size.toLong(), meta.full.bytes)
        val sha = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        assertEquals(sha, meta.full.sha256)
        assertEquals(meta, RelayFormat.readMeta(File(out, "v1/meta.json").readText()))
    }

    @Test
    fun `변경분은 최근 14개까지만 둔다`() {
        var prev: File? = null
        var last: RelayFormat.Meta? = null
        for (d in 1..17) {
            val out = tmp.newFolder("day$d")
            last = Publisher.publish(base + program(9000 + d), day(d), prev, out).meta
            prev = out
        }
        assertEquals(Publisher.KEEP_DELTAS, last!!.deltas.size)
        assertEquals("202612170500", last.deltas.last().to)
        assertEquals(14, prev!!.resolve("v1").listFiles()!!.count { it.name.startsWith("delta-") })
    }

    @Test(expected = Publisher.Rejected::class)
    fun `너무 적게 받으면 올리지 않는다`() {
        Publisher.publish(base.take(100), day(1), null, tmp.newFolder())
    }

    @Test(expected = Publisher.Rejected::class)
    fun `어제보다 크게 줄면 올리지 않는다`() {
        val d1 = tmp.newFolder()
        Publisher.publish(base + (6001..9000).map { program(it) }, day(1), null, d1)
        Publisher.publish(base, day(2), d1, tmp.newFolder())
    }

    @Test(expected = Publisher.Rejected::class)
    fun `같은 id 가 두 번 나오면 올리지 않는다`() {
        Publisher.publish(base + program(1, "중복"), day(1), null, tmp.newFolder())
    }

    @Test
    fun `로그에 인증키를 남기지 않는다`() {
        assertEquals(
            "열지 못함: https://api.odcloud.kr/x?page=1&serviceKey=***&returnType=JSON",
            scrub("열지 못함: https://api.odcloud.kr/x?page=1&serviceKey=ab%2Bcd%3D%3D&returnType=JSON"),
        )
    }
}

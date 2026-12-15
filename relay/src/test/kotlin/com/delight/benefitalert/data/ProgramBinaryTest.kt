package com.delight.benefitalert.data

import com.delight.benefitalert.model.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate

class ProgramBinaryTest {

    private fun resource(name: String): String =
        javaClass.getResourceAsStream("/gov24/$name")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }

    /** 실제 응답 19건 가운데 개인·가구 대상 17건(자세한 출처는 Gov24MapperTest). */
    private val real: List<Program> = Gov24Mapper.assemble(
        emptyList(),
        Gov24Mapper.parseServices(resource("services.json")).items,
        Gov24Mapper.parseConditions(resource("conditions.json")).items.toMap(),
    )

    /** 값이 비거나 끝에 걸린 경우를 모은 한 건. */
    private val edge = Program(
        id = "x1",
        title = "따옴표\"와 줄바꿈\n, 이모지 🎉",
        summary = "",
        category = "",
        supportType = "현금",
        org = "기관",
        sido = null,
        sigungu = null,
        minAge = 0,
        maxAge = null,
        tags = emptyList(),
        target = "가".repeat(3000),
        criteria = "",
        content = "",
        howToApply = "",
        periodText = "",
        deadline = LocalDate.of(1970, 1, 1),
        contact = "",
        url = "",
        personTargets = listOf("구직자", "장애인"),
        householdTargets = emptyList(),
        alsoForBusiness = true,
        registered = null,
    )

    private fun roundTrip(programs: List<Program>): List<Program> {
        val out = ByteArrayOutputStream()
        ProgramBinary.write(programs, out)
        return ProgramBinary.read(ByteArrayInputStream(out.toByteArray()))
    }

    @Test
    fun `썼다가 읽으면 그대로다`() {
        assertEquals(17, real.size)
        val all = real + edge
        assertEquals(all, roundTrip(all))
    }

    @Test
    fun `빈 목록도 그대로다`() {
        assertTrue(roundTrip(emptyList()).isEmpty())
    }

    @Test(expected = IOException::class)
    fun `다른 형식의 파일은 읽지 않는다`() {
        ProgramBinary.read(ByteArrayInputStream("{\"id\":\"1\"}\n".toByteArray()))
    }

    @Test(expected = IOException::class)
    fun `중간에 끊긴 파일은 읽지 않는다`() {
        val out = ByteArrayOutputStream()
        ProgramBinary.write(real, out)
        val bytes = out.toByteArray()
        ProgramBinary.read(ByteArrayInputStream(bytes.copyOf(bytes.size / 2)))
    }
}

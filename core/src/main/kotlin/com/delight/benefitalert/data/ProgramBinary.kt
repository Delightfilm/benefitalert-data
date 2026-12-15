package com.delight.benefitalert.data

import com.delight.benefitalert.model.Program
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/**
 * 기기에 저장해 두는 목록의 형식. 한 건씩 정해진 순서로 값을 이어 적습니다.
 *
 * 같은 목록(약 1만 건)을 JSON 줄([ProgramJson])로 읽으면 앱을 켤 때마다 1초 넘게 걸려서, 이 형식으로 바꿨습니다.
 * 받아 온 목록을 저장할 때만 씁니다. 앱에 넣어 두는 예시 목록은 사람이 고치기 쉬운 JSON 줄 그대로 둡니다.
 *
 * [Program] 에 항목을 더하면 [VERSION] 을 올리고 [write] 와 [read] 를 같은 순서로 고칩니다.
 * 버전이 다른 파일은 읽지 않고([IOException]) 새로 받아 오게 합니다.
 */
object ProgramBinary {

    private const val MAGIC = 0x42414C54 // "BALT"
    const val VERSION = 1

    private const val NO_INT = Int.MIN_VALUE
    private const val NO_DATE = Long.MIN_VALUE
    private const val NO_TEXT = -1

    fun write(programs: List<Program>, out: OutputStream) {
        val d = DataOutputStream(BufferedOutputStream(out, BUFFER))
        d.writeInt(MAGIC)
        d.writeInt(VERSION)
        d.writeInt(programs.size)
        for (p in programs) {
            d.text(p.id)
            d.text(p.title)
            d.text(p.summary)
            d.text(p.category)
            d.text(p.supportType)
            d.text(p.org)
            d.text(p.sido)
            d.text(p.sigungu)
            d.writeInt(p.minAge ?: NO_INT)
            d.writeInt(p.maxAge ?: NO_INT)
            d.texts(p.tags)
            d.text(p.target)
            d.text(p.criteria)
            d.text(p.content)
            d.text(p.howToApply)
            d.text(p.periodText)
            d.writeLong(p.deadline?.toEpochDay() ?: NO_DATE)
            d.text(p.contact)
            d.text(p.url)
            d.text(p.orgType)
            d.texts(p.personTargets)
            d.texts(p.householdTargets)
            d.writeBoolean(p.alsoForBusiness)
            d.writeLong(p.registered?.toEpochDay() ?: NO_DATE)
        }
        d.flush()
    }

    @Throws(IOException::class)
    fun read(input: InputStream): List<Program> {
        val r = Reader(DataInputStream(BufferedInputStream(input, BUFFER)))
        if (r.d.readInt() != MAGIC) throw IOException("목록 파일 형식이 아닙니다.")
        val version = r.d.readInt()
        if (version != VERSION) throw IOException("목록 파일 버전이 다릅니다: $version")
        val count = r.d.readInt()
        if (count !in 0..MAX_PROGRAMS) throw IOException("목록 파일이 손상됐습니다.")
        val result = ArrayList<Program>(count)
        repeat(count) {
            result += Program(
                id = r.text(),
                title = r.text(),
                summary = r.text(),
                category = r.shared(),
                supportType = r.shared(),
                org = r.shared(),
                sido = r.sharedOrNull(),
                sigungu = r.sharedOrNull(),
                minAge = r.d.readInt().takeIf { it != NO_INT },
                maxAge = r.d.readInt().takeIf { it != NO_INT },
                tags = r.sharedList(),
                target = r.text(),
                criteria = r.text(),
                content = r.text(),
                howToApply = r.text(),
                periodText = r.text(),
                deadline = r.date(),
                contact = r.text(),
                url = r.text(),
                orgType = r.shared(),
                personTargets = r.sharedList(),
                householdTargets = r.sharedList(),
                alsoForBusiness = r.d.readBoolean(),
                registered = r.date(),
            )
        }
        return result
    }

    private fun DataOutputStream.text(s: String?) {
        if (s == null) {
            writeInt(NO_TEXT)
            return
        }
        val bytes = s.toByteArray(Charsets.UTF_8)
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataOutputStream.texts(list: List<String>) {
        writeInt(list.size)
        list.forEach { text(it) }
    }

    /** 읽는 동안 쓰는 버퍼와, 자주 되풀이되는 짧은 값(기관·지역·분야 이름)을 한 객체로 묶어 두는 곳. */
    private class Reader(val d: DataInputStream) {
        private var buf = ByteArray(4096)
        private val pool = HashMap<String, String>()

        fun textOrNull(): String? {
            val n = d.readInt()
            if (n == NO_TEXT) return null
            // 손상된 파일의 엉뚱한 길이로 큰 배열을 만들다 앱이 죽지 않게 막습니다.
            if (n !in 0..MAX_TEXT_BYTES) throw IOException("목록 파일이 손상됐습니다.")
            if (n > buf.size) buf = ByteArray(maxOf(n, buf.size * 2))
            d.readFully(buf, 0, n)
            return String(buf, 0, n, Charsets.UTF_8)
        }

        fun text(): String = textOrNull() ?: ""

        fun sharedOrNull(): String? = textOrNull()?.let { pool.getOrPut(it) { it } }

        fun shared(): String = sharedOrNull() ?: ""

        fun sharedList(): List<String> {
            val n = d.readInt()
            if (n !in 0..MAX_LIST) throw IOException("목록 파일이 손상됐습니다.")
            if (n == 0) return emptyList()
            return List(n) { shared() }
        }

        fun date(): LocalDate? = d.readLong().takeIf { it != NO_DATE }?.let(LocalDate::ofEpochDay)
    }

    private const val BUFFER = 64 * 1024

    // 실제 값보다 넉넉한 한도. 지금 목록은 약 1만 건이고, 긴 글은 저장 전에 700자 안팎으로 자릅니다.
    private const val MAX_PROGRAMS = 1_000_000
    private const val MAX_TEXT_BYTES = 1 shl 20
    private const val MAX_LIST = 1_000
}

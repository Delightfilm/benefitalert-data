package com.delight.benefitalert.relay

import com.delight.benefitalert.data.ProgramBinary
import com.delight.benefitalert.data.RelayFormat
import com.delight.benefitalert.model.Program
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.security.DigestOutputStream
import java.security.MessageDigest
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * 받아 온 목록을 GitHub Pages 에 올릴 파일들로 씁니다.
 *
 * [prevDir] 는 지금 게시돼 있는 파일(gh-pages 브랜치)이고, [outDir] 는 새로 게시할 파일을 쓸 빈 폴더입니다.
 * 어제 전체 목록과 비교해 변경분을 만들고, 지난 변경분은 [KEEP_DELTAS] 개까지 옮겨 담습니다.
 */
object Publisher {

    const val KEEP_DELTAS = 14

    /** 이보다 적게 받았으면 원본이 잘못 온 것으로 보고 올리지 않습니다. 2026-12 기준 약 9,900건입니다. */
    const val MIN_COUNT = 5_000

    /** 어제보다 이만큼 넘게 줄었으면 올리지 않습니다. */
    const val MAX_SHRINK = 0.2

    /** 하루에 이만큼 넘게 바뀌면 경고만 남깁니다. */
    const val WARN_CHANGES = 2_000

    const val SOURCE = "행정안전부 「대한민국 공공서비스(혜택) 정보」, 공공데이터포털 (https://www.data.go.kr/data/15113968/openapi.do)"

    private val VERSION = DateTimeFormatter.ofPattern("yyyyMMddHHmm")

    data class Result(val meta: RelayFormat.Meta, val upserted: Int, val removed: Int, val warnings: List<String>)

    class Rejected(message: String) : IOException(message)

    @Throws(IOException::class)
    fun publish(programs: List<Program>, now: ZonedDateTime, prevDir: File?, outDir: File): Result {
        val list = programs.sortedBy { it.id }
        val previous = prevDir?.let(::readPrevious)
        check(list, previous?.programs)

        val version = VERSION.format(now)
        if (previous != null && previous.meta.version >= version) {
            throw Rejected("게시된 버전(${previous.meta.version})보다 새 버전($version)이 늦지 않습니다.")
        }

        val dir = File(outDir, RelayFormat.DIR).apply { mkdirs() }
        val full = writeGzip(dir, "full-$version.bin.gz") { ProgramBinary.write(list, it) }

        val warnings = ArrayList<String>()
        var deltas = emptyList<RelayFormat.DeltaRef>()
        var upserted = list.size
        var removed = 0
        if (previous != null) {
            val delta = RelayFormat.diff(previous.meta.version, version, previous.programs, list)
            upserted = delta.upsert.size
            removed = delta.remove.size
            if (upserted + removed > WARN_CHANGES) warnings += "하루 변경이 ${upserted + removed}건입니다."
            val name = "delta-${previous.meta.version}-$version.json.gz"
            val file = writeGzip(dir, name) { it.write(RelayFormat.writeDelta(delta).toByteArray(Charsets.UTF_8)) }
            // 지난 변경분은 파일이 실제로 있는 것만, 끊김 없이 이어지는 것만 옮깁니다.
            val carried = carryOver(previous, File(prevDir, RelayFormat.DIR), dir, KEEP_DELTAS - 1)
            deltas = carried + RelayFormat.DeltaRef(previous.meta.version, version, file)
        } else {
            warnings += "게시된 이전 목록이 없어 변경분 없이 전체만 올립니다."
        }

        val meta = RelayFormat.Meta(
            format = RelayFormat.FORMAT,
            version = version,
            generatedAt = now.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME),
            count = list.size,
            full = full,
            deltas = deltas,
            source = SOURCE,
        )
        File(dir, RelayFormat.META).writeText(RelayFormat.writeMeta(meta), Charsets.UTF_8)
        File(outDir, ".nojekyll").writeText("")
        File(outDir, "index.html").writeText(INDEX_HTML, Charsets.UTF_8)
        return Result(meta, upserted, removed, warnings)
    }

    private fun check(list: List<Program>, previous: List<Program>?) {
        if (list.size < MIN_COUNT) throw Rejected("받은 사업이 ${list.size}건뿐입니다(최소 $MIN_COUNT).")
        val dupes = list.groupingBy { it.id }.eachCount().filterValues { it > 1 }.keys
        if (dupes.isNotEmpty()) throw Rejected("같은 id 가 두 번 나옵니다: ${dupes.take(5)}")
        if (previous != null && list.size < previous.size * (1 - MAX_SHRINK)) {
            throw Rejected("어제 ${previous.size}건에서 ${list.size}건으로 너무 많이 줄었습니다.")
        }
    }

    private class Previous(val meta: RelayFormat.Meta, val programs: List<Program>)

    /** 게시된 목록을 읽습니다. 없거나 형식이 다르거나 깨졌으면 null(처음 올리는 것처럼 다룹니다). */
    private fun readPrevious(prevDir: File): Previous? {
        val dir = File(prevDir, RelayFormat.DIR)
        val metaFile = File(dir, RelayFormat.META)
        if (!metaFile.exists()) return null
        return try {
            val meta = RelayFormat.readMeta(metaFile.readText(Charsets.UTF_8))
            if (meta.format != RelayFormat.FORMAT) return null
            val programs = GZIPInputStream(File(dir, meta.full.path).inputStream()).use { ProgramBinary.read(it) }
            Previous(meta, programs)
        } catch (e: Exception) {
            System.err.println("이전 목록을 읽지 못해 처음부터 올립니다: ${e.message}")
            null
        }
    }

    /** 가장 최근 것부터 [limit] 개까지, 끊김 없이 이어지는 것만 옮깁니다. 목록에 없는 파일은 옮기지 않습니다. */
    private fun carryOver(previous: Previous, from: File, to: File, limit: Int): List<RelayFormat.DeltaRef> {
        val kept = ArrayList<RelayFormat.DeltaRef>()
        for (d in previous.meta.deltas.asReversed()) {
            if (kept.size >= limit) break
            val expectedTo = kept.lastOrNull()?.from ?: previous.meta.version
            val src = File(from, d.file.path)
            if (d.to != expectedTo || !src.exists()) break
            src.copyTo(File(to, d.file.path), overwrite = true)
            kept += d
        }
        return kept.asReversed()
    }

    private fun writeGzip(dir: File, name: String, body: (OutputStream) -> Unit): RelayFormat.FileRef {
        val file = File(dir, name)
        val digest = MessageDigest.getInstance("SHA-256")
        DigestOutputStream(file.outputStream(), digest).use { out ->
            GZIPOutputStream(out).use { gz -> body(gz) }
        }
        val sha = digest.digest().joinToString("") { "%02x".format(it) }
        return RelayFormat.FileRef(name, file.length(), sha)
    }

    private val INDEX_HTML = """
        <!DOCTYPE html>
        <html lang="ko"><head><meta charset="utf-8"><title>혜택알리미 자료</title></head>
        <body>
        <p>안드로이드 앱 "혜택알리미"가 받아 가는 지원사업 목록 파일입니다. 사람이 보는 페이지가 아닙니다.</p>
        <p>원본: $SOURCE. 하루에 한 번 받아 앱이 쓰는 형식으로 바꿔 올립니다.</p>
        </body></html>
    """.trimIndent()
}

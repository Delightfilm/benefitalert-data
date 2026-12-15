package com.delight.benefitalert.data

import com.delight.benefitalert.model.Program
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * 중계 서버(GitHub Pages)에 올리는 파일의 형식. 중계 작업이 쓰고 앱이 읽습니다.
 *
 * ```
 * v1/meta.json                       앱이 먼저 보는 작은 파일 ([Meta])
 * v1/full-<version>.bin.gz           전체 목록 ([ProgramBinary] 를 gzip)
 * v1/delta-<from>-<to>.json.gz       한 번 사이에 바뀐 몫 ([Delta] 를 gzip)
 * ```
 *
 * [ProgramBinary.VERSION] 이나 [ProgramJson] 의 항목이 바뀌면 [FORMAT] 을 올리고 새 폴더(v2/)에 올립니다.
 * 옛 앱이 남아 있는 동안은 옛 폴더도 함께 올립니다.
 */
object RelayFormat {

    const val FORMAT = 1
    const val DIR = "v$FORMAT"
    const val META = "meta.json"

    data class FileRef(val path: String, val bytes: Long, val sha256: String)

    data class DeltaRef(val from: String, val to: String, val file: FileRef)

    /**
     * @param version 이 목록을 만든 시각(KST, "yyyyMMddHHmm"). 앱이 자기 목록의 버전과 비교합니다.
     * @param generatedAt 같은 시각의 ISO-8601 표기. 화면에 "자료 기준 시각"으로 보여 줍니다.
     * @param deltas 오래된 것부터. 마지막 것의 [DeltaRef.to] 가 [version] 입니다.
     */
    data class Meta(
        val format: Int,
        val version: String,
        val generatedAt: String,
        val count: Int,
        val full: FileRef,
        val deltas: List<DeltaRef>,
        val source: String,
    )

    /** [from] 버전 목록에 적용하면 [to] 버전 목록이 됩니다. */
    data class Delta(val from: String, val to: String, val upsert: List<Program>, val remove: List<String>)

    fun writeMeta(m: Meta): String = JSONObject().apply {
        put("format", m.format)
        put("version", m.version)
        put("generatedAt", m.generatedAt)
        put("count", m.count)
        put("full", fileJson(m.full))
        put("deltas", JSONArray().apply {
            m.deltas.forEach { d -> put(fileJson(d.file).put("from", d.from).put("to", d.to)) }
        })
        put("source", m.source)
    }.toString(2)

    @Throws(IOException::class)
    fun readMeta(text: String): Meta = parse {
        val o = JSONObject(text)
        val deltas = o.optJSONArray("deltas") ?: JSONArray()
        Meta(
            format = o.getInt("format"),
            version = o.getString("version"),
            generatedAt = o.optString("generatedAt"),
            count = o.getInt("count"),
            full = file(o.getJSONObject("full")),
            deltas = List(deltas.length()) { i ->
                val d = deltas.getJSONObject(i)
                DeltaRef(d.getString("from"), d.getString("to"), file(d))
            },
            source = o.optString("source"),
        )
    }

    fun writeDelta(d: Delta): String = JSONObject().apply {
        put("from", d.from)
        put("to", d.to)
        put("upsert", JSONArray().apply { d.upsert.forEach { put(ProgramJson.toJson(it)) } })
        put("remove", JSONArray(d.remove))
    }.toString()

    @Throws(IOException::class)
    fun readDelta(text: String): Delta = parse {
        val o = JSONObject(text)
        val upsert = o.getJSONArray("upsert")
        val remove = o.getJSONArray("remove")
        Delta(
            from = o.getString("from"),
            to = o.getString("to"),
            upsert = List(upsert.length()) { i ->
                ProgramJson.fromJson(upsert.getJSONObject(i)) ?: throw IOException("변경분에 읽지 못한 사업이 있습니다.")
            },
            remove = List(remove.length()) { remove.getString(it) },
        )
    }

    /** 두 목록의 차이. 내용이 하나라도 다르면(지원조건만 바뀐 경우도) 바뀐 것으로 봅니다. */
    fun diff(from: String, to: String, old: List<Program>, new: List<Program>): Delta {
        val before = old.associateBy { it.id }
        val after = new.associateBy { it.id }
        return Delta(
            from = from,
            to = to,
            upsert = new.filter { before[it.id] != it }.sortedBy { it.id },
            remove = old.map { it.id }.filter { it !in after }.distinct().sorted(),
        )
    }

    /** [base] 에 [delta] 를 적용합니다. 결과는 중계 서버의 전체 목록과 같은 순서(id 순)입니다. */
    fun apply(base: List<Program>, delta: Delta): List<Program> {
        val byId = LinkedHashMap<String, Program>(base.size + delta.upsert.size)
        base.forEach { byId[it.id] = it }
        delta.remove.forEach { byId.remove(it) }
        delta.upsert.forEach { byId[it.id] = it }
        return byId.values.sortedBy { it.id }
    }

    private fun fileJson(f: FileRef): JSONObject =
        JSONObject().put("path", f.path).put("bytes", f.bytes).put("sha256", f.sha256)

    private fun file(o: JSONObject): FileRef {
        val path = o.getString("path")
        // 파일 이름만 받습니다. 다른 폴더나 다른 서버를 가리키는 값은 받지 않습니다.
        if (!SAFE_NAME.matches(path)) throw IOException("파일 이름이 올바르지 않습니다: $path")
        return FileRef(path, o.getLong("bytes"), o.getString("sha256"))
    }

    private val SAFE_NAME = Regex("""[A-Za-z0-9._-]+""")

    private inline fun <T> parse(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw e
    } catch (e: Exception) {
        throw IOException("중계 파일을 읽지 못했습니다.", e)
    }
}

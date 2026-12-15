package com.delight.benefitalert.relay

import com.delight.benefitalert.data.Gov24Client
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.system.exitProcess

/**
 * 하루 한 번 GitHub Actions 가 실행합니다.
 *
 * ```
 * GOV24_SERVICE_KEY=… relay --prev <게시된 파일 폴더> --out <새로 쓸 빈 폴더>
 * ```
 * 실패하면 0이 아닌 값으로 끝나고, 워크플로는 아무것도 올리지 않습니다(어제 자료가 그대로 남습니다).
 */
fun main(args: Array<String>) {
    val options = args.toList().chunked(2).associate { (k, v) -> k to v }
    val out = options["--out"]?.let(::File) ?: fail("--out 이 필요합니다.")
    val prev = options["--prev"]?.let(::File)?.takeIf { it.isDirectory }
    val key = System.getenv("GOV24_SERVICE_KEY")?.trim().orEmpty()
    if (key.isEmpty()) fail("GOV24_SERVICE_KEY 가 비어 있습니다.")

    try {
        val started = System.currentTimeMillis()
        val programs = Gov24Client(key).fetchAll()
        println("받음: ${programs.size}건 (${(System.currentTimeMillis() - started) / 1000}초)")

        val result = Publisher.publish(programs, ZonedDateTime.now(ZoneId.of("Asia/Seoul")), prev, out)
        val m = result.meta
        println("버전 ${m.version}: 전체 ${m.count}건, 바뀜 ${result.upserted}건, 없어짐 ${result.removed}건")
        println("전체 파일 ${m.full.path} ${m.full.bytes / 1024}KB, 변경분 ${m.deltas.size}개 보관")
        result.warnings.forEach { println("::warning::" + scrub(it)) }
    } catch (e: Exception) {
        val causes = generateSequence<Throwable>(e) { it.cause }.joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message}" }
        fail(causes)
    }
}

/**
 * GitHub 은 비밀값을 로그에서 가려 주지만, 비밀값 그대로의 글자만 가립니다. URL 인코딩된 키가 예외 메시지의
 * 주소에 섞여 나올 수 있으므로 여기서 지웁니다.
 */
internal fun scrub(text: String): String = text.replace(Regex("""serviceKey=[^&\s"']*"""), "serviceKey=***")

private fun fail(message: String): Nothing {
    System.err.println("::error::" + scrub(message))
    exitProcess(1)
}

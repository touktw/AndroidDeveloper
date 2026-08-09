package com.touktw.devtool.feature.logcat

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job

interface LogcatReader {
    /** 호출한 쪽이 IO 디스패처에서 collect해야 한다 — 내부가 블로킹 read 루프다. */
    fun start(): Flow<LogLine>
}

class AndroidLogcatReader : LogcatReader {
    override fun start(): Flow<LogLine> = flow {
        val process = ProcessBuilder("logcat", "-v", "threadtime")
            .redirectErrorStream(true)
            .start()
        // readLine()은 블로킹 호출이라 코루틴 취소만으로는 중간에 끊을 수 없다. 코루틴의
        // Job이 끝나는 즉시(취소 포함) process.destroy()가 실행되도록 등록해두면, 자식
        // 프로세스가 종료되면서 파이프의 쓰기 쪽이 닫히고 블로킹 중이던 readLine()은
        // IOException이 아니라 EOF(null)를 반환하며 풀려난다 - 그래서 루프를 끝내는 건
        // 아래 `?: break`이다. Runtime.exec 기반 블로킹 루프를 취소 가능하게 만드는
        // 표준 패턴이다.
        currentCoroutineContext().job.invokeOnCompletion { process.destroy() }

        val bufferedReader = process.inputStream.bufferedReader()
        try {
            while (true) {
                val raw = bufferedReader.readLine() ?: break
                parseLogcatLine(raw)?.let { emit(it) }
            }
        } finally {
            process.destroy()
        }
    }
}

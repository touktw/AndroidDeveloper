package com.touktw.devtool.feature.librarysearch

// Maven 버전은 semver가 아니라 자유 문자열이라("1.2.3", "1.0.0-alpha01", "8.1") 자릿수를
// 숫자로 비교하고, "-"/"+" 뒤 프리릴리즈 접미사는 접미사가 없는(정식 릴리스) 쪽을 항상
// 더 높은 버전으로 취급한다. 접미사가 둘 다 있으면 문자열 사전순으로 비교한다
// (alpha < beta 정도의 대소 관계만 필요, 완전한 semver pre-release 규칙까지는 다루지 않음).
object VersionComparator : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        val (coreA, suffixA) = splitCoreAndSuffix(a)
        val (coreB, suffixB) = splitCoreAndSuffix(b)

        val coreCmp = compareCore(coreA, coreB)
        if (coreCmp != 0) return coreCmp

        return when {
            suffixA == null && suffixB == null -> 0
            suffixA == null -> 1
            suffixB == null -> -1
            else -> suffixA.compareTo(suffixB)
        }
    }

    private fun splitCoreAndSuffix(version: String): Pair<List<String>, String?> {
        val separatorIndex = version.indexOfFirst { it == '-' || it == '+' }
        if (separatorIndex == -1) {
            return version.split('.').filter { it.isNotEmpty() } to null
        }
        val core = version.substring(0, separatorIndex).split('.').filter { it.isNotEmpty() }
        val suffix = version.substring(separatorIndex + 1)
        return core to suffix
    }

    private fun compareCore(a: List<String>, b: List<String>): Int {
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val segA = a.getOrNull(i)?.toLongOrNull() ?: 0L
            val segB = b.getOrNull(i)?.toLongOrNull() ?: 0L
            val cmp = segA.compareTo(segB)
            if (cmp != 0) return cmp
        }
        return 0
    }
}

/**
 * 가장 높은 버전을 고른다.
 *
 * 호출자는 비어 있지 않은 목록을 넘겨야 한다(현재 유일한 호출 경로인
 * [parseGroupIndex]는 versions가 빈 artifact를 이미 걸러낸다). 이 전제가 깨지면
 * `maxWith`가 던지는 NoSuchElementException 대신 원인이 드러나는 메시지로 실패시킨다.
 */
fun latestOf(versions: List<String>): String {
    require(versions.isNotEmpty()) { "latestOf에 빈 버전 목록이 전달됨" }
    return versions.maxWith(VersionComparator)
}

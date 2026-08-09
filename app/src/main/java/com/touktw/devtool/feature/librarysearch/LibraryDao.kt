package com.touktw.devtool.feature.librarysearch

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

private const val LIKE_ESCAPE_CHAR = "\\"

/**
 * LIKE 패턴 안에서 특수 문자로 해석되는 `%`/`_`(그리고 escape 문자 자신)를 이스케이프한다.
 *
 * 사용자가 입력한 문자열을 그대로 `LIKE '%' || :query || '%'`에 바인딩하면 `%`/`_`가
 * 와일드카드로 동작해 의도하지 않은 결과가 나온다. 이 함수로 감싼 값은 반드시
 * `ESCAPE '\'` 절이 붙은 쿼리에만 바인딩해야 한다.
 */
internal fun String.escapeLikeArgument(): String = this
    .replace(LIKE_ESCAPE_CHAR, LIKE_ESCAPE_CHAR + LIKE_ESCAPE_CHAR)
    .replace("%", LIKE_ESCAPE_CHAR + "%")
    .replace("_", LIKE_ESCAPE_CHAR + "_")

@Dao
interface LibraryDao {
    /** [escapedQuery]는 [escapeLikeArgument]를 거친 값이어야 한다. */
    @Query(
        "SELECT * FROM library WHERE groupId LIKE '%' || :escapedQuery || '%' ESCAPE '\\' " +
            "OR artifactId LIKE '%' || :escapedQuery || '%' ESCAPE '\\' ORDER BY artifactId LIMIT 50"
    )
    fun search(escapedQuery: String): Flow<List<LibraryEntity>>

    @Upsert
    suspend fun upsertAll(items: List<LibraryEntity>)
}

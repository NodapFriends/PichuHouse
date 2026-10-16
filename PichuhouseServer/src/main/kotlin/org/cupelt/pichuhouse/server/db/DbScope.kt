package org.cupelt.pichuhouse.server.db

import java.sql.Connection
import java.sql.ResultSet
import java.sql.Statement

/**
 * DB 작업용 스코프. [Database.async] 블록의 receiver 로만 주어진다.
 *
 * 생성자가 internal 이고 쿼리 함수가 전부 여기에만 있으므로,
 * 서버 스레드에서 DB 를 직접 호출하는 코드는 컴파일되지 않는다.
 * 블록 안에서 하나의 커넥션을 계속 사용하며, 블록이 끝나면 풀에 반납된다.
 */
class DbScope internal constructor(private val conn: Connection) {

    fun <T> query(sql: String, vararg params: Any?, mapper: (ResultSet) -> T): List<T> =
        conn.prepareStatement(sql).use { stmt ->
            stmt.bind(*params).executeQuery().use { rs ->
                buildList { while (rs.next()) add(mapper(rs)) }
            }
        }

    fun <T> queryOne(sql: String, vararg params: Any?, mapper: (ResultSet) -> T): T? =
        query(sql, *params, mapper = mapper).firstOrNull()

    /** INSERT/UPDATE/DELETE/DDL. 영향받은 행 수를 돌려준다. */
    fun update(sql: String, vararg params: Any?): Int =
        conn.prepareStatement(sql).use { it.bind(*params).executeUpdate() }

    /** INSERT 후 자동 생성된 키(AUTO_INCREMENT)를 돌려준다. */
    fun insert(sql: String, vararg params: Any?): Long? =
        conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
            stmt.bind(*params).executeUpdate()
            stmt.generatedKeys.use { keys -> if (keys.next()) keys.getLong(1) else null }
        }

    /** 하나의 트랜잭션으로 실행한다. 예외가 나면 전부 롤백된다. */
    fun <T> transaction(block: DbScope.() -> T): T {
        val previous = conn.autoCommit
        conn.autoCommit = false
        return try {
            block().also { conn.commit() }
        } catch (e: Throwable) {
            conn.rollback()
            throw e
        } finally {
            conn.autoCommit = previous
        }
    }
}

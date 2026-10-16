package org.cupelt.pichuhouse.server.db

import org.cupelt.pichuhouse.server.db.tables.PlayerDataTable

/**
 * 테이블 하나의 이름과 스키마. 각 테이블 클래스의 companion object 로 둔다.
 * [Tables.all] 에 추가하면 서버 시작 시 자동으로 생성된다.
 */
abstract class TableDefinition(val name: String) {
    /** `CREATE TABLE IF NOT EXISTS ...` 문. 테이블 이름은 [name] 을 쓴다. */
    abstract val schema: String
}

/**
 * 테이블 모듈 기반 클래스. 그 테이블을 다루는 쿼리 함수들을 여기에 둔다.
 *
 * [DbScope] 가 있어야만 만들 수 있으므로 [Database.async] 블록 밖에서는 쓸 수 없다.
 *
 * ```kotlin
 * class FooTable(db: DbScope) : Table(db) {
 *     companion object : TableDefinition("pichuhouse_foo") {
 *         override val schema = "CREATE TABLE IF NOT EXISTS $name (...)"
 *     }
 *     fun find(id: Int) = db.queryOne("SELECT * FROM $name WHERE id = ?", id) { ... }
 * }
 * val DbScope.foo get() = FooTable(this)
 * ```
 */
abstract class Table(protected val db: DbScope)

object Tables {
    /** 서버 시작 시 생성할 테이블 목록. 새 테이블은 여기에 한 줄 추가. */
    val all: List<TableDefinition> = listOf(
        PlayerDataTable,
    )
}

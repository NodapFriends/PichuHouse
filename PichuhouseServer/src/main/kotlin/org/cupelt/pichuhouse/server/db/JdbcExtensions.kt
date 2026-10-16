package org.cupelt.pichuhouse.server.db

import java.sql.PreparedStatement
import java.sql.ResultSet
import java.sql.Timestamp
import java.sql.Types
import java.time.Instant
import java.util.UUID

/**
 * `?` 자리에 순서대로 값을 넣는다.
 * UUID 는 36자 문자열(CHAR(36)), Enum 은 이름(VARCHAR), Instant 는 TIMESTAMP 로 저장한다.
 */
fun PreparedStatement.bind(vararg params: Any?): PreparedStatement {
    params.forEachIndexed { i, value ->
        val index = i + 1
        when (value) {
            null -> setNull(index, Types.NULL)
            is Int -> setInt(index, value)
            is Long -> setLong(index, value)
            is Double -> setDouble(index, value)
            is Float -> setFloat(index, value)
            is Boolean -> setBoolean(index, value)
            is String -> setString(index, value)
            is UUID -> setString(index, value.toString())
            is Instant -> setTimestamp(index, Timestamp.from(value))
            is ByteArray -> setBytes(index, value)
            is Enum<*> -> setString(index, value.name)
            else -> setObject(index, value)
        }
    }
    return this
}

fun ResultSet.getUUID(column: String): UUID? = getString(column)?.let(UUID::fromString)

fun ResultSet.getInstant(column: String): Instant? = getTimestamp(column)?.toInstant()

package org.cupelt.pichuhouse.server.db.tables

import org.cupelt.pichuhouse.server.db.DbScope
import org.cupelt.pichuhouse.server.db.Table
import org.cupelt.pichuhouse.server.db.TableDefinition
import java.util.UUID

/**
 * 플레이어별 데이터 (지금은 잔액).
 *
 * ```kotlin
 * Database.async { playerData.getBalance(uuid) }
 * ```
 */
class PlayerDataTable(db: DbScope) : Table(db) {
    companion object : TableDefinition("pichuhouse_player_data") {
        override val schema = """
            CREATE TABLE IF NOT EXISTS $name (
                uuid       CHAR(36)    PRIMARY KEY,
                name       VARCHAR(16) NOT NULL,
                balance    BIGINT      NOT NULL DEFAULT 0,
                updated_at TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
            )
        """.trimIndent()
    }

    /** 행이 없으면 만들고, 있으면 닉네임만 갱신한다. */
    fun ensure(uuid: UUID, playerName: String) {
        db.update(
            "INSERT INTO $name (uuid, name) VALUES (?, ?) ON DUPLICATE KEY UPDATE name = ?",
            uuid, playerName, playerName,
        )
    }

    /** 행이 없으면 0 */
    fun getBalance(uuid: UUID): Long =
        db.queryOne("SELECT balance FROM $name WHERE uuid = ?", uuid) { it.getLong(1) } ?: 0L

    /**
     * 잔액이 충분할 때만 [amount] 를 뺀다. 확인과 차감을 한 문장으로 하므로
     * 요청이 동시에 와도 잔액이 음수가 되지 않는다.
     * @return 차감에 성공하면 true
     */
    fun withdraw(uuid: UUID, amount: Long): Boolean {
        require(amount >= 0) { "amount must be >= 0" }
        return db.update(
            "UPDATE $name SET balance = balance - ? WHERE uuid = ? AND balance >= ?",
            amount, uuid, amount,
        ) == 1
    }

    fun deposit(uuid: UUID, amount: Long) {
        require(amount >= 0) { "amount must be >= 0" }
        db.update("UPDATE $name SET balance = balance + ? WHERE uuid = ?", amount, uuid)
    }
}

/** `Database.async { playerData.xxx() }` 로 쓰기 위한 진입점 */
val DbScope.playerData: PlayerDataTable get() = PlayerDataTable(this)

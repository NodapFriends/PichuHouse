package org.cupelt.pichuhouse.server.db

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import net.minecraft.server.MinecraftServer
import org.cupelt.pichuhouse.server.PichuhouseServer
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * MySQL/MariaDB 커넥션 풀.
 *
 * 쿼리는 [async] 블록 안([DbScope])에서만 실행할 수 있다. 블록은 DB 전용 스레드에서 돌고,
 * 결과는 [thenOnServer] 로 서버 메인 스레드에서 받는다.
 *
 * ```kotlin
 * Database.async { playerData.getBalance(player.uuid) }
 *     .thenOnServer(server) { balance -> /* 메인 스레드 */ }
 * ```
 */
object Database {
    private var dataSource: HikariDataSource? = null
    private var executor: ExecutorService? = null

    val isConnected: Boolean
        get() = dataSource?.isRunning == true

    // ---- 생명주기 ----

    /**
     * 풀을 만들고 [Tables.all] 을 생성한다. 실패하면 false (서버는 계속 켜진 상태로 둔다).
     * 서버 시작 시 한 번, 동기로 실행된다.
     */
    fun connect(): Boolean {
        close()
        val url = DatabaseConfig.jdbcUrl
        val poolSize = DatabaseConfig.POOL_SIZE.get()

        val hikari = HikariConfig().apply {
            poolName = "pichuhouse"
            jdbcUrl = url
            username = DatabaseConfig.USERNAME.get()
            password = DatabaseConfig.PASSWORD.get()
            maximumPoolSize = poolSize
            connectionTimeout = TimeUnit.SECONDS.toMillis(10)
        }

        return try {
            val source = HikariDataSource(hikari)
            dataSource = source
            executor = Executors.newFixedThreadPool(poolSize, DbThreadFactory())

            source.connection.use { conn ->
                val db = DbScope(conn)
                Tables.all.forEach { db.update(it.schema) }
            }
            PichuhouseServer.LOGGER.info("Connected to database {} ({} tables)", url, Tables.all.size)
            true
        } catch (e: Exception) {
            PichuhouseServer.LOGGER.error("Failed to connect to database {}", url, e)
            close()
            false
        }
    }

    fun close() {
        executor?.let {
            it.shutdown()
            if (!it.awaitTermination(10, TimeUnit.SECONDS)) it.shutdownNow()
        }
        executor = null

        dataSource?.let {
            it.close()
            PichuhouseServer.LOGGER.info("Database connection pool closed")
        }
        dataSource = null
    }

    // ---- 실행 ----

    /**
     * DB 전용 스레드에서 커넥션 하나를 빌려 [block] 을 실행한다.
     * 연결이 없으면 실패한 future 를 돌려준다.
     */
    fun <T> async(block: DbScope.() -> T): CompletableFuture<T> {
        val pool = executor
        val source = dataSource
        if (pool == null || source == null) {
            return CompletableFuture.failedFuture(IllegalStateException("Database is not connected"))
        }
        return CompletableFuture.supplyAsync({
            source.connection.use { conn -> DbScope(conn).block() }
        }, pool)
    }

    private class DbThreadFactory : ThreadFactory {
        private val count = AtomicInteger()
        override fun newThread(r: Runnable) =
            Thread(r, "pichuhouse-db-${count.incrementAndGet()}").apply { isDaemon = true }
    }
}

/**
 * DB 작업 결과를 서버 메인 스레드에서 처리한다.
 * [onError] 를 주지 않으면 실패는 로그만 남긴다.
 */
fun <T> CompletableFuture<T>.thenOnServer(
    server: MinecraftServer,
    onError: ((Throwable) -> Unit)? = null,
    action: (T) -> Unit,
) {
    whenComplete { result, error ->
        server.execute {
            if (error == null) {
                action(result)
            } else {
                PichuhouseServer.LOGGER.error("Database task failed", error)
                onError?.invoke(error)
            }
        }
    }
}

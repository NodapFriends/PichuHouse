package org.cupelt.pichuhouse.server.db

import net.neoforged.neoforge.common.ModConfigSpec

/**
 * MySQL/MariaDB 접속 설정. `config/pichuhouse_server-common.toml` 로 생성된다.
 */
object DatabaseConfig {
    private val builder = ModConfigSpec.Builder()

    init {
        builder.push("database")
    }

    val HOST: ModConfigSpec.ConfigValue<String> = builder
        .define("host", "localhost")
    val PORT: ModConfigSpec.IntValue = builder
        .defineInRange("port", 3306, 1, 65535)
    val DATABASE: ModConfigSpec.ConfigValue<String> = builder
        .define("database", "pichuhouse")
    val USERNAME: ModConfigSpec.ConfigValue<String> = builder
        .define("username", "pichuhouse")
    val PASSWORD: ModConfigSpec.ConfigValue<String> = builder
        .define("password", "")
    val POOL_SIZE: ModConfigSpec.IntValue = builder
        .comment("커넥션 풀 크기 (= DB 작업 스레드 수)")
        .defineInRange("poolSize", 10, 1, 64)

    val SPEC: ModConfigSpec = builder.pop().build()

    /** MariaDB 드라이버는 MySQL 서버에도 접속 가능 */
    val jdbcUrl: String
        get() = "jdbc:mariadb://${HOST.get()}:${PORT.get()}/${DATABASE.get()}"
}

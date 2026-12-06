package com.myworld.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.time.Clock

@ConfigurationProperties(prefix = "app.auth")
data class AppAuthProperties(
    val jwtSecret: String = "",
    val googleClientIds: List<String> = emptyList(),
    val accessTokenTtlMinutes: Long = 15,
    val refreshTokenTtlDays: Long = 30,
    val inviteTtlHours: Long = 24,
)

@Configuration
@EnableConfigurationProperties(AppAuthProperties::class)
class AppCoreConfig {
    @Bean
    fun systemClock(): Clock = Clock.systemUTC()
}

package com.myworld.calling

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@ConfigurationProperties(prefix = "app.calling")
data class AppCallingProperties(
    val stunUrls: List<String> = listOf("stun:stun.l.google.com:19302"),
    val turnUrls: List<String> = emptyList(),
    val turnSharedSecret: String = "",
    val turnTtlSeconds: Long = 3600,
)

@Configuration
@EnableConfigurationProperties(AppCallingProperties::class)
class CallConfig

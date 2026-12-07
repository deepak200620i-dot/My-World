package com.myworld.media

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Configuration

@ConfigurationProperties(prefix = "app.media")
data class AppMediaProperties(
    val endpoint: String = "http://localhost:9000",
    val region: String = "us-east-1",
    val bucket: String = "myworld-media",
    val accessKey: String = "",
    val secretKey: String = "",
    val presignTtlSeconds: Long = 600,
    val maxFileSizeBytes: Long = 209_715_200L, // 200 MB (Owner Decision PD-07)
    val multipartPartSizeBytes: Long = 10_485_760L, // 10 MB chunks
)

@Configuration
@EnableConfigurationProperties(AppMediaProperties::class)
class MediaConfig

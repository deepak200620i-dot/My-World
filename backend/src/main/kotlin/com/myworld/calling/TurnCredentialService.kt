package com.myworld.calling

import org.springframework.stereotype.Service
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.util.Base64
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class IceServerDto(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
)

/**
 * Mints Coturn/TURN REST API ephemeral HMAC-SHA1 credentials so static TURN secrets never ship in the APK.
 */
@Service
class TurnCredentialService(
    private val props: AppCallingProperties,
    private val clock: Clock,
) {
    fun mintIceServers(userId: UUID): List<IceServerDto> {
        val servers = mutableListOf<IceServerDto>()
        val stun = props.stunUrls.filter { it.isNotBlank() }
        if (stun.isNotEmpty()) {
            servers.add(IceServerDto(urls = stun))
        }

        val turn = props.turnUrls.filter { it.isNotBlank() }
        if (turn.isNotEmpty() && props.turnSharedSecret.isNotBlank()) {
            val expiryEpochSec = clock.instant().epochSecond + props.turnTtlSeconds
            val username = "$expiryEpochSec:$userId"
            val mac = Mac.getInstance("HmacSHA1")
            mac.init(SecretKeySpec(props.turnSharedSecret.toByteArray(StandardCharsets.UTF_8), "HmacSHA1"))
            val credential = Base64.getEncoder().encodeToString(
                mac.doFinal(username.toByteArray(StandardCharsets.UTF_8)),
            )
            servers.add(IceServerDto(urls = turn, username = username, credential = credential))
        }
        return servers
    }
}

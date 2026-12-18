package com.vakedit.server.security

import com.nimbusds.jose.jwk.source.ImmutableSecret
import com.nimbusds.jose.proc.SecurityContext
import com.vakedit.server.domain.UserEntity
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.security.oauth2.jose.jws.MacAlgorithm
import org.springframework.security.oauth2.jwt.JwsHeader
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.security.oauth2.jwt.JwtClaimsSet
import org.springframework.security.oauth2.jwt.JwtDecoder
import org.springframework.security.oauth2.jwt.JwtEncoder
import org.springframework.security.oauth2.jwt.JwtEncoderParameters
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder
import org.springframework.stereotype.Component
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec

@ConfigurationProperties(prefix = "vakedit.security.jwt")
data class JwtProperties(
    val secret: String = "vakedit-dev-jwt-secret-key-must-be-at-least-32-bytes-long",
    val issuer: String = "vakedit-server",
    val accessTokenTtlSeconds: Long = 3_600L,
    val refreshTokenTtlSeconds: Long = 2_592_000L
)

@Component
class JwtTokenProvider(
    val properties: JwtProperties
) {
    private val hmacKey: SecretKey by lazy {
        val raw = properties.secret.toByteArray(Charsets.UTF_8)
        val keyBytes = if (raw.size >= 32) {
            raw
        } else {
            MessageDigest.getInstance("SHA-256").digest(raw)
        }
        SecretKeySpec(keyBytes, "HmacSHA256")
    }

    val jwtEncoder: JwtEncoder by lazy {
        NimbusJwtEncoder(ImmutableSecret<SecurityContext>(hmacKey))
    }

    val jwtDecoder: JwtDecoder by lazy {
        NimbusJwtDecoder.withSecretKey(hmacKey)
            .macAlgorithm(MacAlgorithm.HS256)
            .build()
    }

    fun createAccessToken(user: UserEntity, now: Instant = Instant.now()): String {
        val expiresAt = now.plusSeconds(properties.accessTokenTtlSeconds)
        val claims = JwtClaimsSet.builder()
            .issuer(properties.issuer)
            .subject(user.id.toString())
            .issuedAt(now)
            .expiresAt(expiresAt)
            .claim("email", user.email)
            .claim("name", user.displayName)
            .build()
        val header = JwsHeader.with(MacAlgorithm.HS256).build()
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).tokenValue
    }
}

fun Jwt.requireUserId(): UUID = UUID.fromString(subject)

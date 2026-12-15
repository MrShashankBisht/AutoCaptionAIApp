package com.vakedit.server.security

import com.vakedit.server.domain.AuthProvider
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.UnauthorizedException
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient

data class VerifiedOAuthUser(
    val provider: AuthProvider,
    val providerUserId: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String? = null
)

interface OAuth2TokenVerifier {
    fun verify(provider: AuthProvider, token: String, isAuthorizationCode: Boolean = false, redirectUri: String? = null): VerifiedOAuthUser
}

/**
 * Verifies Google and LinkedIn OAuth2 tokens/authorization codes directly against
 * Google/LinkedIn OpenID Connect endpoints using configured Spring OAuth2 client credentials.
 */
@Component
class HttpOAuth2TokenVerifier(
    @param:Value("\${spring.security.oauth2.client.registration.google.client-id:}")
    private val googleClientId: String,
    @param:Value("\${spring.security.oauth2.client.registration.google.client-secret:}")
    private val googleClientSecret: String,
    @param:Value("\${spring.security.oauth2.client.registration.linkedin.client-id:}")
    private val linkedinClientId: String,
    @param:Value("\${spring.security.oauth2.client.registration.linkedin.client-secret:}")
    private val linkedinClientSecret: String
) : OAuth2TokenVerifier {

    private val restClient: RestClient = RestClient.create()

    override fun verify(
        provider: AuthProvider,
        token: String,
        isAuthorizationCode: Boolean,
        redirectUri: String?
    ): VerifiedOAuthUser {
        if (token.isBlank()) {
            throw InvalidRequestException("OAuth2 token or authorization code must not be blank")
        }
        return when (provider) {
            AuthProvider.GOOGLE -> verifyGoogle(token, isAuthorizationCode, redirectUri)
            AuthProvider.LINKEDIN -> verifyLinkedIn(token, isAuthorizationCode, redirectUri)
        }
    }

    private fun verifyGoogle(token: String, isCode: Boolean, redirectUri: String?): VerifiedOAuthUser {
        val accessOrIdToken = if (isCode) {
            exchangeCodeForAccessToken(
                tokenUri = "https://oauth2.googleapis.com/token",
                clientId = googleClientId,
                clientSecret = googleClientSecret,
                code = token,
                redirectUri = redirectUri ?: throw InvalidRequestException("redirectUri is required for code exchange")
            )
        } else {
            token
        }

        val payload = runCatching {
            restClient.get()
                .uri("https://www.googleapis.com/oauth2/v3/userinfo")
                .headers { it.setBearerAuth(accessOrIdToken) }
                .retrieve()
                .body(Map::class.java)
        }.getOrElse {
            runCatching {
                restClient.get()
                    .uri("https://oauth2.googleapis.com/tokeninfo?id_token={token}", accessOrIdToken)
                    .retrieve()
                    .body(Map::class.java)
            }.getOrNull()
        } ?: throw UnauthorizedException("Invalid Google OAuth2 token")

        val sub = payload["sub"]?.toString()?.takeIf { it.isNotBlank() }
            ?: throw UnauthorizedException("Google user subject missing")
        val email = payload["email"]?.toString()?.takeIf { it.isNotBlank() }
            ?: throw UnauthorizedException("Google email claim missing")
        val name = payload["name"]?.toString()?.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
        val picture = payload["picture"]?.toString()
        return VerifiedOAuthUser(AuthProvider.GOOGLE, sub, email, name, picture)
    }

    private fun verifyLinkedIn(token: String, isCode: Boolean, redirectUri: String?): VerifiedOAuthUser {
        val accessToken = if (isCode) {
            exchangeCodeForAccessToken(
                tokenUri = "https://www.linkedin.com/oauth/v2/accessToken",
                clientId = linkedinClientId,
                clientSecret = linkedinClientSecret,
                code = token,
                redirectUri = redirectUri ?: throw InvalidRequestException("redirectUri is required for code exchange")
            )
        } else {
            token
        }

        val payload = runCatching {
            restClient.get()
                .uri("https://api.linkedin.com/v2/userinfo")
                .headers { it.setBearerAuth(accessToken) }
                .retrieve()
                .body(Map::class.java)
        }.getOrNull() ?: throw UnauthorizedException("Invalid LinkedIn OAuth2 token")

        val sub = payload["sub"]?.toString()?.takeIf { it.isNotBlank() }
            ?: throw UnauthorizedException("LinkedIn user subject missing")
        val email = payload["email"]?.toString()?.takeIf { it.isNotBlank() }
            ?: throw UnauthorizedException("LinkedIn email claim missing")
        val name = payload["name"]?.toString()?.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
        val picture = payload["picture"]?.toString()
        return VerifiedOAuthUser(AuthProvider.LINKEDIN, sub, email, name, picture)
    }

    private fun exchangeCodeForAccessToken(
        tokenUri: String,
        clientId: String,
        clientSecret: String,
        code: String,
        redirectUri: String
    ): String {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("grant_type", "authorization_code")
            add("code", code)
            add("redirect_uri", redirectUri)
            add("client_id", clientId)
            add("client_secret", clientSecret)
        }
        val response = runCatching {
            restClient.post()
                .uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map::class.java)
        }.getOrNull() ?: throw UnauthorizedException("OAuth2 authorization code exchange failed")

        return response["access_token"]?.toString()?.takeIf { it.isNotBlank() }
            ?: throw UnauthorizedException("OAuth2 provider did not return access_token")
    }
}

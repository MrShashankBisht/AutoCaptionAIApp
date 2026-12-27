package com.vakedit.server.controller

import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.vakedit.server.domain.AssetType
import com.vakedit.server.domain.AuthProvider
import com.vakedit.server.domain.TextAlignment
import com.vakedit.server.dto.CreateProjectRequest
import com.vakedit.server.dto.OAuthLoginRequest
import com.vakedit.server.dto.ProjectAssetRequest
import com.vakedit.server.dto.RefreshTokenRequest
import com.vakedit.server.dto.UpdateProjectRequest
import com.vakedit.server.dto.UpdateUserProfileRequest
import com.vakedit.server.dto.UpsertTextStyleRequest
import com.vakedit.server.security.OAuth2TokenVerifier
import com.vakedit.server.security.VerifiedOAuthUser
import com.vakedit.server.whisper.WhisperJobDetailResponse
import com.vakedit.server.whisper.WhisperJobResponse
import com.vakedit.server.whisper.WhisperMediaFileDto
import com.vakedit.server.whisper.WhisperMediaUploadResponse
import com.vakedit.server.whisper.WhisperResultSummaryDto
import com.vakedit.server.whisper.WhisperSegmentDto
import com.vakedit.server.whisper.WhisperStudioClient
import com.vakedit.server.whisper.WhisperWordDto
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.Mockito.`when`
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.MediaType
import org.springframework.mock.web.MockMultipartFile
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.content
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import java.time.Instant
import java.util.UUID

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class VakEditApiIntegrationTest {

    @Autowired
    private lateinit var mockMvc: MockMvc

    @Autowired
    private lateinit var objectMapper: ObjectMapper

    @MockitoBean
    private lateinit var oauth2TokenVerifier: OAuth2TokenVerifier

    @MockitoBean
    private lateinit var whisperStudioClient: WhisperStudioClient

    @Test
    fun `protected endpoints return 401 ProblemDetail when unauthenticated while health is public`() {
        mockMvc.perform(get("/actuator/health"))
            .andExpect(status().isOk)

        mockMvc.perform(get("/actuator/health/liveness"))
            .andExpect(status().isOk)

        mockMvc.perform(get("/actuator/health/readiness"))
            .andExpect(status().isOk)

        mockMvc.perform(get("/api/v1/info"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.service").value("vakedit-server"))
            .andExpect(jsonPath("$.status").value("UP"))

        listOf("/privacy-policy", "/privacy").forEach { path ->
            mockMvc.perform(get(path))
                .andExpect(status().isOk)
                .andExpect(forwardedUrl("/privacy-policy.html"))
        }

        val privacyHtml = mockMvc.perform(get("/privacy-policy.html"))
            .andExpect(status().isOk)
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andReturn().response.contentAsString
        assertTrue(privacyHtml.contains("VakEdit Privacy Policy"), "Missing title on /privacy-policy.html")
        assertTrue(privacyHtml.contains("privacy@vakedit.com"), "Missing contact email on /privacy-policy.html")
        assertTrue(privacyHtml.contains("https://vakedit.com/delete-account.html"), "Missing delete account link on /privacy-policy.html")

        listOf("/delete-account", "/delete-account/", "/account-deletion", "/account-deletion/").forEach { path ->
            mockMvc.perform(get(path))
                .andExpect(status().isOk)
                .andExpect(forwardedUrl("/delete-account.html"))
        }

        val deleteAccountHtml = mockMvc.perform(get("/delete-account.html"))
            .andExpect(status().isOk)
            .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
            .andReturn().response.contentAsString
        assertTrue(deleteAccountHtml.contains("Delete Your VakEdit Account"), "Missing heading on /delete-account.html")
        assertTrue(deleteAccountHtml.contains("VakEdit: AI Captions &amp; Video"), "Missing app title on /delete-account.html")
        assertTrue(deleteAccountHtml.contains("Shashank Singh Bisht"), "Missing developer name on /delete-account.html")
        assertTrue(deleteAccountHtml.contains("privacy@vakedit.com"), "Missing contact email on /delete-account.html")
        assertTrue(deleteAccountHtml.contains("30 days"), "Missing retention period on /delete-account.html")

        mockMvc.perform(
            get("/v3/api-docs")
                .header("X-Forwarded-Proto", "https")
                .header("X-Forwarded-Host", "dev.vakedit.com")
                .header("X-Forwarded-Port", "443")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.servers[0].url").value("https://dev.vakedit.com"))

        mockMvc.perform(get("/api/v1/users/me"))
            .andExpect(status().isUnauthorized)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Unauthorized"))

        mockMvc.perform(get("/api/v1/projects"))
            .andExpect(status().isUnauthorized)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))

        mockMvc.perform(
            post("/api/v1/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"title":"Unauth","projectJson":"{}"}""")
        )
            .andExpect(status().isUnauthorized)
    }

    @Test
    fun `oauth login refresh logout and user profile CRUD flow works end to end`() {
        val email = "oauth-${UUID.randomUUID()}@vakedit.app"
        `when`(oauth2TokenVerifier.verify(AuthProvider.GOOGLE, "valid-google-token", false, null))
            .thenReturn(
                VerifiedOAuthUser(
                    provider = AuthProvider.GOOGLE,
                    providerUserId = "g-${UUID.randomUUID()}",
                    email = email,
                    displayName = "Google User",
                    avatarUrl = "https://example.com/g.png"
                )
            )

        // Unsupported provider -> 400 ProblemDetail
        mockMvc.perform(
            post("/api/v1/auth/oauth/github")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(OAuthLoginRequest(token = "x")))
        )
            .andExpect(status().isBadRequest)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))

        // Google login -> 200
        val loginBody = mockMvc.perform(
            post("/api/v1/auth/oauth/google")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(OAuthLoginRequest(token = "valid-google-token")))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.user.email").value(email))
            .andExpect(jsonPath("$.user.linkedProviders[0]").value("GOOGLE"))
            .andReturn().response.contentAsString

        val loginJson = objectMapper.readTree(loginBody)
        val accessToken = loginJson["accessToken"].asText()
        val refreshToken = loginJson["refreshToken"].asText()

        // GET /api/v1/users/me
        mockMvc.perform(
            get("/api/v1/users/me")
                .header("Authorization", "Bearer $accessToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.displayName").value("Google User"))

        // PATCH /api/v1/users/me
        mockMvc.perform(
            patch("/api/v1/users/me")
                .header("Authorization", "Bearer $accessToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        UpdateUserProfileRequest(
                            displayName = "Updated Editor",
                            bio = "Mobile filmmaker"
                        )
                    )
                )
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.displayName").value("Updated Editor"))
            .andExpect(jsonPath("$.bio").value("Mobile filmmaker"))

        // Refresh token rotation
        val refreshedBody = mockMvc.perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(refreshToken)))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.accessToken").isNotEmpty)
            .andReturn().response.contentAsString

        val refreshedJson = objectMapper.readTree(refreshedBody)
        val rotatedRefreshToken = refreshedJson["refreshToken"].asText()

        // Old refresh token is revoked -> 401
        mockMvc.perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(refreshToken)))
        )
            .andExpect(status().isUnauthorized)

        // Logout revokes rotated refresh token
        mockMvc.perform(
            post("/api/v1/auth/logout")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(rotatedRefreshToken)))
        )
            .andExpect(status().isNoContent)

        mockMvc.perform(
            post("/api/v1/auth/refresh")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(RefreshTokenRequest(rotatedRefreshToken)))
        )
            .andExpect(status().isUnauthorized)

        // DELETE /api/v1/users/me
        mockMvc.perform(
            delete("/api/v1/users/me")
                .header("Authorization", "Bearer $accessToken")
        )
            .andExpect(status().isNoContent)

        mockMvc.perform(
            get("/api/v1/users/me")
                .header("Authorization", "Bearer $accessToken")
        )
            .andExpect(status().isNotFound)
    }

    @Test
    fun `project CRUD enforces ownership optimistic locking delta sync and soft delete`() {
        val ownerToken = loginAs("owner-${UUID.randomUUID()}@vakedit.app", AuthProvider.GOOGLE, "owner-sub-${UUID.randomUUID()}")
        val otherToken = loginAs("other-${UUID.randomUUID()}@vakedit.app", AuthProvider.LINKEDIN, "other-sub-${UUID.randomUUID()}")

        // Malformed request body -> 400 ProblemDetail
        mockMvc.perform(
            post("/api/v1/projects")
                .header("Authorization", "Bearer $ownerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{not-valid-json")
        )
            .andExpect(status().isBadRequest)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Malformed Request Body"))

        // Invalid projectJson payload -> 400 ProblemDetail
        mockMvc.perform(
            post("/api/v1/projects")
                .header("Authorization", "Bearer $ownerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(CreateProjectRequest(title = "Bad", projectJson = "{bad-json")))
        )
            .andExpect(status().isBadRequest)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Bad Request"))

        // Invalid UUID path variable -> 400 ProblemDetail
        mockMvc.perform(
            get("/api/v1/projects/not-a-uuid")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isBadRequest)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Invalid Parameter"))

        val createRequest = CreateProjectRequest(
            title = "LIGHTHOUSE",
            projectJson = """{"id":"proj-1","title":"LIGHTHOUSE","clips":[{"id":"c1"}]}""",
            clientUpdatedAt = Instant.parse("2026-12-12T10:00:00Z"),
            assets = listOf(
                ProjectAssetRequest(
                    assetType = AssetType.VIDEO,
                    localStoragePath = "/storage/emulated/0/Movies/lighthouse.mp4"
                )
            )
        )

        val createdBody = mockMvc.perform(
            post("/api/v1/projects")
                .header("Authorization", "Bearer $ownerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createRequest))
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.title").value("LIGHTHOUSE"))
            .andExpect(jsonPath("$.version").value(0))
            .andExpect(jsonPath("$.assets[0].storageProvider").value("LOCAL"))
            .andExpect(jsonPath("$.assets[0].s3Bucket").isEmpty)
            .andExpect(jsonPath("$.assets[0].s3ObjectKey").isEmpty)
            .andExpect(jsonPath("$.assets[0].s3Region").isEmpty)
            .andReturn().response.contentAsString

        val createdJson: JsonNode = objectMapper.readTree(createdBody)
        val projectId = createdJson["id"].asText()

        // Owner can read
        mockMvc.perform(
            get("/api/v1/projects/$projectId")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.projectJson").value(createRequest.projectJson))

        // Another user receives 403 Forbidden
        mockMvc.perform(
            get("/api/v1/projects/$projectId")
                .header("Authorization", "Bearer $otherToken")
        )
            .andExpect(status().isForbidden)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))

        // Owner lists projects (paginated)
        val listBody = mockMvc.perform(
            get("/api/v1/projects?page=0&size=10")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalElements").value(1))
            .andReturn().response.contentAsString
        assertEquals(projectId, objectMapper.readTree(listBody)["items"][0]["id"].asText())

        // Delta query in the future returns empty list
        val futureTs = Instant.now().plusSeconds(60).toString()
        mockMvc.perform(
            get("/api/v1/projects?updatedAfter=$futureTs")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalElements").value(0))

        // Valid PUT updates project and bumps version 0 -> 1
        val updateReq = UpdateProjectRequest(
            title = "LIGHTHOUSE v2",
            projectJson = """{"id":"proj-1","title":"LIGHTHOUSE v2","clips":[{"id":"c1"}]}""",
            expectedVersion = 0L,
            clientUpdatedAt = Instant.parse("2026-12-12T10:05:00Z"),
            assets = listOf(
                ProjectAssetRequest(AssetType.VIDEO, "/storage/emulated/0/Movies/lighthouse.mp4"),
                ProjectAssetRequest(AssetType.AUDIO, "/storage/emulated/0/Music/score.mp3")
            )
        )
        mockMvc.perform(
            put("/api/v1/projects/$projectId")
                .header("Authorization", "Bearer $ownerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateReq))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.title").value("LIGHTHOUSE v2"))
            .andExpect(jsonPath("$.version").value(1))
            .andExpect(jsonPath("$.assets.length()").value(2))

        // Stale PUT with expectedVersion=0 returns 409 Conflict
        mockMvc.perform(
            put("/api/v1/projects/$projectId")
                .header("Authorization", "Bearer $ownerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateReq))
        )
            .andExpect(status().isConflict)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Version Conflict"))

        // Soft delete -> 204, subsequent GET -> 404, list excludes deleted project
        mockMvc.perform(
            delete("/api/v1/projects/$projectId")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isNoContent)

        mockMvc.perform(
            get("/api/v1/projects/$projectId")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isNotFound)

        mockMvc.perform(
            get("/api/v1/projects")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalElements").value(0))
    }

    @Test
    fun `text styles CRUD and Whisper audio transcription multi-layer flow work end to end`() {
        val ownerToken = loginAs("cap-owner-${UUID.randomUUID()}@vakedit.app", AuthProvider.GOOGLE, "cap-owner-${UUID.randomUUID()}")
        val otherToken = loginAs("cap-other-${UUID.randomUUID()}@vakedit.app", AuthProvider.LINKEDIN, "cap-other-${UUID.randomUUID()}")

        // Unauthenticated requests -> 401
        mockMvc.perform(get("/api/v1/text-styles"))
            .andExpect(status().isUnauthorized)
        mockMvc.perform(get("/api/v1/transcriptions"))
            .andExpect(status().isUnauthorized)

        // Create custom text style -> 201
        val clientStyleId = UUID.randomUUID()
        val createStyleReq = UpsertTextStyleRequest(
            id = clientStyleId,
            name = "Cyber Neon",
            fontId = "oswald",
            fontSizeSp = 32f,
            letterSpacingEm = 0.04f,
            lineHeightMultiplier = 1.25f,
            alignment = TextAlignment.CENTER,
            textColorArgb = 0xFF7A78FF,
            borderColorArgb = 0xFFFFFFFF,
            hasShadow = true,
            opacity = 0.95f,
            scale = 1.1f,
            defaultTrackLane = 0,
            animationPreset = "POP"
        )
        mockMvc.perform(
            post("/api/v1/text-styles")
                .header("Authorization", "Bearer $ownerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createStyleReq))
        )
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.id").value(clientStyleId.toString()))
            .andExpect(jsonPath("$.name").value("Cyber Neon"))

        // List text styles
        mockMvc.perform(
            get("/api/v1/text-styles")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[0].id").value(clientStyleId.toString()))

        // Update text style
        mockMvc.perform(
            put("/api/v1/text-styles/$clientStyleId")
                .header("Authorization", "Bearer $ownerToken")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(createStyleReq.copy(name = "Cyber Neon v2")))
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.name").value("Cyber Neon v2"))

        // Other user cannot update or delete -> 403
        mockMvc.perform(
            delete("/api/v1/text-styles/$clientStyleId")
                .header("Authorization", "Bearer $otherToken")
        )
            .andExpect(status().isForbidden)

        // Stub WhisperStudioClient
        val mediaId = UUID.randomUUID()
        val whisperJobId = UUID.randomUUID()
        val resultId = UUID.randomUUID()
        `when`(
            whisperStudioClient.uploadAudio(
                anyNonNull(ByteArray(0)),
                anyNonNull(""),
                nullableAny(),
                nullableAny(),
                nullableAny()
            )
        ).thenReturn(
            WhisperMediaUploadResponse(
                mediaFile = WhisperMediaFileDto(id = mediaId, originalFilename = "voice.m4a", status = "ready")
            )
        )
        `when`(
            whisperStudioClient.createTranscriptionJob(
                anyNonNull(mediaId),
                anyNonNull("auto"),
                nullableAny(),
                nullableAny()
            )
        ).thenReturn(
            WhisperJobResponse(id = whisperJobId, mediaFileId = mediaId, status = "queued")
        )
        `when`(whisperStudioClient.getTranscriptionJob(anyNonNull(whisperJobId), nullableAny()))
            .thenReturn(
                WhisperJobDetailResponse(
                    id = whisperJobId,
                    status = "completed",
                    result = WhisperResultSummaryDto(id = resultId, detectedLanguage = "en", fullText = "Hello VakEdit")
                )
            )
        `when`(whisperStudioClient.getSegmentsByResult(anyNonNull(resultId), nullableAny()))
            .thenReturn(
                listOf(
                    WhisperSegmentDto(
                        segmentIndex = 0,
                        startSec = 0.0,
                        endSec = 1.6,
                        text = "Hello VakEdit",
                        words = listOf(
                            WhisperWordDto(wordIndex = 0, word = "Hello", startSec = 0.0, endSec = 0.7),
                            WhisperWordDto(wordIndex = 1, word = "VakEdit", startSec = 0.8, endSec = 1.6)
                        )
                    )
                )
            )

        // Empty audio file -> 400 ProblemDetail
        val emptyAudio = MockMultipartFile("file", "empty.m4a", "audio/mp4", ByteArray(0))
        mockMvc.perform(
            multipart("/api/v1/transcriptions/audio")
                .file(emptyAudio)
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isBadRequest)
            .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))

        // Valid audio upload -> 202 Accepted
        val audioFile = MockMultipartFile("file", "voice.m4a", "audio/mp4", "fake-m4a-bytes".toByteArray())
        val acceptBody = mockMvc.perform(
            multipart("/api/v1/transcriptions/audio")
                .file(audioFile)
                .param("captionMode", "MULTI_LAYER")
                .param("textStyleId", clientStyleId.toString())
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isAccepted)
            .andReturn().response.contentAsString

        val jobId = objectMapper.readTree(acceptBody)["id"].asText()

        // Poll until async executor finishes (up to 5s)
        var completedBody = ""
        var completed = false
        for (i in 1..50) {
            val pollResp = mockMvc.perform(
                get("/api/v1/transcriptions/$jobId")
                    .header("Authorization", "Bearer $ownerToken")
            )
                .andExpect(status().isOk)
                .andReturn().response.contentAsString
            val statusText = objectMapper.readTree(pollResp)["status"].asText()
            if (statusText == "COMPLETED") {
                completed = true
                completedBody = pollResp
                break
            }
            Thread.sleep(50)
        }
        assertTrue(completed, "Expected transcription job to reach COMPLETED, last body: $completedBody")

        val jobJson = objectMapper.readTree(completedBody)
        assertEquals("en", jobJson["detectedLanguage"].asText())
        val timelineNode = objectMapper.readTree(jobJson["engineTimelineJson"].asText())
        val lanes = timelineNode["textLayers"].map { it["trackLane"].asInt() }.toSet()
        assertEquals(setOf(0, 1, 2), lanes)

        // Other user cannot poll owner's job -> 403
        mockMvc.perform(
            get("/api/v1/transcriptions/$jobId")
                .header("Authorization", "Bearer $otherToken")
        )
            .andExpect(status().isForbidden)

        // List jobs
        mockMvc.perform(
            get("/api/v1/transcriptions?page=0&size=10")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.totalElements").value(1))

        // Delete text style -> 204, excluded from list
        mockMvc.perform(
            delete("/api/v1/text-styles/$clientStyleId")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isNoContent)

        mockMvc.perform(
            get("/api/v1/text-styles")
                .header("Authorization", "Bearer $ownerToken")
        )
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.length()").value(0))
    }

    private fun loginAs(email: String, provider: AuthProvider, sub: String): String {
        val rawToken = "mock-token-$sub"
        `when`(oauth2TokenVerifier.verify(provider, rawToken, false, null))
            .thenReturn(
                VerifiedOAuthUser(
                    provider = provider,
                    providerUserId = sub,
                    email = email,
                    displayName = email.substringBefore('@')
                )
            )
        val providerPath = provider.name.lowercase()
        val body = mockMvc.perform(
            post("/api/v1/auth/oauth/$providerPath")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(OAuthLoginRequest(token = rawToken)))
        )
            .andExpect(status().isOk)
            .andReturn().response.contentAsString
        val token = objectMapper.readTree(body)["accessToken"].asText()
        assertTrue(token.isNotBlank())
        return token
    }

    private fun <T> anyNonNull(fallback: T): T {
        Mockito.any<T>()
        return fallback
    }

    private fun <T> nullableAny(): T? = Mockito.any()
}

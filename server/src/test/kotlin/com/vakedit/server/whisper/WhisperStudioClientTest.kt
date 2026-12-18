package com.vakedit.server.whisper

import com.vakedit.server.exception.WhisperIntegrationException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.test.web.client.MockRestServiceServer
import org.springframework.test.web.client.match.MockRestRequestMatchers.header
import org.springframework.test.web.client.match.MockRestRequestMatchers.method
import org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo
import org.springframework.test.web.client.response.MockRestResponseCreators.withCreatedEntity
import org.springframework.test.web.client.response.MockRestResponseCreators.withStatus
import org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess
import org.springframework.web.client.RestClient
import java.net.URI
import java.util.UUID

class WhisperStudioClientTest {

    @Test
    fun `api key client uploads audio, creates job, polls detail, and fetches paginated segments`() {
        val builder = RestClient.builder()
        val mockServer = MockRestServiceServer.bindTo(builder).build()
        val client = HttpWhisperStudioClient(
            properties = WhisperProperties(
                baseUrl = "http://whisper.test/api/v1",
                apiKey = "ws_live_test_key"
            ),
            whisperRestClientBuilder = builder
        )

        val mediaId = UUID.randomUUID()
        val jobId = UUID.randomUUID()
        val resultId = UUID.randomUUID()

        mockServer.expect(requestTo("http://whisper.test/api/v1/files/upload"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("X-API-Key", "ws_live_test_key"))
            .andRespond(
                withCreatedEntity(URI.create("http://whisper.test/api/v1/files/$mediaId"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"media_file":{"id":"$mediaId","original_filename":"clip.m4a","status":"ready"},"is_duplicate":false}""")
            )

        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("X-API-Key", "ws_live_test_key"))
            .andExpect(header("Idempotency-Key", "idem-123"))
            .andRespond(
                withCreatedEntity(URI.create("http://whisper.test/api/v1/transcriptions/$jobId"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"id":"$jobId","media_file_id":"$mediaId","status":"queued"}""")
            )

        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions/$jobId"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("X-API-Key", "ws_live_test_key"))
            .andRespond(
                withSuccess(
                    """{"id":"$jobId","status":"completed","result":{"id":"$resultId","detected_language":"en","full_text":"Hello world"}}""",
                    MediaType.APPLICATION_JSON
                )
            )

        mockServer.expect(requestTo("http://whisper.test/api/v1/segments/by-result/$resultId?page=1&page_size=500"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("X-API-Key", "ws_live_test_key"))
            .andRespond(
                withSuccess(
                    """{"items":[{"segment_index":0,"start_sec":0.1,"end_sec":1.5,"text":"Hello world","words":[{"word_index":0,"word":"Hello","start_sec":0.1,"end_sec":0.7,"probability":0.99},{"word_index":1,"word":"world","start_sec":0.8,"end_sec":1.5,"probability":0.98}]}],"total":1,"page":1,"page_size":500,"pages":1}""",
                    MediaType.APPLICATION_JSON
                )
            )

        val uploadResp = client.uploadAudio(byteArrayOf(1, 2, 3), "clip.m4a", "audio/mp4")
        assertEquals(mediaId, uploadResp.resolvedMediaFileId())

        val createdJob = client.createTranscriptionJob(mediaId, "auto", "idem-123")
        assertEquals(jobId, createdJob.id)

        val detail = client.getTranscriptionJob(jobId)
        assertEquals("completed", detail.status)
        assertEquals(resultId, detail.result?.id)

        val segments = client.getSegmentsByResult(resultId)
        assertEquals(1, segments.size)
        assertEquals(2, segments[0].words.size)

        mockServer.verify()
    }

    @Test
    fun `falls back to service login bearer token when api key is blank`() {
        val builder = RestClient.builder()
        val mockServer = MockRestServiceServer.bindTo(builder).build()
        val client = HttpWhisperStudioClient(
            properties = WhisperProperties(
                baseUrl = "http://whisper.test/api/v1",
                apiKey = "",
                serviceEmail = "svc@vakedit.app",
                servicePassword = "secret"
            ),
            whisperRestClientBuilder = builder
        )

        val jobId = UUID.randomUUID()
        mockServer.expect(requestTo("http://whisper.test/api/v1/auth/login"))
            .andExpect(method(HttpMethod.POST))
            .andRespond(
                withSuccess(
                    """{"access_token":"whisper-jwt-123","expires_in_sec":900}""",
                    MediaType.APPLICATION_JSON
                )
            )

        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions/$jobId"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", "Bearer whisper-jwt-123"))
            .andRespond(
                withSuccess(
                    """{"id":"$jobId","status":"processing"}""",
                    MediaType.APPLICATION_JSON
                )
            )

        val detail = client.getTranscriptionJob(jobId)
        assertEquals("processing", detail.status)
        mockServer.verify()
    }

    @Test
    fun `forwards user VakEdit JWT as bearer token without requiring separate whisper credentials`() {
        val builder = RestClient.builder()
        val mockServer = MockRestServiceServer.bindTo(builder).build()
        val client = HttpWhisperStudioClient(
            properties = WhisperProperties(baseUrl = "http://whisper.test/api/v1"),
            whisperRestClientBuilder = builder
        )

        val mediaId = UUID.randomUUID()
        val jobId = UUID.randomUUID()
        val resultId = UUID.randomUUID()
        val userJwt = "vakedit-hs256-user-jwt"

        mockServer.expect(requestTo("http://whisper.test/api/v1/files/upload"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer $userJwt"))
            .andRespond(
                withCreatedEntity(URI.create("http://whisper.test/api/v1/files/$mediaId"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"media_file":{"id":"$mediaId","original_filename":"clip.m4a","status":"ready"},"is_duplicate":false}""")
            )

        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions"))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header("Authorization", "Bearer $userJwt"))
            .andRespond(
                withCreatedEntity(URI.create("http://whisper.test/api/v1/transcriptions/$jobId"))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body("""{"id":"$jobId","media_file_id":"$mediaId","status":"queued"}""")
            )

        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions/$jobId"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", "Bearer $userJwt"))
            .andRespond(
                withSuccess(
                    """{"id":"$jobId","status":"completed","result":{"id":"$resultId","detected_language":"en","full_text":"Forwarded JWT"}}""",
                    MediaType.APPLICATION_JSON
                )
            )

        mockServer.expect(requestTo("http://whisper.test/api/v1/segments/by-result/$resultId?page=1&page_size=500"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", "Bearer $userJwt"))
            .andRespond(
                withSuccess(
                    """{"items":[],"total":0,"page":1,"page_size":500,"pages":1}""",
                    MediaType.APPLICATION_JSON
                )
            )

        val uploadResp = client.uploadAudio(byteArrayOf(1, 2, 3), "clip.m4a", "audio/mp4", userJwt = userJwt)
        assertEquals(mediaId, uploadResp.resolvedMediaFileId())
        client.createTranscriptionJob(mediaId, "auto", userJwt = userJwt)
        val detail = client.getTranscriptionJob(jobId, userJwt = userJwt)
        assertEquals("completed", detail.status)
        client.getSegmentsByResult(resultId, userJwt = userJwt)
        mockServer.verify()
    }

    @Test
    fun `prefers configured api key over forwarded user JWT`() {
        val builder = RestClient.builder()
        val mockServer = MockRestServiceServer.bindTo(builder).build()
        val client = HttpWhisperStudioClient(
            properties = WhisperProperties(
                baseUrl = "http://whisper.test/api/v1",
                apiKey = "ws_live_server_key"
            ),
            whisperRestClientBuilder = builder
        )

        val jobId = UUID.randomUUID()
        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions/$jobId"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("X-API-Key", "ws_live_server_key"))
            .andRespond(
                withSuccess(
                    """{"id":"$jobId","status":"completed"}""",
                    MediaType.APPLICATION_JSON
                )
            )

        val detail = client.getTranscriptionJob(jobId, userJwt = "vakedit-hs256-user-jwt")
        assertEquals("completed", detail.status)
        mockServer.verify()
    }

    @Test
    fun `prefers service login over forwarded user JWT and refreshes expired token on 401`() {
        val builder = RestClient.builder()
        val mockServer = MockRestServiceServer.bindTo(builder).build()
        val client = HttpWhisperStudioClient(
            properties = WhisperProperties(
                baseUrl = "http://whisper.test/api/v1",
                serviceEmail = "svc@vakedit.app",
                servicePassword = "secret"
            ),
            whisperRestClientBuilder = builder
        )

        val jobId = UUID.randomUUID()
        mockServer.expect(requestTo("http://whisper.test/api/v1/auth/login"))
            .andExpect(method(HttpMethod.POST))
            .andRespond(
                withSuccess(
                    """{"access_token":"stale-whisper-jwt","expires_in_sec":900}""",
                    MediaType.APPLICATION_JSON
                )
            )
        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions/$jobId"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", "Bearer stale-whisper-jwt"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED))
        mockServer.expect(requestTo("http://whisper.test/api/v1/auth/login"))
            .andExpect(method(HttpMethod.POST))
            .andRespond(
                withSuccess(
                    """{"access_token":"fresh-whisper-jwt","expires_in_sec":900}""",
                    MediaType.APPLICATION_JSON
                )
            )
        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions/$jobId"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", "Bearer fresh-whisper-jwt"))
            .andRespond(
                withSuccess(
                    """{"id":"$jobId","status":"completed"}""",
                    MediaType.APPLICATION_JSON
                )
            )

        val detail = client.getTranscriptionJob(jobId, userJwt = "vakedit-hs256-user-jwt")
        assertEquals("completed", detail.status)
        mockServer.verify()
    }

    @Test
    fun `reports clear configuration guidance when forwarded user JWT receives 401`() {
        val builder = RestClient.builder()
        val mockServer = MockRestServiceServer.bindTo(builder).build()
        val client = HttpWhisperStudioClient(
            properties = WhisperProperties(baseUrl = "http://whisper.test/api/v1"),
            whisperRestClientBuilder = builder
        )

        val jobId = UUID.randomUUID()
        mockServer.expect(requestTo("http://whisper.test/api/v1/transcriptions/$jobId"))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", "Bearer vakedit-hs256-user-jwt"))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED))

        val error = assertThrows(WhisperIntegrationException::class.java) {
            client.getTranscriptionJob(jobId, userJwt = "vakedit-hs256-user-jwt")
        }
        assertEquals(true, error.message?.contains("WHISPER_API_KEY") == true)
        mockServer.verify()
    }

    @Test
    fun `throws clear exception when neither api key nor service credentials are configured`() {
        val client = HttpWhisperStudioClient(
            properties = WhisperProperties(baseUrl = "http://whisper.test/api/v1"),
            whisperRestClientBuilder = RestClient.builder()
        )
        assertThrows(WhisperIntegrationException::class.java) {
            client.getTranscriptionJob(UUID.randomUUID())
        }
    }
}

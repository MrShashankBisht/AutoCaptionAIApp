package com.vakedit.server.service

import com.vakedit.server.domain.AssetType
import com.vakedit.server.domain.ProjectAssetEntity
import com.vakedit.server.domain.ProjectEntity
import com.vakedit.server.dto.CreateProjectRequest
import com.vakedit.server.dto.ProjectAssetRequest
import com.vakedit.server.dto.UpdateProjectRequest
import com.vakedit.server.exception.ForbiddenAccessException
import com.vakedit.server.exception.InvalidRequestException
import com.vakedit.server.exception.OptimisticConflictException
import com.vakedit.server.exception.ResourceNotFoundException
import com.vakedit.server.repository.ProjectAssetRepository
import com.vakedit.server.repository.ProjectRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.Mock
import org.mockito.Mockito
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.mockito.junit.jupiter.MockitoExtension
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import java.time.Instant
import java.util.UUID

@ExtendWith(MockitoExtension::class)
class ProjectServiceTest {

    @Mock
    private lateinit var projectRepository: ProjectRepository

    @Mock
    private lateinit var projectAssetRepository: ProjectAssetRepository

    private lateinit var projectService: ProjectService

    private val ownerId: UUID = UUID.randomUUID()
    private val otherUserId: UUID = UUID.randomUUID()

    @BeforeEach
    fun setUp() {
        projectService = ProjectService(projectRepository, projectAssetRepository)
    }

    @Test
    fun `createProject persists local assets with null S3 placeholders`() {
        `when`(projectRepository.save(anyProject())).thenAnswer { it.arguments[0] }
        `when`(projectAssetRepository.saveAll(anyAssetList())).thenAnswer { it.arguments[0] }

        val response = projectService.createProject(
            ownerId,
            CreateProjectRequest(
                title = "  My Edit  ",
                projectJson = """{"id":"p1","title":"My Edit"}""",
                assets = listOf(
                    ProjectAssetRequest(
                        assetType = AssetType.VIDEO,
                        localStoragePath = "/storage/emulated/0/Movies/clip.mp4",
                        s3Bucket = "ignored-bucket",
                        s3ObjectKey = "ignored-key",
                        s3Region = "us-east-1"
                    )
                )
            )
        )

        assertEquals("My Edit", response.title)
        assertEquals(0L, response.version)
        assertEquals(1, response.assets.size)
        val asset = response.assets.single()
        assertEquals("LOCAL", asset.storageProvider)
        assertEquals("/storage/emulated/0/Movies/clip.mp4", asset.localStoragePath)
        assertNull(asset.s3Bucket)
        assertNull(asset.s3ObjectKey)
        assertNull(asset.s3Region)
    }

    @Test
    fun `getProject throws ForbiddenAccessException when user is not the owner`() {
        val project = sampleProject(ownerId)
        `when`(projectRepository.findByIdAndDeletedAtIsNull(project.id)).thenReturn(project)

        assertThrows(ForbiddenAccessException::class.java) {
            projectService.getProject(otherUserId, project.id)
        }
    }

    @Test
    fun `getProject throws ResourceNotFoundException when project is missing or soft deleted`() {
        val missingId = UUID.randomUUID()
        `when`(projectRepository.findByIdAndDeletedAtIsNull(missingId)).thenReturn(null)

        assertThrows(ResourceNotFoundException::class.java) {
            projectService.getProject(ownerId, missingId)
        }
    }

    @Test
    fun `updateProject increments version when expectedVersion matches`() {
        val project = sampleProject(ownerId, version = 2L)
        `when`(projectRepository.findByIdAndDeletedAtIsNull(project.id)).thenReturn(project)
        `when`(projectRepository.save(anyProject())).thenAnswer { it.arguments[0] }
        `when`(projectAssetRepository.saveAll(anyAssetList())).thenAnswer { it.arguments[0] }

        val updated = projectService.updateProject(
            ownerId,
            project.id,
            UpdateProjectRequest(
                title = "Updated Title",
                projectJson = """{"id":"p1","title":"Updated Title"}""",
                expectedVersion = 2L,
                assets = listOf(
                    ProjectAssetRequest(AssetType.AUDIO, "/local/music.mp3")
                )
            )
        )

        assertEquals("Updated Title", updated.title)
        assertEquals(3L, updated.version)
        assertEquals(1, updated.assets.size)
        verify(projectAssetRepository).deleteAllByProjectId(project.id)
    }

    @Test
    fun `updateProject throws OptimisticConflictException on stale version`() {
        val project = sampleProject(ownerId, version = 3L)
        `when`(projectRepository.findByIdAndDeletedAtIsNull(project.id)).thenReturn(project)

        assertThrows(OptimisticConflictException::class.java) {
            projectService.updateProject(
                ownerId,
                project.id,
                UpdateProjectRequest(
                    title = "Stale Write",
                    projectJson = """{"id":"p1"}""",
                    expectedVersion = 2L
                )
            )
        }
    }

    @Test
    fun `softDeleteProject marks deletedAt for owner and rejects non-owner`() {
        val project = sampleProject(ownerId)
        `when`(projectRepository.findByIdAndDeletedAtIsNull(project.id)).thenReturn(project)

        assertThrows(ForbiddenAccessException::class.java) {
            projectService.softDeleteProject(otherUserId, project.id)
        }

        `when`(projectRepository.save(anyProject())).thenAnswer { it.arguments[0] }
        projectService.softDeleteProject(ownerId, project.id)
        assertNotNull(project.deletedAt)
        verify(projectRepository).save(project)
    }

    @Test
    fun `listProjects filters by updatedAfter when supplied`() {
        val project = sampleProject(ownerId)
        val since = Instant.now().minusSeconds(60)
        `when`(
            projectRepository.findAllByUserIdAndDeletedAtIsNullAndUpdatedAtAfter(
                eqOf(ownerId),
                eqOf(since),
                anyOf(Pageable.unpaged())
            )
        ).thenReturn(PageImpl(listOf(project)))
        `when`(projectAssetRepository.findAllByProjectId(project.id)).thenReturn(
            listOf(
                ProjectAssetEntity(
                    projectId = project.id,
                    assetType = AssetType.IMAGE,
                    localStoragePath = "/local/cover.png"
                )
            )
        )

        val page = projectService.listProjects(ownerId, page = 0, size = 10, updatedAfter = since)
        assertEquals(1, page.totalElements)
        assertEquals(project.id, page.items.single().id)
        assertEquals(1, page.items.single().assets.size)
    }

    @Test
    fun `createProject rejects invalid or non-object projectJson`() {
        assertThrows(InvalidRequestException::class.java) {
            projectService.createProject(
                ownerId,
                CreateProjectRequest(title = "Broken", projectJson = "{not-json")
            )
        }
        assertThrows(InvalidRequestException::class.java) {
            projectService.createProject(
                ownerId,
                CreateProjectRequest(title = "Scalar", projectJson = "\"just-a-string\"")
            )
        }
    }

    private fun sampleProject(userId: UUID, version: Long = 0L) = ProjectEntity(
        id = UUID.randomUUID(),
        userId = userId,
        title = "Sample Project",
        projectJson = """{"id":"sample"}""",
        version = version
    )

    private fun anyProject(): ProjectEntity {
        Mockito.any(ProjectEntity::class.java)
        return sampleProject(ownerId)
    }

    private fun anyAssetList(): List<ProjectAssetEntity> {
        Mockito.anyList<ProjectAssetEntity>()
        return emptyList()
    }

    private inline fun <reified T> anyOf(fallback: T): T {
        Mockito.any(T::class.java)
        return fallback
    }

    private fun <T> eqOf(value: T): T {
        Mockito.eq(value)
        return value
    }
}

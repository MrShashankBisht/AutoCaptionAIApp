package com.vakedit.server.controller

import com.vakedit.server.dto.CreateProjectRequest
import com.vakedit.server.dto.PagedProjectsResponse
import com.vakedit.server.dto.ProjectResponse
import com.vakedit.server.dto.UpdateProjectRequest
import com.vakedit.server.security.requireUserId
import com.vakedit.server.service.ProjectService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Instant
import java.util.UUID

@RestController
@RequestMapping("/api/v1/projects")
@Tag(name = "Projects", description = "JSON VideoProject cloud sync, delta queries, optimistic locking, and soft delete")
class ProjectController(
    private val projectService: ProjectService
) {

    @GetMapping
    @Operation(summary = "List active projects for the authenticated user (paginated, optional delta sync)")
    fun listProjects(
        @AuthenticationPrincipal jwt: Jwt,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "20") size: Int,
        @RequestParam(required = false) updatedAfter: Instant?
    ): PagedProjectsResponse = projectService.listProjects(
        userId = jwt.requireUserId(),
        page = page,
        size = size,
        updatedAfter = updatedAfter
    )

    @GetMapping("/{id}")
    @Operation(summary = "Get a single non-deleted project owned by the authenticated user")
    fun getProject(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID
    ): ProjectResponse = projectService.getProject(jwt.requireUserId(), id)

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a new project snapshot with local asset references")
    fun createProject(
        @AuthenticationPrincipal jwt: Jwt,
        @Valid @RequestBody request: CreateProjectRequest
    ): ProjectResponse = projectService.createProject(jwt.requireUserId(), request)

    @PutMapping("/{id}")
    @Operation(summary = "Update a project snapshot with optimistic locking version check")
    fun updateProject(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID,
        @Valid @RequestBody request: UpdateProjectRequest
    ): ProjectResponse = projectService.updateProject(jwt.requireUserId(), id, request)

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Soft delete a project owned by the authenticated user")
    fun deleteProject(
        @AuthenticationPrincipal jwt: Jwt,
        @PathVariable id: UUID
    ) {
        projectService.softDeleteProject(jwt.requireUserId(), id)
    }
}

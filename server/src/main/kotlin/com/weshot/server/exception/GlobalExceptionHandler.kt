package com.weshot.server.exception

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import java.net.URI

class ResourceNotFoundException(message: String) : RuntimeException(message)
class ForbiddenAccessException(message: String) : RuntimeException(message)
class OptimisticConflictException(message: String) : RuntimeException(message)
class InvalidRequestException(message: String) : RuntimeException(message)
class UnauthorizedException(message: String) : RuntimeException(message)

@RestControllerAdvice
class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException::class)
    fun handleNotFound(ex: ResourceNotFoundException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.NOT_FOUND, "Resource Not Found", ex.message, request)

    @ExceptionHandler(ForbiddenAccessException::class)
    fun handleForbidden(ex: ForbiddenAccessException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.FORBIDDEN, "Forbidden", ex.message, request)

    @ExceptionHandler(OptimisticConflictException::class)
    fun handleConflict(ex: OptimisticConflictException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.CONFLICT, "Version Conflict", ex.message, request)

    @ExceptionHandler(UnauthorizedException::class)
    fun handleUnauthorized(ex: UnauthorizedException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.UNAUTHORIZED, "Unauthorized", ex.message, request)

    @ExceptionHandler(InvalidRequestException::class, IllegalArgumentException::class)
    fun handleBadRequest(ex: RuntimeException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.BAD_REQUEST, "Bad Request", ex.message, request)

    @ExceptionHandler(MethodArgumentNotValidException::class)
    fun handleValidation(ex: MethodArgumentNotValidException, request: HttpServletRequest): ProblemDetail {
        val details = ex.bindingResult.fieldErrors.joinToString("; ") { "${it.field}: ${it.defaultMessage}" }
        return buildProblem(HttpStatus.BAD_REQUEST, "Validation Failed", details.ifBlank { "Invalid request" }, request)
    }

    private fun buildProblem(
        status: HttpStatus,
        title: String,
        detail: String?,
        request: HttpServletRequest
    ): ProblemDetail = ProblemDetail.forStatusAndDetail(status, detail ?: title).apply {
        this.title = title
        this.instance = URI.create(request.requestURI)
    }
}

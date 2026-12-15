package com.vakedit.server.exception

import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.multipart.MaxUploadSizeExceededException
import org.springframework.web.multipart.support.MissingServletRequestPartException
import java.net.URI

class ResourceNotFoundException(message: String) : RuntimeException(message)
class ForbiddenAccessException(message: String) : RuntimeException(message)
class OptimisticConflictException(message: String) : RuntimeException(message)
class InvalidRequestException(message: String) : RuntimeException(message)
class UnauthorizedException(message: String) : RuntimeException(message)
class WhisperIntegrationException(message: String, cause: Throwable? = null) : RuntimeException(message, cause)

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

    @ExceptionHandler(HttpMessageNotReadableException::class)
    fun handleUnreadableMessage(ex: HttpMessageNotReadableException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.BAD_REQUEST, "Malformed Request Body", "Request body is missing or malformed JSON", request)

    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun handleTypeMismatch(ex: MethodArgumentTypeMismatchException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.BAD_REQUEST, "Invalid Parameter", "Invalid value for parameter '${ex.name}'", request)

    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun handleMissingParam(ex: MissingServletRequestParameterException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.BAD_REQUEST, "Missing Parameter", "Required parameter '${ex.parameterName}' is missing", request)

    @ExceptionHandler(MissingServletRequestPartException::class)
    fun handleMissingPart(ex: MissingServletRequestPartException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.BAD_REQUEST, "Missing Multipart Part", "Required multipart part '${ex.requestPartName}' is missing", request)

    @ExceptionHandler(MaxUploadSizeExceededException::class)
    fun handleMaxUploadSize(ex: MaxUploadSizeExceededException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.PAYLOAD_TOO_LARGE, "Payload Too Large", "Uploaded file exceeds maximum allowed size", request)

    @ExceptionHandler(WhisperIntegrationException::class)
    fun handleWhisperIntegration(ex: WhisperIntegrationException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.BAD_GATEWAY, "Transcription Upstream Error", ex.message, request)

    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun handleMethodNotSupported(ex: HttpRequestMethodNotSupportedException, request: HttpServletRequest): ProblemDetail =
        buildProblem(HttpStatus.METHOD_NOT_ALLOWED, "Method Not Allowed", ex.message, request)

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

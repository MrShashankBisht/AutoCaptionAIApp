package com.vakedit.server.controller

import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.beans.factory.annotation.Value
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController

data class ServiceInfoResponse(
    val service: String,
    val status: String,
    val environment: String,
    val version: String,
    val docs: String,
    val health: String
)

@RestController
@Tag(name = "Service", description = "Public service discovery and health links")
class ServiceInfoController(
    @param:Value("\${vakedit.environment:local}")
    private val environment: String
) {

    @GetMapping("/api/v1/info")
    @Operation(summary = "Return VakEdit Server status and documentation links")
    fun getServiceInfo(): ServiceInfoResponse = ServiceInfoResponse(
        service = "vakedit-server",
        status = "UP",
        environment = environment,
        version = "1.0.0",
        docs = "swagger-ui.html",
        health = "actuator/health"
    )
}

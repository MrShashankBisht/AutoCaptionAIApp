package com.weshot.server

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication

@SpringBootApplication
@ConfigurationPropertiesScan
class WeshotServerApplication

fun main(args: Array<String>) {
    runApplication<WeshotServerApplication>(*args)
}

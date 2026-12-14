package com.yeferess.notasvoz

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform

package com.romanianguy.klover.data.servers

import kotlinx.serialization.Serializable

// what runs on the other end of a profile. Only Kavita is built; Komga is here so profiles and merges can name it
@Serializable
enum class ServerKind {
    Kavita,
    Komga,
    ;

    val implemented: Boolean get() = this == Kavita
}

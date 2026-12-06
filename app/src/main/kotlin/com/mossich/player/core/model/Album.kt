package com.mossich.player.core.model

/**
 * Modelo de dominio de un álbum, derivado de agrupar canciones por
 * `(album, albumArtist)`.
 *
 * ## Clave de agrupación
 * La [key] es `"${album}|${albumArtist}"`. Sin campo `album`, se usa
 * el `artist` como fallback.
 *
 * ## Carátula
 * [coverPath] apunta al `path` de la primera canción del grupo con
 * carátula en disco; `null` si ninguna la tiene.
 */
data class Album(
    val key: String,
    val title: String,
    val artist: String,
    val year: Int?,
    val trackCount: Int,
    val coverPath: String?
)

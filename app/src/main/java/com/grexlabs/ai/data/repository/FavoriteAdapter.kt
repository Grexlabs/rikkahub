package com.grexlabs.ai.data.repository

import com.grexlabs.ai.data.db.entity.FavoriteEntity
import com.grexlabs.ai.data.model.FavoriteType

interface FavoriteAdapter<T> {
    val type: FavoriteType

    fun buildRefKey(target: T): String

    fun buildFavoriteEntity(
        target: T,
        existing: FavoriteEntity? = null,
        now: Long = System.currentTimeMillis()
    ): FavoriteEntity
}

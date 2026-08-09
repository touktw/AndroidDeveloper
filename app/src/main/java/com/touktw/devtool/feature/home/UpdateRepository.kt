package com.touktw.devtool.feature.home

import android.content.Context


interface UpdateRepository {
    suspend fun getLatestVersion(): String

    fun downloadLatest()
}


class UpdateRepositoryImpl(
    private val context: Context,
) : UpdateRepository {
    override suspend fun getLatestVersion(): String {
        TODO("Not yet implemented")
    }

    override fun downloadLatest() {
        TODO("Not yet implemented")
    }

}
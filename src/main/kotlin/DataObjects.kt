package org.nara

import kotlinx.serialization.Serializable

@Serializable
data class Result<T>(
    val errors: List<ResultError>,
    val messages: List<ResultMessage>,
    val success: Boolean,
    val result: T?,
    val resultInfo: ResultInfo?
)

@Serializable
data class ResultError(
    val code: Int,
    val message: String,
    val documentationUrl: String?,
    val source: ResultSource?
)

@Serializable
data class ResultSource(
    val pointer: String?
)

@Serializable
data class ResultMessage(
    val code: Int,
    val message: String,
    val documentationUrl: String?,
    val source: ResultSource?
)

@Serializable
data class ResultInfo(
    val count: Int?,
    val page: Int?,
    val perPage: Int?,
    val totalCount: Int?
)

@Serializable
data class ARecordListResult(
    val id: String,
    val name: String,
    val ttl: Int,
    val type: String,
    val comment: String?,
    val content: String?,
    val proxied: Boolean?
)

@Serializable
data class ARecord(
    val name: String,
    val ttl: Int,
    val type: String,
    val comment: String?,
    val content: String?,
    val proxied: Boolean?
)

@Serializable
data class RecordsListQuery(
    val type: String
)
package com.examelon.shared.api

import kotlinx.serialization.Serializable

/** Shared API contract: the server returns it, clients decode it. */
@Serializable
data class HealthResponse(val status: String, val version: String)

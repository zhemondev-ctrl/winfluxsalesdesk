package space.trendflux.winflux.agent

import java.io.IOException

internal fun workspaceAccessRejected(error: Exception): Boolean =
    error is FreshError && error.status in setOf(401, 403)

internal fun workspaceRequestMessage(
    error: Exception,
    acknowledgedWrite: Boolean = false,
    mutating: Boolean = false,
): String {
    val message = when (error) {
        is FreshError -> when {
            error.status == 401 -> "Session expired or sign-in rejected. Sign in again."
            error.status == 403 -> "Access denied. Sign in again or contact your administrator."
            error.code == "23505" -> "This record already exists. Refresh before retrying."
            error.code == "40001" -> "This record has changed. Refresh before retrying."
            error.status == 429 -> "Too many requests. Try again later."
            error.status >= 500 -> "Server temporarily unavailable. Refresh when connected."
            else -> "Request rejected. Check the information and try again."
        }
        is IOException -> "Connection unavailable. Check your network and refresh."
        else -> "Unable to complete request. Refresh or contact support."
    }
    if (acknowledgedWrite) return "Saved successfully, but the workspace could not refresh. " + message
    if (mutating && (error is IOException || error is FreshError && error.status >= 500))
        return "Save outcome not confirmed. Refresh and check the record before submitting again. " + message
    return message
}

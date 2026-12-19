package app.cinekano

private val networkAddress = Regex(
    """(?i)\b(?:https?://|(?:[\p{L}\p{N}][\p{L}\p{N}-]*\.)+\p{L}{2,63}\b|(?:\d{1,3}\.){3}\d{1,3}\b)|\[[0-9a-f:]+:[0-9a-f:]+\]""",
)

internal fun Throwable.uiMessageOr(fallback: String): String =
    message?.takeIf { it.isNotBlank() && !networkAddress.containsMatchIn(it) } ?: fallback

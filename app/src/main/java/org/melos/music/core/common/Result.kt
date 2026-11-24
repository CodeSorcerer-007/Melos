package org.melos.music.core.common

sealed interface MelosResult<out T> {
    data class Success<out T>(val data: T) : MelosResult<T>
    data class Error(val message: String, val cause: Throwable? = null) : MelosResult<Nothing>
    data object Loading : MelosResult<Nothing>
}

inline fun <T> MelosResult<T>.onSuccess(action: (T) -> Unit): MelosResult<T> {
    if (this is MelosResult.Success) action(data)
    return this
}

inline fun <T> MelosResult<T>.onError(action: (String, Throwable?) -> Unit): MelosResult<T> {
    if (this is MelosResult.Error) action(message, cause)
    return this
}

package com.jldaii.akstory.core.common

import kotlinx.coroutines.CancellationException

/** 将操作的可恢复异常包装为失败结果，协程取消与不可恢复错误继续向外传递。 */
suspend fun <T> attempt(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (error: Exception) {
    Result.failure(error)
}

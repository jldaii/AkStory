package com.jldaii.akstory.core.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AsyncTest {
    /** 验证可恢复异常返回失败结果。 */
    @Test
    fun errorsBecomeFailures() = runTest {
        assertTrue(attempt { error("write failed") }.isFailure)
    }

    /** 验证取消异常保留原实例并继续传播。 */
    @Test
    fun cancellationEscapes() = runTest {
        val cancellation = CancellationException()
        try {
            attempt { throw cancellation }
            error("Cancellation must propagate")
        } catch (e: CancellationException) {
            assertSame(cancellation, e)
        }
    }
}

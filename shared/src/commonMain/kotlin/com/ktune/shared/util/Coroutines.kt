package com.ktune.shared.util

import kotlin.coroutines.cancellation.CancellationException

/**
 * [runCatching] と同じだが、コルーチンのキャンセルは握りつぶさずにそのまま投げる。
 * 通信などの suspend 関数を囲むときはこちらを使う（キャンセルを「失敗」と取り違えて、
 * 間違った結果を覚えたり表示したりしないようにするため）。
 */
inline fun <T> runCatchingCancellable(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Result.failure(e)
    }

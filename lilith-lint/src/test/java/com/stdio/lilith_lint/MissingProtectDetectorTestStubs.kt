package com.stdio.lilith_lint

import com.android.tools.lint.checks.infrastructure.TestFiles.kotlin

object MissingProtectDetectorTestStubs {
    val STUBS = arrayOf(
        kotlin("package kotlinx.coroutines\nfun Any.launch(block: suspend () -> Unit): Any = TODO()").indented(),
        kotlin("package test\nfun Any.protect(): Any = TODO()").indented(),
        kotlin(
            """
            package test
            class StatesViewModel {
                val viewModelScope: Any = TODO()
                fun <T> executeOperation(call: () -> Any, operationType: Any? = null, type: Any? = null, onSuccess: (Any) -> Unit = {}): Any = TODO()
                fun <T> executeEmptyOperation(call: () -> Any, onEmpty204: (() -> Unit)? = null): Any = TODO()
                fun <T> executeOperationAndIgnoreData(call: () -> Any, onSuccess: (Any) -> Unit = {}): Any = TODO()
            }
            """
        ).indented()
    )
}

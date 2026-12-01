package com.stdio.lilith_lint

import com.android.tools.lint.checks.infrastructure.TestFiles.kotlin
import com.android.tools.lint.checks.infrastructure.TestLintTask.lint
import com.android.tools.lint.checks.infrastructure.TestMode
import com.example.lint.MissingProtectDetector
import com.stdio.lilith_lint.MissingProtectDetectorTestStubs.STUBS
import org.junit.Test

class MissingProtectDetectorTest {

    private fun run(vararg code: String, expectedErrorCount: Int) {
        val result = lint()
            .allowMissingSdk()
            .files(
                *STUBS,
                kotlin(
                    """
                    package test
                    class TestViewModel : StatesViewModel() {
                        fun test() {
                            viewModelScope.launch {
                                ${code.joinToString("\n")}
                            }
                        }
                    }
                    """
                ).indented()
            )
            .issues(MissingProtectDetector.ISSUE)
            .run()
        if (expectedErrorCount == 0) result.expectClean() else result.expectErrorCount(expectedErrorCount)
    }

    private fun runCustom(classBody: String, expectedErrorCount: Int, skipTestModes: Array<TestMode> = emptyArray()) {
        val result = lint()
            .skipTestModes(*skipTestModes)
            .allowMissingSdk()
            .files(
                *STUBS,
                kotlin(
                    """
                    package test
                    class TestViewModel : StatesViewModel() {
                        $classBody
                    }
                    """
                ).indented()
            )
            .issues(MissingProtectDetector.ISSUE)
            .run()
        if (expectedErrorCount == 0) result.expectClean() else result.expectErrorCount(expectedErrorCount)
    }

    @Test
    fun `reports when executeOperation is called in launch without protect`() {
        run("executeOperation({ null }, Any::class)", expectedErrorCount = 1)
    }

    @Test
    fun `no error when protect is called`() {
        run("executeOperation({ null }, Any::class).protect()", expectedErrorCount = 0)
    }

    @Test
    fun `no error when result is assigned to val`() {
        run("val state = executeOperation({ null }, Any::class)", expectedErrorCount = 0)
    }

    @Test
    fun `no error when another expression follows the call`() {
        run(
            "executeOperation({ null }, Any::class)",
            "println(\"done\")",
            expectedErrorCount = 0
        )
    }

    @Test
    fun `reports for executeEmptyOperation`() {
        run("executeEmptyOperation({ null })", expectedErrorCount = 1)
    }

    @Test
    fun `reports for executeOperationAndIgnoreData`() {
        run("executeOperationAndIgnoreData({ null })", expectedErrorCount = 1)
    }

    @Test
    fun `reports for launch without receiver`() {
        runCustom(
            classBody = """
                fun test() {
                    launch {
                        executeOperation({ null }, Any::class)
                    }
                }
            """,
            expectedErrorCount = 1
        )
    }

    @Test
    fun `no error when chained with collect`() {
        run("executeOperation({ null }, Any::class).protect().collect { }", expectedErrorCount = 0)
    }

    @Test
    fun `no error when result flows through collectLatest`() {
        run("executeOperation({ null }, Any::class).collectLatest { }", expectedErrorCount = 0)
    }

    @Test
    fun `no error when assigned to var`() {
        run("var state = executeOperation({ null }, Any::class)", expectedErrorCount = 0)
    }

    @Test
    fun `no error when assigned to field`() {
        runCustom(
            classBody = """
                var cached: Any? = null
                fun test() {
                    viewModelScope.launch {
                        cached = executeOperation({ null }, Any::class)
                    }
                }
            """,
            expectedErrorCount = 0
        )
    }

    @Test
    fun `no error when result is passed to another call`() {
        run("consume(executeOperation({ null }, Any::class))", expectedErrorCount = 0)
    }

    @Test
    fun `error when call is inside if`() {
        run("if (true) { executeOperation({ null }, Any::class) }", expectedErrorCount = 1)
    }

    @Test
    fun `reports with named arguments`() {
        run("executeOperation(call = { null }, type = Any::class)", expectedErrorCount = 1)
    }

    @Test
    fun `reports with this-receiver`() {
        run("this.executeOperation({ null }, Any::class)", expectedErrorCount = 1)
    }

    @Test
    fun `reports for call spanning multiple lines`() {
        run(
            "executeOperation(",
            "    { null },",
            "    Any::class",
            ")",
            expectedErrorCount = 1
        )
    }

    @Test
    fun `reports only the actual violation`() {
        run(
            "executeOperation({ null }, Any::class)",
            "executeEmptyOperation({ null })",
            expectedErrorCount = 1
        )
    }

    @Test
    fun `reports inside nested launch`() {
        runCustom(
            classBody = """
                fun test() {
                    viewModelScope.launch {
                        viewModelScope.launch {
                            executeOperation({ null }, Any::class)
                        }
                    }
                }
            """,
            expectedErrorCount = 1
        )
    }

    @Test
    fun `no error outside launch`() {
        runCustom(
            classBody = """
                fun test() {
                    executeOperation({ null }, Any::class)
                }
            """,
            expectedErrorCount = 0
        )
    }

    @Test
    fun `no error for other view models`() {
        val result = lint()
            .allowMissingSdk()
            .files(
                *STUBS,
                kotlin(
                    """
                    package test
                    class PlainViewModel {
                        fun test() {
                            kotlinx.coroutines.GlobalScope.launch {
                                executeOperation({ null }, Any::class)
                            }
                        }
                    }
                    """
                ).indented()
            )
            .issues(MissingProtectDetector.ISSUE)
            .run()
        result.expectClean()
    }

    @Test
    fun `trailing lambda consumes result - no error`() {
        runCustom(
            classBody = """
            fun test() {
                launch {
                    executeOperation(
                        call = { repository.calculateResult(test.id, test.courseId, userQuestions) },
                        type = TestResult::class
                    ) {
                        consume(it)
                    }
                }
            }
        """,
            expectedErrorCount = 0,
            skipTestModes = arrayOf(TestMode.REORDER_ARGUMENTS)
        )
    }

    @Test
    fun `named onSuccess still requires protect`() {
        runCustom(
            classBody = """
            fun test() {
                launch {
                    executeOperation(
                        call = { repository.calculateResult(test.id, test.courseId, userQuestions) },
                        type = TestResult::class,
                        onSuccess = {
                            consume(it)
                        }
                    )
                }
            }
        """,
            expectedErrorCount = 1,
            skipTestModes = arrayOf(TestMode.REORDER_ARGUMENTS)
        )
    }

}

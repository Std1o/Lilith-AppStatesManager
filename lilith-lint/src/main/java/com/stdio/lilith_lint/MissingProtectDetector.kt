package com.example.lint

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.*
import com.intellij.psi.PsiElement
import org.jetbrains.kotlin.psi.*
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement

class MissingProtectDetector : Detector(), SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> =
        listOf(UCallExpression::class.java)

    override fun createUastHandler(context: JavaContext): UElementHandler =
        object : UElementHandler() {
            override fun visitCallExpression(node: UCallExpression) {
                if (node.methodName !in TARGETS) return
                checkCall(node, context)
            }
        }

    private fun checkCall(call: UCallExpression, context: JavaContext) {
        val psi = call.sourcePsi as? KtCallExpression ?: return

        val consumedByCallback = psi.lambdaArguments.isNotEmpty() ||
                psi.valueArguments.any { arg ->
                    val name = arg.getArgumentName()?.asName?.asString()
                    name != null && name != "call" &&
                            arg.getArgumentExpression() is KtLambdaExpression
                }
        if (consumedByCallback) return

        var cur: PsiElement = psi
        var body: KtBlockExpression? = null

        // Поднимаемся по PSI до блока, попутно проверяя «потребление» результата
        loop@ while (true) {
            val parent = cur.parent ?: return
            when (parent) {
                is KtBlockExpression -> {
                    body = parent; break@loop
                }

                is KtQualifiedExpression -> {
                    // .protect() / .collect() в цепочке — результат обработан
                    val sel = (parent.selectorExpression as? KtCallExpression)
                        ?.calleeExpression?.text
                        ?: (parent.selectorExpression as? KtNameReferenceExpression)
                            ?.getReferencedName()
                    if (sel in HANDLED_SELECTORS) return
                    cur = parent
                }

                // результат присвоен в val/var, присваиванию, возвращён из функции,
                // или передан аргументом в другой вызов (consume(...) и т.п.)
                is KtProperty, is KtOperationExpression, is KtReturnExpression,
                is KtValueArgument -> return

                else -> cur = parent
            }
        }
        var block = body ?: return

        // Вызов должен быть последним выражением блока
        if (block.statements.lastOrNull() !== cur) return

        // Блок может вести к телу лямбды через tail-ветки:
        // if/when/try, сами стоящие последними в охватывающем блоке
        var fnLiteral: KtFunctionLiteral? = null
        while (true) {
            when (val owner = block.parent) {
                is KtFunctionLiteral -> {
                    fnLiteral = owner; break
                }

                is KtContainerNode -> {
                    // Прозрачная обёртка тела if/when: сам блок — тело конструкции,
                    // поднимаемся дальше к самой конструкции
                    when (val ctrl = owner.parent) {
                        is KtIfExpression -> block = ctrl.asTailOfBlock() ?: return
                        is KtWhenEntry -> {
                            val whenExpr = ctrl.parent as? KtWhenExpression ?: return
                            block = whenExpr.asTailOfBlock() ?: return
                        }

                        else -> return
                    }
                }

                is KtIfExpression -> {
                    // Ветка без обёртки (страховка на случай прямой вложенности)
                    if (block !== owner.then && block !== owner.`else`) return
                    block = owner.asTailOfBlock() ?: return
                }

                is KtWhenEntry -> {
                    val whenExpr = owner.parent as? KtWhenExpression ?: return
                    block = whenExpr.asTailOfBlock() ?: return
                }

                is KtTryExpression -> {
                    block = owner.asTailOfBlock() ?: return
                }

                else -> return
            }
        }
        val lambda = fnLiteral?.parent as? KtLambdaExpression ?: return

        // Лямбда должна быть передана в launch
        var p: PsiElement? = lambda.parent
        var launch: KtCallExpression? = null
        while (p != null) {
            if (p is KtCallExpression) {
                launch = p; break
            }
            p = p.parent
        }
        if (launch?.calleeExpression?.text?.substringBefore('<')?.trim() != "launch") return

        context.report(
            ISSUE, call, context.getLocation(call),
            "When `${call.methodName}()` is called in `launch` and its result is not needed, " +
                    "you must call `.protect()`, because otherwise, the Kotlin compiler will " +
                    "convert the return type of the lambda function to `Unit`."
        )
    }

    // Возвращает охватывающий блок, если конструкция — его последнее выражение
    private fun PsiElement.asTailOfBlock(): KtBlockExpression? {
        val parentBlock = parent as? KtBlockExpression ?: return null
        return if (parentBlock.statements.lastOrNull() === this) parentBlock else null
    }

    companion object {
        private val TARGETS = setOf(
            "executeOperation",
            "executeEmptyOperation",
            "executeOperationAndIgnoreData"
        )

        private val HANDLED_SELECTORS = setOf("protect", "collect", "collectLatest")

        private val IMPLEMENTATION = Implementation(
            MissingProtectDetector::class.java,
            Scope.JAVA_FILE_SCOPE
        )

        val ISSUE: Issue = Issue.create(
            id = "MissingProtectCall",
            briefDescription = "Missing protect() on call",
            explanation = "\n1.) If passed method returns Flow, make sure that you are calling .collect{}\n" +
                    "2.) You can create val with result of this method, if you need to. It will help\n" +
                    "3.) Else call protect() extension on your calling",
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = IMPLEMENTATION
        )
    }
}

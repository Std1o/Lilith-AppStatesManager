package com.stdio.lilith.domain.operationState

import stdio.lilith.annotations.OperationState

@OperationState
sealed interface MainScreenEventsChild<out R> {
    data class ShowSuccessToast(val text: String) : MainScreenEventsChild<String>
}
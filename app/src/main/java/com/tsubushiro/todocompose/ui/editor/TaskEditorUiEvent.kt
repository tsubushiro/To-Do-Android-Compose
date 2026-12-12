package com.tsubushiro.todocompose.ui.editor

sealed interface TaskEditorUiEvent {
    /**
     * 一覧画面へ戻る。
     * 非厳密アラームへフォールバックした場合は遷移先（一覧画面）の Snackbar で設定誘導を行う。
     */
    data class NavigateBack(
        val showInexactAlarmNotice: Boolean = false,
    ) : TaskEditorUiEvent

    data class ShowErrorMessage(
        val message: String,
    ) : TaskEditorUiEvent
}

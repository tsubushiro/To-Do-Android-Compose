package com.tsubushiro.todocompose.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.tsubushiro.todocompose.ui.editor.TaskEditorScreen
import com.tsubushiro.todocompose.ui.list.TaskListScreen

private const val KEY_SHOW_INEXACT_ALARM_NOTICE = "show_inexact_alarm_notice"

@Composable
fun ToDoNavHost(
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    NavHost(
        navController = navController,
        startDestination = ToDoRoute.TaskList,
        modifier = modifier,
    ) {
        composable<ToDoRoute.TaskList> { backStackEntry ->
            val showInexactAlarmNotice by backStackEntry.savedStateHandle
                .getStateFlow(KEY_SHOW_INEXACT_ALARM_NOTICE, false)
                .collectAsStateWithLifecycle()

            TaskListScreen(
                onNavigateToCreate = {
                    navController.navigate(ToDoRoute.TaskEditor(taskId = null))
                },
                onNavigateToEdit = { taskId ->
                    navController.navigate(ToDoRoute.TaskEditor(taskId = taskId))
                },
                showInexactAlarmNotice = showInexactAlarmNotice,
                onDismissInexactAlarmNotice = {
                    backStackEntry.savedStateHandle[KEY_SHOW_INEXACT_ALARM_NOTICE] = false
                },
            )
        }

        composable<ToDoRoute.TaskEditor> {
            TaskEditorScreen(
                onNavigateBack = { showInexactAlarmNotice ->
                    if (showInexactAlarmNotice) {
                        navController.previousBackStackEntry
                            ?.savedStateHandle
                            ?.set(KEY_SHOW_INEXACT_ALARM_NOTICE, true)
                    }
                    navController.popBackStack()
                },
            )
        }
    }
}

package ru.posttrack.mobile

import androidx.compose.ui.window.ComposeUIViewController
import androidx.lifecycle.viewmodel.compose.viewModel
import io.ktor.client.engine.darwin.Darwin
import platform.UIKit.UIViewController

fun MainViewController(): UIViewController = ComposeUIViewController {
    val model = viewModel {
        PostViewModel(PostApi(Darwin.create()), "http://127.0.0.1:18080")
    }
    PostTrack(model)
}

package ru.posttrack.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel
import io.ktor.client.engine.okhttp.OkHttp

@Composable
fun AndroidApp() {
    val model = viewModel {
        val engine = OkHttp.create { config { retryOnConnectionFailure(false) } }
        PostViewModel(PostApi(engine), "http://10.0.2.2:18080")
    }
    BackHandler(enabled = model.screen != Screen.Home || model.busy != null) { model.back() }
    PostTrack(model)
}

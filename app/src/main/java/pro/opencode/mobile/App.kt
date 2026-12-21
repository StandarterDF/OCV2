package pro.opencode.mobile

import android.app.Application

class App : Application() {
    /** Process-wide view model so the SSE connection survives activity recreation and background work. */
    val viewModel: AppViewModel by lazy { AppViewModel(this) }
}

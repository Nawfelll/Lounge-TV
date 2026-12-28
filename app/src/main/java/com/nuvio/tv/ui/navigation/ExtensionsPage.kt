package com.nuvio.tv.ui.navigation

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/** Opens the extensions from any screen that cannot play a title without one. Back returns to that screen. */
internal object ExtensionsPage {
    private val _requests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val requests = _requests.asSharedFlow()

    fun open() {
        _requests.tryEmit(Unit)
    }
}

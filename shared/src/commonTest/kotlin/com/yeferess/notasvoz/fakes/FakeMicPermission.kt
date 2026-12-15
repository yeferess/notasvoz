package com.yeferess.notasvoz.fakes

import com.yeferess.notasvoz.platform.MicPermission

class FakeMicPermission(var granted: Boolean = true) : MicPermission {
    var requests = 0
        private set

    override fun isGranted() = granted

    override fun request() {
        requests++
    }
}

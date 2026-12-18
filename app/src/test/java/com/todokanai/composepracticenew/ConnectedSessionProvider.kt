package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.RemoteProtocolSettings
import com.todokanai.composepracticenew.model.RemoteSession
import com.todokanai.composepracticenew.model.RemoteStorageItem
import com.todokanai.composepracticenew.repository.RemoteSessionProvider

internal object ConnectedSessionProvider : RemoteSessionProvider {
    val session = RemoteSession(1, RemoteStorageItem(name = "server", address = "host", port = 21, userId = "user", password = "password", settings = RemoteProtocolSettings.Ftp("UTF-8")))

    override fun current(): RemoteSession? = session
}

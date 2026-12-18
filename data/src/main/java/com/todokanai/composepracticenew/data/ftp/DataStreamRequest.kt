package com.todokanai.composepracticenew.data.ftp

import java.io.Closeable
import java.io.InputStream
import java.io.OutputStream

internal sealed class DataStreamRequest<S : Closeable>(val command: FtpDataCommand) {

    abstract fun open(client: FtpCommandClient): S?

    data object List : DataStreamRequest<InputStream>(FtpDataCommand.LIST) {
        override fun open(client: FtpCommandClient): InputStream? = client.openListStream()
    }

    data class Mlsd(val pathname: String) : DataStreamRequest<InputStream>(FtpDataCommand.MLSD) {
        override fun open(client: FtpCommandClient): InputStream? = client.openMlsdStream(pathname)
    }

    data class Retrieve(val remote: String) : DataStreamRequest<InputStream>(FtpDataCommand.RETR) {
        override fun open(client: FtpCommandClient): InputStream? = client.retrieveFileStream(remote)
    }

    data class Store(val remote: String) : DataStreamRequest<OutputStream>(FtpDataCommand.STOR) {
        override fun open(client: FtpCommandClient): OutputStream? = client.storeFileStream(remote)
    }
}

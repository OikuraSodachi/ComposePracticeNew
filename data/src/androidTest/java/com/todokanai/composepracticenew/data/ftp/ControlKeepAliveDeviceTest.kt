package com.todokanai.composepracticenew.data.ftp

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

@RunWith(AndroidJUnit4::class)
class ControlKeepAliveDeviceTest {

    @Test
    fun kernelProbesTheIdleConnectionWithinTheInterval() = withConnection { socket, peer ->
        enableControlKeepAlive(socket)

        val timer = keepAliveTimerOf(socket)
        val seconds = Regex("""timer:\(keepalive,(\d+)sec""").find(timer)?.groupValues?.get(1)?.toInt()
        assertTrue(timer, seconds != null && seconds in CONTROL_KEEPALIVE_SECONDS - 10..CONTROL_KEEPALIVE_SECONDS)

        socket.getOutputStream().write(7)
        assertEquals(7, peer.getInputStream().read())
    }

    @Test
    fun closedSocketFailsWithIoException() = withConnection { socket, _ ->
        socket.close()

        assertThrows(IOException::class.java) { enableControlKeepAlive(socket) }
    }

    private fun withConnection(block: (Socket, Socket) -> Unit) {
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            Socket(server.inetAddress, server.localPort).use { socket ->
                server.accept().use { peer -> block(socket, peer) }
            }
        }
    }

    private fun keepAliveTimerOf(socket: Socket): String {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("ss -tno")
        return ParcelFileDescriptor.AutoCloseInputStream(output).bufferedReader().use { reader ->
            reader.readLines().first { Regex(""":${socket.localPort}\s+\S+:${socket.port}\s""").containsMatchIn(it) }
        }
    }
}

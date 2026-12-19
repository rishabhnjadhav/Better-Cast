package app.bettercast

import app.bettercast.http.PeerPolicy
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress

class PeerPolicyTest {
    private fun allowed(ip: String) = PeerPolicy.isAllowed(InetAddress.getByName(ip))

    @Test fun privateAndLocalAreAllowed() {
        for (ip in listOf("127.0.0.1", "192.168.1.20", "10.1.2.3", "172.16.5.5", "169.254.10.1", "fd00::1", "fe80::1"))
            assertEquals(ip, true, allowed(ip))
    }

    @Test fun publicAndCgnatAreRefused() {
        for (ip in listOf("8.8.8.8", "100.64.0.1", "2001:4860:4860::8888"))
            assertEquals(ip, false, allowed(ip))
    }
}

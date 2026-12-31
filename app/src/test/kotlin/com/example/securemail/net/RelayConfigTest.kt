package com.example.securemail.net

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayConfigTest {
  @Test
  fun detectsLocalNetworkHosts() {
    assertTrue(isLocalNetworkHost("10.0.2.2"))
    assertTrue(isLocalNetworkHost("10.227.105.130"))
    assertTrue(isLocalNetworkHost("172.16.0.1"))
    assertTrue(isLocalNetworkHost("192.168.1.20"))
    assertTrue(isLocalNetworkHost("169.254.10.2"))
    assertTrue(isLocalNetworkHost("localhost"))
    assertTrue(isLocalNetworkHost("relay.local"))
    assertTrue(isLocalNetworkHost("relay"))
  }

  @Test
  fun ignoresPublicHosts() {
    assertFalse(isLocalNetworkHost("test.mosquitto.org"))
    assertFalse(isLocalNetworkHost("8.8.8.8"))
    assertFalse(isLocalNetworkHost("172.32.0.1"))
    assertFalse(isLocalNetworkHost("example.com"))
    assertFalse(isLocalNetworkHost(""))
  }
}

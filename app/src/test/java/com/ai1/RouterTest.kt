package com.ai1

import com.ai1.routing.AiRequest
import com.ai1.routing.CloudPolicy
import com.ai1.routing.Conditions
import com.ai1.routing.Kind
import com.ai1.routing.Route
import com.ai1.routing.RoutingRules
import com.ai1.routing.route
import org.junit.Assert.assertTrue
import org.junit.Test

class RouterTest {
    private val rules = RoutingRules()
    private val good = Conditions(
        deviceReady = true,
        online = true,
        metered = false,
        powerSave = false,
        thermal = 0,
        cloudPolicy = CloudPolicy.ALLOWED,
    )

    @Test
    fun privateNeverGoesToCloud() {
        val longText = "x".repeat(10_000)
        val r = route(AiRequest(Kind.SUMMARY, longText, private = true), good, rules)
        assertTrue(r is Route.Blocked)
    }

    @Test
    fun offlineUsesDevice() {
        val r = route(AiRequest(Kind.SUMMARY, "hello"), good.copy(online = false), rules)
        assertTrue(r is Route.Device)
    }

    @Test
    fun notDownloadedUsesCloud() {
        val r = route(AiRequest(Kind.SHORT, "hello"), good.copy(deviceReady = false), rules)
        assertTrue(r is Route.Cloud)
    }

    @Test
    fun wifiOnlyOnMobileDataUsesDevice() {
        val c = good.copy(metered = true, cloudPolicy = CloudPolicy.WIFI_ONLY)
        assertTrue(route(AiRequest(Kind.SUMMARY, "hello"), c, rules) is Route.Device)
    }
}
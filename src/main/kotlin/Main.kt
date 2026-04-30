package org.nara

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.http.HttpHeaders
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy.Builtins.SnakeCase
import net.mm2d.upnp.ControlPointFactory
import kotlin.system.exitProcess

private const val AUTH_TOKEN = "vdnpuGI5nvMOOyuo-iO3T4zpe82Gj1gXfudTLLgZ"
private const val BASE_URL = "https://api.cloudflare.com/client/v4"
private const val ZONE_ID = "bbc495ce439c2c27e1b2479e33469b51"
private const val ROUTER_IP = "192.168.1.1"

@OptIn(ExperimentalSerializationApi::class)
suspend fun main() {
    val externalIp = resolveExternalIp() ?: run {
        System.err.println("ERROR: Could not determine external IP")
        exitProcess(1)
    }

    println("External IP: $externalIp")
    updateDnsRecords(externalIp)
}

private fun resolveExternalIp(): String? {
    val cp = ControlPointFactory.create()
    cp.initialize()
    cp.start()
    cp.search("upnp:rootdevice")

    var lastSearch = System.currentTimeMillis()
    var lastDeviceLog = 0L

    val router = pollUntil(timeoutMs = 180_000) {
        val now = System.currentTimeMillis()

        // Re-issue search every 10s — multicast packets can be dropped
        if (now - lastSearch >= 10_000) {
            cp.search("upnp:rootdevice")
            lastSearch = now
        }

        // Log all discovered devices every 15s to help diagnose mismatches
        if (now - lastDeviceLog >= 15_000 && cp.deviceList.isNotEmpty()) {
            cp.deviceList.forEach { println("UPnP found: ip=${it.ipAddress} type=${it.deviceType}") }
            lastDeviceLog = now
        }

        Thread.sleep(500)

        cp.deviceList.find {
            it.ipAddress == ROUTER_IP &&
                it.deviceType == "urn:schemas-upnp-org:device:InternetGatewayDevice:1"
        }
    }

    if (router == null) {
        System.err.println("ERROR: Router not found via UPnP within 180s")
        if (cp.deviceList.isEmpty()) {
            System.err.println("  No UPnP devices were discovered at all — check network interface binding")
        } else {
            System.err.println("  Devices found but none matched ip=$ROUTER_IP:")
            cp.deviceList.forEach { System.err.println("    ip=${it.ipAddress} type=${it.deviceType}") }
        }
        cp.stop()
        cp.terminate()
        return null
    }

    val wanDevice = router
        .findDeviceByType("urn:schemas-upnp-org:device:WANDevice:1")
        ?.findDeviceByType("urn:schemas-upnp-org:device:WANConnectionDevice:1")

    val action = wanDevice?.findAction("GetExternalIPAddress")
    if (action == null) {
        System.err.println("ERROR: GetExternalIPAddress action not available")
        cp.stop()
        cp.terminate()
        return null
    }

    var externalIp: String? = null
    action.invoke(
        argumentValues = emptyMap(),
        onResult = { externalIp = it["NewExternalIPAddress"] },
        onError = { System.err.println("UPnP error: $it") }
    )

    pollUntil(timeoutMs = 10_000) { externalIp }

    cp.stop()
    cp.terminate()

    return externalIp
}

@OptIn(ExperimentalSerializationApi::class)
private suspend fun updateDnsRecords(externalIp: String) {
    val client = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json {
                namingStrategy = SnakeCase
                ignoreUnknownKeys = true
            })
        }
    }

    client.use {
        val records = client
            .get("$BASE_URL/zones/$ZONE_ID/dns_records") {
                header(HttpHeaders.Authorization, "Bearer $AUTH_TOKEN")
                header(HttpHeaders.ContentType, "application/json")
                setBody(RecordsListQuery(type = "A"))
            }
            .body<Result<List<ARecordListResult>>>()
            .result ?: return

        var updated = 0
        for (record in records) {
            if (record.content != externalIp) {
                client.patch("$BASE_URL/zones/$ZONE_ID/dns_records/${record.id}") {
                    header(HttpHeaders.Authorization, "Bearer $AUTH_TOKEN")
                    header(HttpHeaders.ContentType, "application/json")
                    setBody(record.copy(content = externalIp))
                }
                println("Updated ${record.name}: ${record.content} -> $externalIp")
                updated++
            }
        }

        if (updated == 0) println("All records already up to date")
    }
}

private fun <T : Any> pollUntil(timeoutMs: Long, check: () -> T?): T? {
    val deadline = System.currentTimeMillis() + timeoutMs
    while (System.currentTimeMillis() < deadline) {
        val result = check()
        if (result != null) return result
        Thread.sleep(200)
    }
    return null
}

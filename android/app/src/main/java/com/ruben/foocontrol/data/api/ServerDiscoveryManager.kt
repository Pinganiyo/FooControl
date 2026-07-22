package com.ruben.foocontrol.data.api

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit

class ServerDiscoveryManager(private val context: Context) {

    private val client = OkHttpClient.Builder()
        .connectTimeout(400, TimeUnit.MILLISECONDS)
        .readTimeout(400, TimeUnit.MILLISECONDS)
        .build()

    suspend fun discoverServer(
        ports: List<Int> = listOf(8880, 8881, 8080),
        onProgress: (String) -> Unit
    ): String? = withContext(Dispatchers.IO) {
        val localIp = getLocalIpAddress()
        if (localIp == null) {
            onProgress("Wi-Fi not connected")
            return@withContext null
        }

        val prefix = localIp.substringBeforeLast(".") + "."
        onProgress("Scanning subnet $prefix*...")

        val jobs = mutableListOf<Deferred<String?>>()

        for (host in 1..254) {
            val ip = "$prefix$host"
            for (port in ports) {
                jobs.add(async {
                    pingServer(ip, port)
                })
            }
        }

        // Return first discovered valid server
        for (job in jobs) {
            val result = job.await()
            if (result != null) {
                jobs.forEach { it.cancel() }
                return@withContext result
            }
        }

        null
    }

    private fun pingServer(ip: String, port: Int): String? {
        val url = "http://$ip:$port/api/player"
        return try {
            val request = Request.Builder().url(url).build()
            val response = client.newCall(request).execute()
            if (response.isSuccessful && response.body?.string()?.contains("player") == true) {
                "http://$ip:$port"
            } else null
        } catch (e: Exception) {
            null
        }
    }

    private fun getLocalIpAddress(): String? {
        try {
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ipInt = wifiManager.connectionInfo.ipAddress
            if (ipInt != 0) {
                return String.format(
                    "%d.%d.%d.%d",
                    ipInt and 0xff,
                    ipInt shr 8 and 0xff,
                    ipInt shr 16 and 0xff,
                    ipInt shr 24 and 0xff
                )
            }
            // Fallback to NetworkInterface
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val intf = interfaces.nextElement()
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (!addr.isLoopbackAddress && addr is InetAddress) {
                        val hostAddress = addr.hostAddress
                        if (hostAddress != null && hostAddress.contains(".")) {
                            return hostAddress
                        }
                    }
                }
            }
        } catch (e: Exception) { }
        return null
    }
}

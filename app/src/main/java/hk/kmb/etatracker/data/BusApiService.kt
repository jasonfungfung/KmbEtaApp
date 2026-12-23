package hk.kmb.etatracker.data

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class BusApiService {
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    fun fetchJson(url: String, timeoutSeconds: Long? = null): String {
        val client = if (timeoutSeconds != null) {
            httpClient.newBuilder()
                .readTimeout(timeoutSeconds, TimeUnit.SECONDS)
                .callTimeout(timeoutSeconds + 5, TimeUnit.SECONDS)
                .build()
        } else {
            httpClient
        }
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} for $url")
            }
            return response.body?.string() ?: throw IOException("Empty response body")
        }
    }

    fun downloadToBytes(url: String): ByteArray {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .header("Accept", "application/json")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code} for $url")
            }
            return response.body?.bytes() ?: throw IOException("Empty response body")
        }
    }

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 KmbEtaApp/1.0"

        const val KMB_ROUTE_LIST = "https://data.etabus.gov.hk/v1/transport/kmb/route/"
        const val KMB_STOP_LIST = "https://data.etabus.gov.hk/v1/transport/kmb/stop/"
        const val ROUTE_FARE_LIST = "https://data.hkbus.app/routeFareList.min.json"

        fun kmbRouteStopUrl(route: String, direction: String, serviceType: String): String =
            "https://data.etabus.gov.hk/v1/transport/kmb/route-stop/$route/$direction/$serviceType"

        fun kmbEtaUrl(stopId: String, route: String, serviceType: String): String =
            "https://data.etabus.gov.hk/v1/transport/kmb/eta/$stopId/$route/$serviceType"

        fun ctbRouteStopUrl(route: String, direction: String): String =
            "https://rt.data.gov.hk/v2/transport/citybus/route-stop/CTB/$route/$direction"

        fun ctbStopUrl(stopId: String): String =
            "https://rt.data.gov.hk/v2/transport/citybus/stop/$stopId"

        fun ctbEtaUrl(stopId: String, route: String): String =
            "https://rt.data.gov.hk/v2/transport/citybus/eta/CTB/$stopId/$route"
    }
}

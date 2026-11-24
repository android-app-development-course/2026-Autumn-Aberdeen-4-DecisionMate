package com.decisionmate.app

import android.Manifest.permission.ACCESS_COARSE_LOCATION
import android.Manifest.permission.ACCESS_FINE_LOCATION
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlin.coroutines.resume

internal class NearbySearchException(message: String) : Exception(message)

internal fun Context.canUseNearbyLocation(): Boolean =
    ContextCompat.checkSelfPermission(this, ACCESS_COARSE_LOCATION) == PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(this, ACCESS_FINE_LOCATION) == PERMISSION_GRANTED

internal class NearbyRestaurants(private val context: Context, private val key: String) {
    val isConfigured: Boolean get() = key.isNotBlank()

    suspend fun search(radiusMeters: Int, meal: MealOption? = null): List<Restaurant> {
        if (!isConfigured) throw NearbySearchException("当前安装包尚未配置高德地图服务。")
        val location = currentLocation()
        val gps = String.format(Locale.US, "%.6f,%.6f", location.longitude, location.latitude)
        return try {
            withContext(Dispatchers.IO) {
                val converted = fetch("/v3/assistant/coordinate/convert", "locations" to gps, "coordsys" to "gps")
                    .stringValue("locations")
                    ?.let(::formatAmapLocation)
                    ?: throw NearbySearchException("高德地图暂时无法转换定位，请稍后重试。")
                ensureActive()
                fun around(keyword: String?): List<Restaurant> {
                    val fields = mutableListOf(
                        "location" to converted,
                        "types" to "050000",
                        "radius" to radiusMeters.toString(),
                        "sortrule" to "distance",
                        "show_fields" to "business",
                        "page_size" to "25"
                    )
                    keyword?.let { fields.add("keywords" to it) }
                    return parseRestaurants(fetch("/v5/place/around", *fields.toTypedArray()))
                }
                val exact = around(meal?.name)
                val category = meal?.let(RestaurantRanking::mealType)
                if (category != null && category != meal.name) {
                    ensureActive()
                    val broader = try { around(category) } catch (e: NearbySearchException) {
                        if (exact.isEmpty()) throw e else emptyList()
                    } catch (e: IOException) {
                        if (exact.isEmpty()) throw e else emptyList()
                    }
                    (exact + broader).distinctBy { it.id }
                } else exact
            }
        } catch (_: IOException) {
            throw NearbySearchException("暂时无法连接高德地图，请检查网络后重试。")
        } catch (_: JSONException) {
            throw NearbySearchException("高德地图返回了无法读取的数据，请稍后重试。")
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun currentLocation(): Location {
        if (!context.canUseNearbyLocation()) {
            throw NearbySearchException("请允许 DecisionMate 在使用期间获取位置。")
        }
        val manager = context.getSystemService(LocationManager::class.java)
        if (manager == null || !LocationManagerCompat.isLocationEnabled(manager)) {
            throw NearbySearchException("请打开系统定位，再搜索附近餐厅。")
        }
        val precise = ContextCompat.checkSelfPermission(context, ACCESS_FINE_LOCATION) == PERMISSION_GRANTED
        val candidates = buildList {
            if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
            if (precise) add(LocationManager.GPS_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }
        try {
            for (provider in candidates.filter { it in manager.allProviders && manager.isProviderEnabled(it) }) {
                val location = withTimeoutOrNull(7_000) {
                    suspendCancellableCoroutine { continuation ->
                        val signal = CancellationSignal()
                        continuation.invokeOnCancellation { signal.cancel() }
                        LocationManagerCompat.getCurrentLocation(
                            manager, provider, signal, ContextCompat.getMainExecutor(context)
                        ) { continuation.resume(it) }
                    }
                }
                if (location != null) return location
            }
        } catch (_: SecurityException) {
            throw NearbySearchException("定位权限已变更，请重新授权后重试。")
        } catch (_: IllegalArgumentException) {
            throw NearbySearchException("定位服务状态已变更，请重试。")
        }
        throw NearbySearchException("暂时无法获取当前位置，请确认定位已开启，或到开阔处重试。")
    }

    private fun fetch(path: String, vararg parameters: Pair<String, String>): JSONObject {
        val uri = "https://restapi.amap.com".toUri().buildUpon().path(path)
        for ((name, value) in parameters) uri.appendQueryParameter(name, value)
        uri.appendQueryParameter("key", key)
        val connection = URL(uri.build().toString()).openConnection() as HttpsURLConnection
        connection.connectTimeout = 7_000
        connection.readTimeout = 7_000
        connection.instanceFollowRedirects = false
        connection.useCaches = false
        try {
            if (connection.responseCode != 200) {
                throw NearbySearchException("高德地图服务暂时不可用，请稍后重试。")
            }
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val response = JSONObject(body)
            if (response.optString("status") != "1") {
                val message = when (response.optString("infocode")) {
                    "10001", "10002", "10005", "10007", "10008", "10009", "10012", "10013" ->
                        "高德地图授权不可用，请检查 Web 服务 Key 和调用限制。"
                    "10003", "10004", "10010", "10014", "10019", "10020", "10021", "10044", "10045" ->
                        "高德地图查询额度或频率受限，请稍后重试。"
                    else -> "高德地图暂时无法完成查询，请稍后重试。"
                }
                throw NearbySearchException(message)
            }
            return response
        } finally {
            connection.disconnect()
        }
    }
}

internal fun formatAmapLocation(coordinate: String): String? {
    val parts = coordinate.split(',', limit = 3)
    if (parts.size != 2) return null
    val longitude = parts[0].trim().toDoubleOrNull() ?: return null
    val latitude = parts[1].trim().toDoubleOrNull() ?: return null
    if (longitude !in -180.0..180.0 || latitude !in -90.0..90.0) return null
    return String.format(Locale.US, "%.6f,%.6f", longitude, latitude)
}

internal fun parseRestaurants(response: JSONObject): List<Restaurant> {
    val entries = response.optJSONArray("pois")
        ?: if (!response.has("pois") && response.optString("count") == "0") JSONArray()
        else throw JSONException("餐厅列表格式异常")
    return buildList {
        for (index in 0 until entries.length()) {
            val poi = entries.optJSONObject(index) ?: continue
            val id = poi.stringValue("id") ?: continue
            val name = poi.stringValue("name") ?: continue
            val business = poi.optJSONObject("business")
            add(
                Restaurant(
                    id = id,
                    name = name,
                    category = poi.stringValue("type"),
                    address = poi.stringValue("address"),
                    rating = business?.stringValue("rating")?.toDoubleOrNull()?.takeIf { it in 0.0..5.0 },
                    distanceMeters = poi.stringValue("distance")?.toIntOrNull()?.takeIf { it >= 0 },
                    specialties = business?.stringValue("tag")
                )
            )
        }
    }.distinctBy { it.id }
}

private fun JSONObject.stringValue(name: String): String? =
    (opt(name) as? String)?.trim()?.takeIf(String::isNotEmpty)

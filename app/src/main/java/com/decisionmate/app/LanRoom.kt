package com.decisionmate.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import org.json.JSONArray
import org.json.JSONObject
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.Semaphore
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal class RoomProblem(message: String) : Exception(message)
internal data class RoomMember(val name: String, val submitted: Boolean)
internal data class RoomTally(val option: String, val preferred: Int, val accepted: Int, val vetoes: Int) {
    val score get() = preferred * Vote.PREFER.points + accepted * Vote.ACCEPT.points
}

internal data class RoomView(
    val capacity: Int, val round: Int, val options: List<String>, val members: List<RoomMember>,
    val myVotes: Map<String, Vote>, val winners: List<String>, val finished: Boolean, val tallies: List<RoomTally> = emptyList()
) {
    companion object {
        fun read(json: JSONObject): RoomView {
            val members = json.getJSONArray("members")
            val votes = json.getJSONObject("votes")
            return RoomView(json.getInt("capacity"), json.getInt("round"), json.getJSONArray("options").texts(),
                (0 until members.length()).map { members.getJSONObject(it).let { m ->
                    RoomMember(m.getString("name"), m.getBoolean("submitted"))
                } }, votes.keys().asSequence().associateWith { Vote.valueOf(votes.getString(it)) },
                json.getJSONArray("winners").texts(), json.getBoolean("finished"),
                json.optJSONArray("tallies")?.let { rows ->
                    (0 until rows.length()).map { index ->
                        val row = rows.getJSONObject(index)
                        RoomTally(row.getString("option"), row.getInt("preferred"), row.getInt("accepted"), row.getInt("vetoes"))
                    }
                }.orEmpty())
        }
    }
}
private fun JSONArray.texts() = (0 until length()).map { getString(it) }

// 房主串行处理每次修改。所有手机读取同一份状态，只返回当前成员自己的选票。
internal class RoomTable(private val owner: String, name: String, initial: List<String>, private val capacity: Int) {
    private val members = linkedMapOf(owner to name)
    private val options = initial.toMutableList()
    private val ballots = mutableMapOf<String, Map<String, Vote>>()
    private var round = 1

    init {
        require(capacity in 2..8 && options.size in 2..30 && options.distinct().size == options.size)
    }

    @Synchronized fun handle(request: JSONObject): JSONObject {
        val id = request.getString("member")
        val action = request.getString("action")
        if (action == "join" && id !in members) {
            if (members.size >= capacity) throw RoomProblem("房间已满。")
            members[id] = request.optString("name").trim().take(16).ifEmpty { "朋友" }
        }
        if (id !in members) throw RoomProblem("请重新加入房间。")
        when (action) {
            "join", "status" -> Unit
            "leave" -> { members.remove(id); ballots.remove(id) }
            "vote" -> {
                if (request.optInt("round") != round) throw RoomProblem("备选已更新，请重新投票。")
                val values = request.getJSONObject("votes")
                if (values.keys().asSequence().toSet() != options.toSet()) throw RoomProblem("请为每个选项表态。")
                ballots[id] = options.associateWith { option ->
                    Vote.entries.find { it.name == values.optString(option) } ?: throw RoomProblem("请选择有效的态度。")
                }
            }
            "add" -> {
                if (id != owner) throw RoomProblem("只有房主可以补充备选。")
                val name = request.optString("option").trim()
                if (name.isEmpty() || name.length > 30 || name in options || options.size >= 30)
                    throw RoomProblem("请输入新的备选名称，最多 30 个字、30 个选项。")
                options.add(name)
                round++
                ballots.clear()
            }
            else -> throw RoomProblem("无法识别房间操作。")
        }
        val finished = ballots.size == capacity && members.size == capacity
        val ranked = if (finished) DecisionEngine.rankGroup(options.map { MealOption(it, it, emptySet()) }, ballots.values.toList()) else emptyList()
        return JSONObject().apply {
            put("capacity", capacity); put("round", round); put("options", JSONArray(options))
            put("members", JSONArray(members.map { (key, value) ->
                JSONObject().put("name", value).put("submitted", key in ballots)
            }))
            put("votes", JSONObject(ballots[id].orEmpty().mapValues { it.value.name }))
            if (finished) put("tallies", JSONArray(options.map { option ->
                val votes = ballots.values.map { it.getValue(option) }
                JSONObject().put("option", option).put("preferred", votes.count { it == Vote.PREFER })
                    .put("accepted", votes.count { it == Vote.ACCEPT }).put("vetoes", votes.count { it == Vote.VETO })
            }))
            put("finished", finished)
            put("winners", JSONArray(ranked.takeWhile { it.score == ranked.first().score }.map {
                "${it.option.name} · ${it.score} 分（${it.preferredCount} 人想选，${capacity - it.preferredCount} 人可以接受）"
            }))
        }
    }
}

internal data class RoomLink(val network: Network, val ip: Inet4Address) {
    companion object {
        fun local(context: Context): RoomLink {
            val manager = context.getSystemService(ConnectivityManager::class.java)
            @Suppress("DEPRECATION")
            for (network in manager.allNetworks) {
                if (manager.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) continue
                val ip = manager.getLinkProperties(network)?.linkAddresses?.map { it.address }
                    ?.filterIsInstance<Inet4Address>()?.firstOrNull() ?: continue
                return RoomLink(network, ip)
            }
            throw RoomProblem("请先连接 Wi-Fi，再与同一网络的朋友一起决定。")
        }
    }
}

// 邀请码包含房主的局域网地址和随机房间密钥。各次请求使用独立随机数加密。
internal class RoomInvite private constructor(val address: InetAddress, private val secret: ByteArray) {
    val code: String get() = Base64.getUrlEncoder().withoutPadding().encodeToString(address.address + secret)
    companion object {
        private const val PORT = 39743
        private const val MAX_FRAME = 32_768
        private val random = SecureRandom()
        fun create(ip: Inet4Address) = RoomInvite(ip, ByteArray(16).also(random::nextBytes))
        fun parse(input: String): RoomInvite {
            val bytes = try { Base64.getUrlDecoder().decode(input.trim()) } catch (_: IllegalArgumentException) { null }
            if (bytes == null || bytes.size != 20) throw RoomProblem("房间码格式有误，请完整复制。")
            return RoomInvite(InetAddress.getByAddress(bytes.copyOfRange(0, 4)), bytes.copyOfRange(4, 20))
        }
    }
    fun listen() = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(address, PORT), 8) }
    fun request(network: Network, payload: JSONObject): JSONObject = network.socketFactory.createSocket().use { socket ->
        socket.connect(InetSocketAddress(address, PORT), 2200)
        socket.soTimeout = 3000
        send(socket, payload)
        receive(socket).also { if (it.has("error")) throw RoomProblem(it.getString("error")) }
    }
    private fun cipher(mode: Int, nonce: ByteArray) = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(secret, "AES"), GCMParameterSpec(128, nonce))
    }
    fun send(socket: Socket, message: JSONObject) {
        val nonce = ByteArray(12).also(random::nextBytes)
        val frame = nonce + cipher(Cipher.ENCRYPT_MODE, nonce).doFinal(message.toString().toByteArray(Charsets.UTF_8))
        DataOutputStream(socket.getOutputStream()).apply { writeInt(frame.size); write(frame); flush() }
    }
    fun receive(socket: Socket): JSONObject {
        val input = DataInputStream(socket.getInputStream())
        val size = input.readInt()
        if (size !in 28..MAX_FRAME) throw IOException()
        val frame = ByteArray(size).also(input::readFully)
        return JSONObject(String(cipher(Cipher.DECRYPT_MODE, frame.copyOf(12)).doFinal(frame, 12, size - 12), Charsets.UTF_8))
    }
}

internal class RoomHost(val invite: RoomInvite, val table: RoomTable) : Closeable {
    private val listener = invite.listen()
    private val clients = Executors.newCachedThreadPool()
    private val slots = Semaphore(12)
    init {
        clients.execute {
            while (!listener.isClosed) {
                val client = try { listener.accept() } catch (_: IOException) { break }
                if (!slots.tryAcquire()) { client.close(); continue }
                try {
                    clients.execute {
                        try {
                            client.use {
                                it.soTimeout = 2500
                                val request = invite.receive(it)
                                val answer = try { table.handle(request) }
                                    catch (e: RoomProblem) { JSONObject().put("error", e.message) }
                                invite.send(it, answer)
                            }
                        } catch (_: Exception) {
                            // 单个连接断开或校验失败时，房间继续接收其他成员。
                        } finally { slots.release() }
                    }
                } catch (_: RejectedExecutionException) { client.close(); break }
            }
        }
    }
    override fun close() { listener.close(); clients.shutdown() }
}

package com.decisionmate.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal class RoomSession(private val context: Context, private val scope: CoroutineScope, profile: String) {
    private val member: String
    init {
        val prefs = context.getSharedPreferences("room_identity", Context.MODE_PRIVATE)
        member = prefs.getString(profile, null) ?: newId().also { prefs.edit().putString(profile, it).apply() }
    }
    private var host: RoomHost? = null
    private var invite: RoomInvite? = null
    private val lock = Mutex()
    private var polling: Job? = null
    private var operation: Job? = null
    var view by mutableStateOf<RoomView?>(null); private set
    var code by mutableStateOf(""); private set
    var error by mutableStateOf(""); private set
    var busy by mutableStateOf(false); private set
    val isHost get() = host != null

    private fun command(action: String) = JSONObject().put("member", member).put("action", action)
    private suspend fun exchange(message: JSONObject): RoomView {
        val local = host
        val link = invite ?: throw RoomProblem("请先加入房间。")
        return withContext(Dispatchers.IO) {
            val response = local?.table?.handle(message) ?: link.request(RoomLink.local(context).network, message)
            RoomView.read(response)
        }
    }
    private fun operation(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        operation = scope.launch {
            try { lock.withLock { block(); error = "" } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = (e as? RoomProblem)?.message ?: "无法连接房间。请确认双方在同一 Wi-Fi，且房主仍在线。" }
            finally { busy = false }
        }
    }
    fun create(name: String, options: List<String>, capacity: Int) = operation {
        val link = RoomInvite.create(RoomLink.local(context).ip)
        val table = RoomTable(member, name.trim().ifEmpty { "房主" }, options, capacity)
        var pending: RoomHost? = null
        try {
            withContext(Dispatchers.IO) { pending = RoomHost(link, table) }
            host = pending
            pending = null
        } finally { pending?.close() }
        invite = link
        view = RoomView.read(table.handle(command("status")))
        code = link.code
        poll()
    }
    fun join(input: String, name: String) = operation {
        invite = RoomInvite.parse(input)
        view = exchange(command("join").put("name", name))
        code = invite!!.code
        poll()
    }
    private fun poll() {
        polling?.cancel()
        polling = scope.launch {
            var lost = false
            while (isActive) {
                delay(1200)
                lock.withLock {
                    try {
                        view = exchange(command("status"))
                        if (lost) error = ""
                        lost = false
                    } catch (e: CancellationException) { throw e }
                    catch (_: Exception) { lost = true; error = "连接中断，正在重连。请确认房主仍在线。" }
                }
            }
        }
    }
    fun vote(round: Int, choices: Map<String, Vote>) = operation {
        view = exchange(command("vote").put("round", round).put("votes", JSONObject(choices.mapValues { it.value.name })))
    }
    fun add(name: String) = operation { view = exchange(command("add").put("option", name)) }
    fun leave() = operation {
        polling?.cancel()
        if (!isHost) {
            try { exchange(command("leave")) } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* 连接中断时仍允许在本机退出。 */ }
        }
        clear()
    }
    private fun clear() {
        host?.close(); host = null; invite = null
        view = null; code = ""; error = ""
    }
    fun close() {
        polling?.cancel(); operation?.cancel()
        clear()
    }
}

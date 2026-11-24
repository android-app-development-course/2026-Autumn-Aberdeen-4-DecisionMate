package com.decisionmate.app

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/** 有版本号的本地快照；历史保存选项副本，避免后续编辑影响过去结果。 */
class LocalStore(context: Context, storageName: String = "decisionmate") {
    private val storage = context.getSharedPreferences(storageName, Context.MODE_PRIVATE)
    fun load(): AppData {
        val raw = storage.getString("data", null) ?: return AppData()
        val root = JSONObject(raw)
        require(root.getInt("version") == 1) { "暂不支持此数据版本" }
        return AppData(
            root.getJSONArray("options").objects().map(::readOption),
            root.getJSONArray("preferences").objects().map { p -> Preference(
                p.getString("id"), PreferenceKind.valueOf(p.getString("kind")), p.getString("value"),
                p.getInt("weight"), if (p.isNull("source")) null else p.getString("source"), p.getString("category")
            ) },
            root.getJSONArray("history").objects().map { h -> DecisionRecord(
                id = h.getString("id"), option = readOption(h.getJSONObject("option")), reason = h.getString("reason"),
                createdAt = h.getLong("createdAt"), excludedTags = h.getJSONArray("excludedTags").strings(),
                excludedNames = h.getJSONArray("excludedNames").strings(), rating = if (h.isNull("rating")) null else h.getInt("rating"),
                feedback = h.getString("feedback"), feedbackTags = h.getJSONArray("feedbackTags").strings(), category = h.getString("category"),
                place = h.optJSONObject("place")?.let { place ->
                    DiningPlace(place.getString("id"), place.getString("name"),
                        place.optString("cuisine").ifBlank { null }, place.optDouble("mapRating").takeIf { it.isFinite() })
                }
            ) }
        )
    }
    fun seedGuestOptions(data: AppData): AppData? {
        if (storage.getBoolean("guest_options_seeded", false)) return data
        val seeded = data.copy(options = data.options + missingExampleOptions(data.options))
        val editor = storage.edit().putBoolean("guest_options_seeded", true)
        return if (save(seeded, editor)) seeded else null
    }

    fun save(data: AppData): Boolean = save(data, storage.edit())

    // 访客初始化标记与数据一起提交，重启后不会重新填入用户已删除的选项。
    private fun save(data: AppData, editor: SharedPreferences.Editor): Boolean = editor.putString("data", JSONObject().apply {
        put("version", 1)
        put("options", JSONArray(data.options.map(::writeOption)))
        put("preferences", JSONArray(data.preferences.map { p -> JSONObject().apply {
            put("id", p.id); put("kind", p.kind.name); put("value", p.value); put("weight", p.weight)
            put("source", p.sourceHistoryId ?: JSONObject.NULL); put("category", p.category)
        } }))
        put("history", JSONArray(data.history.map { h -> JSONObject().apply {
            put("id", h.id); put("option", writeOption(h.option)); put("reason", h.reason); put("createdAt", h.createdAt)
            put("excludedTags", JSONArray(h.excludedTags.toList())); put("excludedNames", JSONArray(h.excludedNames.toList()))
            put("rating", h.rating ?: JSONObject.NULL); put("feedback", h.feedback)
            put("feedbackTags", JSONArray(h.feedbackTags.toList())); put("category", h.category)
            h.place?.let { place -> put("place", JSONObject().apply {
                put("id", place.id); put("name", place.name)
                put("cuisine", place.cuisine); put("mapRating", place.mapRating)
            }) }
        } }))
    }.toString()).commit()

    private fun readOption(o: JSONObject) = MealOption(o.getString("id"), o.getString("name"), o.getJSONArray("tags").strings(), o.getBoolean("example"))
    private fun writeOption(o: MealOption) = JSONObject().apply {
        put("id", o.id); put("name", o.name); put("tags", JSONArray(o.tags.toList())); put("example", o.isExample)
    }
    private fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }.toSet()
}

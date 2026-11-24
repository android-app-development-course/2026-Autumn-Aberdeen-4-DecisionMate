package com.decisionmate.app

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Screen(val title: String) {
    WELCOME("欢迎"), HOME("首页"), EDIT("个人用餐"), CONDITIONS("筛选条件"), RESULT("推荐结果"),
    MEAL_NEARBY("附近匹配餐厅"), ROOM("跨手机房间"), NEARBY("推荐"), HISTORY("历史记录"), PROFILE("我的"), GROUP("一起决定"), GROUP_VOTE("同屏投票"),
    GROUP_RESULT("共同结果"), LOGIN("登录"), REGISTER("注册"), RECOVERY("找回密码");

    val previous: Screen
        get() = when (this) {
            MEAL_NEARBY -> RESULT
            ROOM -> GROUP
            CONDITIONS -> EDIT
            RESULT -> CONDITIONS
            GROUP_VOTE -> GROUP
            GROUP_RESULT -> GROUP_VOTE
            HISTORY, LOGIN -> PROFILE
            REGISTER, RECOVERY -> LOGIN
            else -> HOME
        }
}

class DecisionViewModel(application: Application) : AndroidViewModel(application) {
    private val onboarding = application.getSharedPreferences("decisionmate_onboarding", Context.MODE_PRIVATE)
    private val accounts = LocalAccounts(application)
    internal var account by mutableStateOf(accounts.activeProfile())
        private set
    internal var room = RoomSession(application, viewModelScope, account?.id ?: "guest"); private set
    override fun onCleared() { room.close(); super.onCleared() }
    private var store = dataStoreFor(account)
    private val mealClassifier by lazy {
        application.assets.open("meal_categories.tsv").bufferedReader(Charsets.UTF_8).use {
            MealClassifier.fromLines(it.readLines())
        }
    }
    var authBusy by mutableStateOf(false)
        private set
    var authError by mutableStateOf("")
        private set
    var loginName by mutableStateOf("")
        private set
    var registeredName by mutableStateOf<String?>(null)
        private set
    var data by mutableStateOf(AppData()); private set
    var screen by mutableStateOf(if (onboarding.getBoolean("completed", false)) Screen.HOME else Screen.WELCOME)
    var rules by mutableStateOf(DecisionRules())
    var recommendations by mutableStateOf(emptyList<Recommendation>()); private set
    var resultIndex by mutableStateOf(0); private set
    var acceptedId by mutableStateOf<String?>(null); private set
    var notice by mutableStateOf<String?>(null)
    var groupOptions by mutableStateOf(emptyList<MealOption>())
        private set
    var groupSize by mutableStateOf(2)
        private set
    var groupRound by mutableStateOf(0)
        private set
    var ballots by mutableStateOf(emptyList<Map<String, Vote>>())
        private set
    var addingGroupOptions by mutableStateOf(false)
        private set
    private var conditionsFromHome = false
    private var loadFailed = false
    init { loadWorkspace() }

    fun finishWelcome() {
        if (screen != Screen.WELCOME) return
        onboarding.edit().putBoolean("completed", true).apply()
        screen = Screen.HOME
    }

    private fun dataStoreFor(profile: AccountProfile?): LocalStore =
        if (profile == null) LocalStore(getApplication())
        else LocalStore(getApplication(), "decisionmate_account_${profile.id}")

    private fun loadWorkspace() {
        loadFailed = false
        try {
            data = store.load()
        } catch (_: Exception) {
            data = AppData()
            loadFailed = true
            notice = "本地数据读取失败。为保护原记录，已暂停写入，请保留数据并联系开发者。"
            return
        }
        if (account == null) {
            val seeded = runCatching { store.seedGuestOptions(data) }.getOrNull()
            if (seeded != null) data = seeded
            else notice = "示例选项暂时无法自动保存，可以稍后手动添加。"
        }
    }

    fun openAuth(destination: Screen) {
        if (authBusy) return
        authError = ""
        screen = destination
    }

    fun updateLoginName(name: String) {
        loginName = name
        authError = ""
        registeredName = null
    }

    fun lockSeconds(name: String): Int = accounts.lockSeconds(name)

    fun register(name: String, email: String, password: String, confirmation: String) {
        accountOperation({ accounts.register(name, email, password, confirmation) }) { result ->
            when (result) {
                is AccountResult.Failure -> authError = result.message
                is AccountResult.Success -> {
                    loginName = result.profile.name
                    registeredName = result.profile.name
                    screen = Screen.LOGIN
                }
            }
        }
    }

    fun login(password: String) {
        val name = loginName
        registeredName = null
        accountOperation({ accounts.login(name, password) }) { result ->
            when (result) {
                is AccountResult.Failure -> authError = result.message
                is AccountResult.Success -> changeWorkspace(result.profile)
            }
        }
    }

    fun logout() {
        accountOperation(accounts::logout) { success ->
            if (success) changeWorkspace(null)
            else notice = "退出登录失败，请稍后重试。"
        }
    }

    private fun <T> accountOperation(operation: () -> T, onResult: (T) -> Unit) {
        if (authBusy) return
        authBusy = true
        authError = ""
        viewModelScope.launch {
            try {
                onResult(withContext(Dispatchers.IO) { operation() })
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                val message = "暂时无法读写本机账号，请稍后重试。"
                if (screen == Screen.PROFILE) notice = message else authError = message
            } finally {
                authBusy = false
            }
        }
    }

    private fun changeWorkspace(profile: AccountProfile?) {
        notice = null
        room.close()
        room = RoomSession(getApplication(), viewModelScope, profile?.id ?: "guest")
        account = profile
        store = dataStoreFor(profile)
        loadWorkspace()
        resetRules()
        recommendations = emptyList()
        resultIndex = 0
        acceptedId = null
        groupOptions = emptyList()
        ballots = emptyList()
        addingGroupOptions = false
        conditionsFromHome = false
        screen = Screen.PROFILE
    }

    suspend fun classifyMeal(name: String): Set<String> =
        withContext(Dispatchers.IO) { mealClassifier.classify(name) }
    private fun update(next: AppData): Boolean {
        if (loadFailed) { notice = "本地数据读取失败，暂时无法写入。"; return false }
        return try {
            if (store.save(next)) { data = next; true } else { notice = "保存失败，请稍后重试。"; false }
        } catch (_: Exception) { notice = "保存失败，请检查设备存储空间。"; false }
    }
    fun saveOption(option: MealOption): Boolean {
        val name = option.name.trim()
        if (name.isEmpty() || name.length > 30) { notice = "请输入 1 至 30 个字的选项名称。"; return false }
        if (data.options.any { it.id != option.id && it.name == name }) { notice = "已有同名选项，请修改名称。"; return false }
        if (data.options.size >= MAX_MEAL_OPTIONS && data.options.none { it.id == option.id }) { notice = "最多保存 30 个选项，请先删除一些。"; return false }
        val normalizedTags = if ("微辣" in option.tags) option.tags + "辣" else option.tags
        val normalized = option.copy(name = name, tags = normalizedTags)
        return update(data.copy(options = data.options.filterNot { it.id == option.id } + normalized))
    }
    fun deleteOption(id: String) {
        if (update(data.copy(options = data.options.filterNot { it.id == id }))) rules = rules.copy(excludedIds = rules.excludedIds - id)
    }
    fun addExamples() {
        val additions = missingExampleOptions(data.options)
        if (additions.isEmpty()) {
            notice = if (data.options.size >= MAX_MEAL_OPTIONS) "备选项已满，请先删除不需要的选项。" else "示例选项已全部添加。"
            return
        }
        if (update(data.copy(options = data.options + additions))) notice = "已添加 ${additions.size} 个示例选项，请按实际做法检查标签。"
    }
    private var historyFromHome = false
    fun openHistoryFromHome() {
        historyFromHome = true
        screen = Screen.HISTORY
    }

    fun goBack() {
        if (screen == Screen.HISTORY && historyFromHome) {
            historyFromHome = false
            screen = Screen.HOME
            return
        }
        if (authBusy) return
        authError = ""
        screen = when {
            screen == Screen.EDIT && addingGroupOptions -> Screen.GROUP
            screen == Screen.CONDITIONS && conditionsFromHome -> Screen.HOME
            else -> screen.previous
        }
    }

    fun openOptions(forGroup: Boolean = false) {
        addingGroupOptions = forGroup
        screen = Screen.EDIT
    }

    fun openConditions(fromHome: Boolean = false) {
        conditionsFromHome = fromHome
        screen = Screen.CONDITIONS
    }

    fun finishOptions() {
        if (addingGroupOptions) screen = Screen.GROUP else openConditions()
    }

    var groupSessionId = newId()
        private set

    internal fun saveGroupChoice(sessionId: String, meal: MealOption, reason: String): String? {
        val id = java.util.UUID.nameUUIDFromBytes("group/$sessionId/${meal.name}".toByteArray()).toString()
        if (data.history.any { it.id == id }) return id
        if (data.history.size >= 200) { notice = "已保存 200 条历史，请先删除部分旧记录。"; return null }
        val record = DecisionRecord(id = id, option = meal, reason = "全员可接受。$reason")
        return if (update(data.copy(history = listOf(record) + data.history))) id else null
    }

    fun startGroup(options: List<MealOption>, participantCount: Int) {
        require(options.size >= 2 && participantCount in 2..8)
        groupOptions = options.toList()
        groupSize = participantCount
        groupSessionId = newId()
        groupRound++
        ballots = emptyList()
        screen = Screen.GROUP_VOTE
    }

    fun submitBallot(votes: Map<String, Vote>) {
        if (ballots.size >= groupSize || votes.keys != groupOptions.map { it.id }.toSet()) return
        ballots = ballots + listOf(votes.toMap())
        if (ballots.size == groupSize) screen = Screen.GROUP_RESULT
    }

    fun reviseLastBallot() {
        if (ballots.isEmpty()) return
        ballots = ballots.dropLast(1)
        screen = Screen.GROUP_VOTE
    }

    fun resetRules() {
        rules = DecisionRules()
    }
    fun startDecision() {
        recommendations = DecisionEngine.rank(data.options, rules, data.preferences)
        resultIndex = 0; acceptedId = null
        screen = Screen.RESULT
    }
    fun nextResult() { if (resultIndex < recommendations.lastIndex && acceptedId == null) resultIndex++ }
    fun accept(): String? {
        acceptedId?.takeIf { id -> data.history.any { it.id == id } }?.let { return it }
        val result = recommendations.getOrNull(resultIndex) ?: return null
        if (data.history.size >= 200) { notice = "已保存 200 条历史，请先删除部分旧记录。"; return null }
        val record = DecisionRecord(option = result.option, reason = result.reason, excludedTags = rules.excludedTags,
            excludedNames = rules.excludedWords + data.options.filter { it.id in rules.excludedIds }.map { it.name })
        if (update(data.copy(history = listOf(record) + data.history))) { acceptedId = record.id; return record.id }
        return null
    }
    internal fun chooseRestaurant(item: RestaurantRecommendation, mealSearch: Boolean): Boolean {
        if (screen != (if (mealSearch) Screen.MEAL_NEARBY else Screen.NEARBY)) return false
        val restaurant = item.restaurant
        val place = DiningPlace(restaurant.id, restaurant.name,
            RestaurantRanking.cuisineLabel(restaurant.category, restaurant.name), restaurant.rating)
        val meal = if (mealSearch) recommendations.getOrNull(resultIndex) ?: return false else null
        val previous = if (mealSearch) data.history.find { it.id == acceptedId } else null
        if (previous == null && data.history.size >= 200) {
            notice = "已保存 200 条历史，请先删除部分旧记录。"
            return false
        }
        val record = previous?.copy(place = place) ?: DecisionRecord(
            option = meal?.option ?: MealOption(name = restaurant.name, tags = setOfNotNull(place.cuisine)),
            reason = meal?.reason ?: item.reason ?: "从附近推荐中选定餐厅。",
            excludedTags = rules.excludedTags,
            excludedNames = rules.excludedWords + data.options.filter { it.id in rules.excludedIds }.map { it.name },
            place = place
        )
        val history = if (previous == null) listOf(record) + data.history
            else data.history.map { if (it.id == record.id) record else it }
        if (!update(data.copy(history = history))) return false
        if (mealSearch) acceptedId = record.id
        screen = Screen.HISTORY
        notice = "已选定餐厅，饭后可在这条记录中评价。"
        return true
    }

    fun feedback(id: String, rating: Int, text: String, tags: Set<String>): Boolean =
        update(DecisionEngine.applyFeedback(data, id, rating, text, tags)).also { if (it) notice = "反馈已保存，偏好已按评分和勾选标签更新。" }
    fun deleteHistory(id: String) {
        val removed = update(data.copy(history = data.history.filterNot { it.id == id },
            preferences = data.preferences.filterNot { it.sourceHistoryId == id }))
        if (removed && acceptedId == id) acceptedId = null
    }
    fun savePreference(preference: Preference): Boolean {
        if (preference.value.isBlank() || preference.weight !in -5..5) return false
        return update(data.copy(preferences = data.preferences.filterNot { it.id == preference.id } + preference))
    }
    fun addPreferences(tags: Set<String>): Boolean {
        val existing = data.preferences.filter { it.kind == PreferenceKind.TAG && it.sourceHistoryId == null }
            .map { it.value }.toSet()
        val additions = (tags.intersect(mealTags.toSet()) - existing).map { tag ->
            Preference(kind = PreferenceKind.TAG, value = tag, weight = 1)
        }
        return update(data.copy(preferences = data.preferences + additions))
    }

    fun deletePreference(id: String) { update(data.copy(preferences = data.preferences.filterNot { it.id == id })) }
    fun clearPreferences() { update(data.copy(preferences = emptyList())) }
}

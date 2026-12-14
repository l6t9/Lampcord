package me.lampu.lampcord.shared.state

import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.*
import me.lampu.lampcord.shared.api.UserApi
import me.lampu.lampcord.shared.model.ProfileCollectibles
import me.lampu.lampcord.shared.model.ProfileEffectProduct
import me.lampu.lampcord.shared.model.ProfileFrameProduct
import me.lampu.lampcord.shared.model.UserProfile

class ProfileStore(
    private val userApi: UserApi,
    private val scope: CoroutineScope
) {
    var selectedProfile by mutableStateOf<UserProfile?>(null)
    var ownProfile by mutableStateOf<UserProfile?>(null)
        private set
    var sidebarProfile by mutableStateOf<UserProfile?>(null)
    var isSidebarProfileLoading by mutableStateOf(false)
    var isProfileExpanded by mutableStateOf(false)
    var isProfileLoading by mutableStateOf(false)
    var profilePosition by mutableStateOf<Offset?>(null)
    var isFullProfileVisible by mutableStateOf(false)

    private var ownProfileUserId: String? = null
    private var ownProfileJob: Job? = null
    private var profileLoadJob: Job? = null

    fun openFullProfile() {
        if (selectedProfile != null) isFullProfileVisible = true
    }

    fun closeFullProfile() {
        isFullProfileVisible = false
        isProfileExpanded = false
        selectedProfile = null
        isProfileLoading = false
    }

    private companion object {
        const val MAX_CACHED_PROFILES = 64
    }

    private val profileCache = LinkedHashMap<String, UserProfile>()
    private val collectibleCache = mutableStateMapOf<String, kotlinx.serialization.json.JsonObject>()
    private val effectCache = mutableStateMapOf<String, ProfileEffectProduct>()
    private val frameCache = mutableStateMapOf<String, ProfileFrameProduct>()
    private val loadingEffects = mutableSetOf<String>()
    private val loadingFrames = mutableSetOf<String>()

    private fun profileKey(userId: String, guildId: String?): String = "$userId:${guildId ?: ""}"

    fun getCachedProfile(userId: String, guildId: String? = null): UserProfile? {
        val exact = profileCache[profileKey(userId, guildId)]
        if (exact != null) return exact
        if (guildId != null) return profileCache[profileKey(userId, null)]
        return if (ownProfileUserId == userId) ownProfile else null
    }

    fun cacheProfile(profile: UserProfile, guildId: String? = profile.guild_id) {
        val key = profileKey(profile.user.id, guildId)
        profileCache.remove(key)
        profileCache[key] = profile
        while (profileCache.size > MAX_CACHED_PROFILES) {
            val oldest = profileCache.keys.firstOrNull() ?: break
            profileCache.remove(oldest)
        }
        prefetchCollectibles(profile)
    }

    private fun prefetchCollectibles(profile: UserProfile) {
        ProfileCollectibles.effectSku(profile.user_profile, profile.guild_member_profile)?.let { getEffect(it) }
        ProfileCollectibles.frameSku(profile.user_profile, profile.guild_member_profile)?.let { getFrame(it) }
    }

    fun getEffect(skuId: String): ProfileEffectProduct? {
        effectCache[skuId]?.let { return it }
        if (!loadingEffects.add(skuId)) return null
        scope.launch {
            try {
                userApi.getCollectibleProduct(skuId)?.let { body ->
                    ProfileCollectibles.parseEffect(skuId, body)?.let { effectCache[skuId] = it }
                }
            } finally {
                loadingEffects.remove(skuId)
            }
        }
        return null
    }

    fun getFrame(skuId: String): ProfileFrameProduct? {
        frameCache[skuId]?.let { return it }
        if (!loadingFrames.add(skuId)) return null
        scope.launch {
            try {
                userApi.getCollectibleProduct(skuId)?.let { body ->
                    ProfileCollectibles.parseFrame(skuId, body)?.let { frameCache[skuId] = it }
                }
            } finally {
                loadingFrames.remove(skuId)
            }
        }
        return null
    }

    fun showProfile(userId: String, guildId: String? = null, position: Offset? = null) {
        profileLoadJob?.cancel()
        val cached = getCachedProfile(userId, guildId)
        selectedProfile = cached
        isProfileExpanded = false
        profilePosition = position
        isProfileLoading = cached == null
        profileLoadJob = scope.launch {
            try {
                val fetched = userApi.getUserProfile(userId, guildId)?.copy(guild_id = guildId)
                if (fetched != null) {
                    cacheProfile(fetched, guildId)
                    selectedProfile = fetched
                }
            } finally {
                isProfileLoading = false
            }
        }
    }

    fun preloadOwnProfile(userId: String?, force: Boolean = false) {
        if (userId == null) return
        if (!force && ownProfileUserId == userId && ownProfile != null) return
        if (!force && ownProfileUserId == userId && ownProfileJob?.isActive == true) return
        ownProfileUserId = userId
        ownProfileJob?.cancel()
        ownProfileJob = scope.launch {
            userApi.getUserProfile(userId)?.let {
                ownProfile = it
                cacheProfile(it, null)
            }
        }
    }

    fun updateMemberRoles(userId: String, roles: List<String>) {
        selectedProfile?.let { p ->
            if (p.user.id == userId) {
                selectedProfile = p.copy(guild_member = p.guild_member?.copy(roles = roles))
            }
        }
        sidebarProfile?.let { p ->
            if (p.user.id == userId) {
                sidebarProfile = p.copy(guild_member = p.guild_member?.copy(roles = roles))
            }
        }
    }

    fun clear() {
        profileLoadJob?.cancel()
        profileLoadJob = null
        profileCache.clear()
        loadingEffects.clear()
        loadingFrames.clear()
        selectedProfile = null
        ownProfile = null
        ownProfileUserId = null
        ownProfileJob?.cancel()
        ownProfileJob = null
        sidebarProfile = null
        isSidebarProfileLoading = false
        isProfileExpanded = false
        isProfileLoading = false
        profilePosition = null
    }
}

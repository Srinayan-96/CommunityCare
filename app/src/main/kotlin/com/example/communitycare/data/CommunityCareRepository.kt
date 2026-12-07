package com.example.communitycare.data

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.communitycare.model.AdminHouseholdSummary
import com.example.communitycare.model.AlertSeverity
import com.example.communitycare.model.AppResult
import com.example.communitycare.model.Community
import com.example.communitycare.model.CommunityAlert
import com.example.communitycare.model.CommunityMemberDetail
import com.example.communitycare.model.CommunityMemberInviteCandidate
import com.example.communitycare.model.Household
import com.example.communitycare.model.HouseholdInvite
import com.example.communitycare.model.HouseholdMember
import com.example.communitycare.model.HouseholdMemberDetail
import com.example.communitycare.model.HouseholdRole
import com.example.communitycare.model.HouseholdWithMembers
import com.example.communitycare.model.InviteStatus
import com.example.communitycare.model.Meeting
import com.example.communitycare.model.Ticket
import com.example.communitycare.model.TicketCategory
import com.example.communitycare.model.TicketComment
import com.example.communitycare.model.TicketHistoryEntry
import com.example.communitycare.model.TicketPriority
import com.example.communitycare.model.TicketStatus
import com.example.communitycare.model.Topic
import com.example.communitycare.model.TopicComment
import com.example.communitycare.model.User
import com.example.communitycare.model.UserRole
import java.util.UUID

/**
 * In-memory repository managing state for CommunityCare.
 * Implements strict business rules, validations, role checks, and seeds realistic data.
 */
object CommunityCareRepository {
    private const val TAG = "CommunityCareRepo"

    // Reference to native SQLite database helper
    @Volatile
    private var dbHelper: CommunityCareDbHelper? = null
    val databaseHelper: CommunityCareDbHelper? get() = dbHelper

    // In-memory collections backed by Compose state for reactive UI updates
    val users = mutableStateListOf<User>()
    val communities = mutableStateListOf<Community>()
    val households = mutableStateListOf<Household>()
    val householdMembers = mutableStateListOf<HouseholdMember>()
    val householdInvites = mutableStateListOf<HouseholdInvite>()
    val tickets = mutableStateListOf<Ticket>()
    val alerts = mutableStateListOf<CommunityAlert>()
    val meetings = mutableStateListOf<Meeting>()
    val topics = mutableStateListOf<Topic>()

    val GUEST_USER = User(
        id = "",
        name = "",
        email = "",
        phone = "",
        role = UserRole.RESIDENT,
        password = "",
        communityId = null,
        householdId = null
    )

    // Current user session & authentication state
    var currentUser by mutableStateOf(GUEST_USER)
        internal set

    var isAuthenticated by mutableStateOf(false)
        internal set

    /**
     * Sets the active user session and marks as authenticated.
     */
    fun setCurrentUserSession(user: User) {
        val safeUser = if (user.id.isBlank()) {
            val uid = try { FirebaseManager.auth.currentUser?.uid } catch (_: Exception) { null }
            user.copy(id = uid?.takeIf { it.isNotBlank() } ?: "user_${UUID.randomUUID().toString().take(8)}")
        } else user

        currentUser = safeUser
        isAuthenticated = true
        val index = users.indexOfFirst { it.id == safeUser.id }
        if (index != -1) {
            users[index] = safeUser
        } else {
            users.add(safeUser)
        }
        dbHelper?.insertOrUpdateUser(safeUser)

        // Restore real community from SQLite if present (no fake fallback records)
        if (!safeUser.communityId.isNullOrBlank() && communities.none { it.id == safeUser.communityId }) {
            dbHelper?.getAllCommunities()?.find { it.id == safeUser.communityId }?.let {
                communities.add(it)
            }
        }
        // Restore real household and memberships from SQLite if present
        if (!safeUser.householdId.isNullOrBlank() && households.none { it.id == safeUser.householdId }) {
            dbHelper?.getAllHouseholds()?.find { it.id == safeUser.householdId }?.let {
                households.add(it)
            }
        }
        if (dbHelper != null && householdMembers.isEmpty()) {
            dbHelper?.getAllHouseholdMembers()?.forEach { addOrUpdateHouseholdMember(it) }
        }

        Log.d(TAG, "Current user session set: ${safeUser.name} (${safeUser.email}) - role: ${safeUser.role}, comm: ${safeUser.communityId}, hh: ${safeUser.householdId}")
        try {
            FirebaseManager.startRealtimeListeners()
        } catch (_: Exception) {}
    }

    init {
        clearInMemoryCache()
    }

    /**
     * Initializes the native Android SQLite Database.
     * Loads persisted data from SQLite disk storage, or initializes clean base accounts
     * with ZERO fake tickets/alerts/meetings when fresh.
     */
    fun initDatabase(context: Context) {
        try {
            val helper = CommunityCareDbHelper.getInstance(context)
            dbHelper = helper

            val dbUsers = helper.getAllUsers()
            if (dbUsers.isEmpty()) {
                Log.d(TAG, "SQLite database is fresh and clean. Ready for authentic signup and community setup.")
                clearInMemoryCache()
            } else {
                Log.d(TAG, "Restoring data from SQLite database: ${dbUsers.size} users found...")
                users.clear()
                users.addAll(dbUsers)

                communities.clear()
                communities.addAll(helper.getAllCommunities())

                households.clear()
                households.addAll(helper.getAllHouseholds())

                householdMembers.clear()
                householdMembers.addAll(helper.getAllHouseholdMembers())

                householdInvites.clear()
                householdInvites.addAll(helper.getAllHouseholdInvites())

                tickets.clear()
                tickets.addAll(helper.getAllTickets())

                alerts.clear()
                alerts.addAll(helper.getAllAlerts())

                meetings.clear()
                meetings.addAll(helper.getAllMeetings())

                topics.clear()
                topics.addAll(helper.getAllTopics())

                Log.d(TAG, "Restored from SQLite: ${tickets.size} tickets, ${alerts.size} alerts, ${meetings.size} meetings.")
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize SQLite database helper", e)
        }
    }

    /**
     * Clears in-memory data structures to guarantee a clean slate.
     */
    fun clearInMemoryCache() {
        users.clear()
        communities.clear()
        households.clear()
        householdMembers.clear()
        householdInvites.clear()
        tickets.clear()
        alerts.clear()
        meetings.clear()
        topics.clear()
        currentUser = GUEST_USER
        isAuthenticated = false
    }

    /**
     * Completely wipes local SQLite data, Cloud Firestore collections, and in-memory caches, and signs out.
     */
    fun wipeEntireDatabase(context: Context) {
        try {
            dbHelper?.clearAllData()
            clearInMemoryCache()
            FirebaseManager.wipeCloudFirestoreDatabase()
            Log.d(TAG, "Local database, Cloud Firestore, and cache completely wiped clean.")
        } catch (e: Exception) {
            Log.e(TAG, "Error wiping entire database", e)
        }
    }

    // -------------------------------------------------------------
    // Authentication, Role & User operations
    // -------------------------------------------------------------

    fun login(email: String, password: String): AppResult<User> {
        val cleanEmail = email.trim()
        val cleanPass = password.trim()

        if (cleanEmail.isBlank()) return AppResult.Error("Email address is required")
        if (cleanPass.isBlank()) return AppResult.Error("Password is required")

        var targetUser = users.find { it.email.equals(cleanEmail, ignoreCase = true) }
        if (targetUser == null && dbHelper != null) {
            targetUser = dbHelper?.getUserByEmail(cleanEmail)
            if (targetUser != null) {
                users.add(targetUser)
            }
        }

        if (targetUser == null) {
            return AppResult.Error("No account found with '$cleanEmail'. Please check your credentials or create a new account.")
        }

        if (targetUser.password != cleanPass && targetUser.password.isNotBlank()) {
            Log.w(TAG, "Login failed: incorrect password for $cleanEmail")
            return AppResult.Error("Incorrect password. Please try again.")
        }

        setCurrentUserSession(targetUser)
        Log.d(TAG, "User '${targetUser.name}' (${targetUser.role}) logged in successfully (comm: ${targetUser.communityId}, hh: ${targetUser.householdId})")
        return AppResult.Success(targetUser)
    }

    fun register(
        name: String,
        email: String,
        password: String,
        phone: String = "",
        role: UserRole = UserRole.RESIDENT,
        communityId: String? = null,
        householdId: String? = null,
        id: String? = null
    ): AppResult<User> {
        val cleanName = name.trim()
        val cleanEmail = email.trim()
        val cleanPhone = phone.trim().replace(Regex("[^0-9]"), "")
        val cleanPass = password.trim()

        val nameError = validateFullName(cleanName)
        if (nameError != null) return AppResult.Error(nameError)

        val emailError = validateEmail(cleanEmail)
        if (emailError != null) return AppResult.Error(emailError)

        if (cleanPhone.isNotEmpty()) {
            val phoneError = validatePhoneNumber(cleanPhone)
            if (phoneError != null) return AppResult.Error(phoneError)
        }

        val passError = validatePassword(cleanPass)
        if (passError != null) return AppResult.Error(passError)

        // Check duplicate email
        val isDuplicateEmail = users.any { it.email.equals(cleanEmail, ignoreCase = true) }
        if (isDuplicateEmail) {
            Log.w(TAG, "Registration rejected: duplicate email $cleanEmail")
            return AppResult.Error("An account with email '$cleanEmail' already exists. Please sign in.")
        }

        val userId = id ?: "user_${UUID.randomUUID().toString().take(8)}"
        val newUser = User(
            id = userId,
            name = cleanName,
            email = cleanEmail,
            phone = cleanPhone,
            role = role,
            password = cleanPass,
            communityId = communityId,
            householdId = householdId
        )

        users.add(newUser)
        dbHelper?.insertOrUpdateUser(newUser)
        currentUser = newUser
        isAuthenticated = true
        Log.d(TAG, "Registered new user: ${newUser.name} with role $role")
        return AppResult.Success(newUser)
    }

    fun logout() {
        Log.d(TAG, "User ${currentUser.name} logged out")
        currentUser = GUEST_USER
        isAuthenticated = false
    }

    // -------------------------------------------------------------
    // Community & Household operations
    // -------------------------------------------------------------

    fun createCommunity(name: String, description: String, location: String): AppResult<Community> {
        val trimmedName = name.trim()
        val trimmedDesc = description.trim()
        val trimmedLoc = location.trim()

        if (trimmedName.length < 3) {
            return AppResult.Error("Community name must be at least 3 characters")
        }
        if (trimmedDesc.length < 10) {
            return AppResult.Error("Description must be at least 10 characters")
        }
        if (trimmedLoc.isBlank()) {
            return AppResult.Error("Location cannot be blank")
        }

        // Generate 6-char uppercase alphanumeric join code
        val joinCode = UUID.randomUUID().toString().replace("-", "").take(6).uppercase()

        val community = Community(
            id = UUID.randomUUID().toString(),
            name = trimmedName,
            description = trimmedDesc,
            location = trimmedLoc,
            joinCode = joinCode,
            createdById = currentUser.id
        )

        communities.add(community)
        // Creator becomes Incharge of this community
        val safeUserId = currentUser.id.ifBlank {
            val uid = try { FirebaseManager.auth.currentUser?.uid } catch (_: Exception) { null }
            uid?.takeIf { it.isNotBlank() } ?: "user_${UUID.randomUUID().toString().take(8)}"
        }
        val fixedCommunity = community.copy(createdById = safeUserId)
        communities[communities.lastIndex] = fixedCommunity

        currentUser = currentUser.copy(
            id = safeUserId,
            communityId = fixedCommunity.id,
            role = UserRole.INCHARGE
        )
        val index = users.indexOfFirst { it.id == currentUser.id }
        if (index != -1) {
            users[index] = currentUser
        } else {
            users.add(currentUser)
        }

        dbHelper?.insertOrUpdateCommunity(fixedCommunity)
        dbHelper?.insertOrUpdateUser(currentUser)
        try { FirebaseManager.syncCommunityToFirestore(fixedCommunity) } catch (_: Exception) {}
        try { FirebaseManager.saveUserProfile(currentUser) } catch (_: Exception) {}
        try { FirebaseManager.startRealtimeListeners() } catch (_: Exception) {}
        try { FirebaseManager.fetchCommunityUsers(fixedCommunity.id) } catch (_: Exception) {}

        Log.d(TAG, "Community '${fixedCommunity.name}' created with code $joinCode by ${currentUser.name} (Incharge)")
        return AppResult.Success(fixedCommunity)
    }

    /**
     * Adds or updates a community in memory and in SQLite.
     */
    fun addOrUpdateCommunity(community: Community) {
        val index = communities.indexOfFirst {
            it.id == community.id || it.joinCode.equals(community.joinCode, ignoreCase = true)
        }
        if (index != -1) {
            communities[index] = community
        } else {
            communities.add(community)
        }
        dbHelper?.insertOrUpdateCommunity(community)
    }

    fun joinCommunity(joinCode: String): AppResult<Community> {
        val cleanCode = joinCode.trim().uppercase()
        if (cleanCode.isBlank()) {
            return AppResult.Error("Join code cannot be empty")
        }

        // 1. Look in active memory list
        var target = communities.find {
            it.joinCode.equals(cleanCode, ignoreCase = true)
        }

        // 2. Look in local SQLite database if not found in memory
        if (target == null && dbHelper != null) {
            target = dbHelper?.getCommunityByJoinCode(cleanCode)
                ?: dbHelper?.getAllCommunities()?.find {
                    it.joinCode.equals(cleanCode, ignoreCase = true)
                }
            if (target != null) {
                val index = communities.indexOfFirst { it.id == target.id }
                if (index != -1) communities[index] = target else communities.add(target)
            }
        }

        if (target == null) {
            return AppResult.Error("No community found with code '$cleanCode'. Please check with your Incharge.")
        }

        if (currentUser.communityId == target.id) {
            return AppResult.Error("You are already a member of ${target.name}")
        }

        val safeUserId = currentUser.id.ifBlank {
            val uid = try { FirebaseManager.auth.currentUser?.uid } catch (_: Exception) { null }
            uid?.takeIf { it.isNotBlank() } ?: "user_${UUID.randomUUID().toString().take(8)}"
        }
        currentUser = currentUser.copy(
            id = safeUserId,
            communityId = target.id,
            role = UserRole.RESIDENT
        )
        val index = users.indexOfFirst { it.id == currentUser.id }
        if (index != -1) {
            users[index] = currentUser
        } else {
            users.add(currentUser)
        }

        dbHelper?.insertOrUpdateUser(currentUser)
        try { FirebaseManager.saveUserProfile(currentUser) } catch (_: Exception) {}
        try { FirebaseManager.startRealtimeListeners() } catch (_: Exception) {}
        try { FirebaseManager.fetchCommunityUsers(target.id) } catch (_: Exception) {}
        try { FirebaseManager.fetchAllHouseholds(target.id) } catch (_: Exception) {}
        try { FirebaseManager.fetchAllHouseholdMembers() } catch (_: Exception) {}
        try { FirebaseManager.fetchAllHouseholdInvites() } catch (_: Exception) {}

        Log.d(TAG, "User ${currentUser.name} joined community ${target.name} as Resident")
        // Never return community joinCode in response sent to a Resident
        val safeCommunity = if (currentUser.role.isIncharge) target else target.copy(joinCode = "")
        return AppResult.Success(safeCommunity)
    }

    /**
     * Joins community by code, querying local cache, SQLite, and Firebase Firestore in the cloud.
     */
    fun joinCommunityWithCloud(joinCode: String, onResult: (AppResult<Community>) -> Unit) {
        val cleanCode = joinCode.trim().uppercase()
        // Try local / SQLite first
        val localResult = joinCommunity(cleanCode)
        if (localResult is AppResult.Success) {
            onResult(localResult)
            return
        }

        // If not found locally, query Cloud Firestore
        FirebaseManager.fetchCommunityByJoinCode(cleanCode) { cloudCommunity ->
            if (cloudCommunity != null) {
                addOrUpdateCommunity(cloudCommunity)
                val joinResult = joinCommunity(cleanCode)
                onResult(joinResult)
            } else {
                onResult(AppResult.Error("No community found with code '$cleanCode'. Please check with your Incharge."))
            }
        }
    }

    // -------------------------------------------------------------
    // Role-enforced Community & Household APIs (Sections 1-8, 10)
    // -------------------------------------------------------------

    /**
     * Returns current community with joinCode redacted unless user has Admin (Incharge) role.
     */
    fun getCurrentCommunitySafe(): Community? {
        val commId = currentUser.communityId ?: return null
        val comm = communities.find { it.id == commId } ?: return null
        return if (currentUser.role.isIncharge) comm else comm.copy(joinCode = "")
    }

    /**
     * Admin-only endpoint to retrieve the community join code.
     * Residents receive 403 Forbidden.
     */
    fun getCommunityJoinCode(): AppResult<String> {
        if (!currentUser.role.isIncharge) {
            return AppResult.Error("403 Forbidden: Only the community Admin (Incharge) can view the join code.", statusCode = 403)
        }
        val commId = currentUser.communityId
            ?: return AppResult.Error("No community found for your account")
        val comm = communities.find { it.id == commId }
            ?: return AppResult.Error("Community not found")
        return AppResult.Success(comm.joinCode)
    }

    /**
     * Admin-only endpoint to list all members in the community.
     * Residents receive 403 Forbidden.
     */
    fun getCommunityMembers(): AppResult<List<CommunityMemberDetail>> {
        if (!currentUser.role.isIncharge) {
            return AppResult.Error("403 Forbidden: Residents cannot view the community member list.", statusCode = 403)
        }
        val commId = currentUser.communityId
            ?: return AppResult.Error("You must belong to a community first")
        val members = users
            .filter { it.communityId == commId && it.id.isNotBlank() }
            .map { u ->
                CommunityMemberDetail(
                    id = u.id,
                    name = u.name,
                    email = u.email,
                    phone = u.phone,
                    role = u.role,
                    householdId = u.householdId
                )
            }
            .sortedBy { it.name.lowercase() }
        return AppResult.Success(members)
    }

    /**
     * Household Admin email search returning community members matching the email query
     * with eligibility indicators (already in household / pending invite), strictly within the same community.
     */
    fun searchCommunityMembersByEmail(emailQuery: String): AppResult<List<CommunityMemberInviteCandidate>> {
        val commId = currentUser.communityId
            ?: return AppResult.Error("You must belong to a community first")
        val myMembership = getMyHouseholdMembership()
        if (myMembership == null || myMembership.role != HouseholdRole.HOUSEHOLD_ADMIN) {
            return AppResult.Error("403 Forbidden: Only a Household Admin can search community members to invite.", statusCode = 403)
        }
        val cleanQuery = emailQuery.trim().lowercase()
        if (cleanQuery.isEmpty()) {
            return AppResult.Success(emptyList())
        }
        val matches = users
            .filter { u ->
                u.communityId == commId &&
                        u.id != currentUser.id &&
                        u.id.isNotBlank() &&
                        (u.email.lowercase().contains(cleanQuery) || u.name.lowercase().contains(cleanQuery))
            }
            .sortedBy { it.email.lowercase() }
            .take(10)
            .map { u ->
                val inHh = !u.householdId.isNullOrBlank() || householdMembers.any { it.userId == u.id }
                val pending = householdInvites.any {
                    it.householdId == myMembership.householdId &&
                            it.status == InviteStatus.PENDING &&
                            (it.invitedUserId == u.id || it.invitedEmail.equals(u.email, ignoreCase = true))
                }
                CommunityMemberInviteCandidate(
                    userId = u.id,
                    name = u.name,
                    email = u.email,
                    alreadyInHousehold = inHh,
                    hasPendingInvite = pending
                )
            }
        return AppResult.Success(matches)
    }

    fun getMyHouseholdMembership(): HouseholdMember? {
        val fromList = householdMembers.find { it.userId == currentUser.id }
        if (fromList != null) return fromList
        // Legacy fallback if household exists on user before HouseholdMember row existed
        val hhId = currentUser.householdId ?: return null
        val hh = households.find { it.id == hhId } ?: return null
        val role = if (hh.createdBy == currentUser.id || hh.memberIds.firstOrNull() == currentUser.id) {
            HouseholdRole.HOUSEHOLD_ADMIN
        } else {
            HouseholdRole.MEMBER
        }
        return HouseholdMember(
            id = "hm_${hh.id}_${currentUser.id}",
            householdId = hh.id,
            userId = currentUser.id,
            role = role,
            joinedAt = hh.createdAt
        )
    }

    fun isCurrentUserHouseholdAdmin(householdId: String? = currentUser.householdId): Boolean {
        if (householdId.isNullOrBlank()) return false
        val membership = getMyHouseholdMembership() ?: return false
        return membership.householdId == householdId && membership.role == HouseholdRole.HOUSEHOLD_ADMIN
    }

    /**
     * Creates a household in the user's community.
     * The creator automatically becomes Household Admin (household-level role; community role unchanged).
     * Blocks Residents who already belong to a household and enforces unique flat numbers per community.
     */
    fun createHousehold(name: String, flatNumber: String): AppResult<HouseholdWithMembers> {
        val commId = currentUser.communityId
            ?: return AppResult.Error("You must join or create a community first")

        val trimmedName = name.trim()
        val trimmedUnit = flatNumber.trim()

        if (trimmedName.length < 3) {
            return AppResult.Error("Household name must be at least 3 characters")
        }
        if (trimmedUnit.isBlank()) {
            return AppResult.Error("Unit/Flat number cannot be blank")
        }

        // Resident can belong to only one household at a time
        if (currentUser.householdId != null || householdMembers.any { it.userId == currentUser.id }) {
            return AppResult.Error("You already belong to a household. Leave your current household before creating a new one.")
        }

        // Flat number must be unique within the community
        val duplicateFlat = households.any {
            it.communityId == commId && it.unitNumber.equals(trimmedUnit, ignoreCase = true)
        }
        if (duplicateFlat) {
            return AppResult.Error("Flat/unit number '$trimmedUnit' is already registered in this community.")
        }

        val now = System.currentTimeMillis()
        val hhId = UUID.randomUUID().toString()
        val newHousehold = Household(
            id = hhId,
            name = trimmedName,
            unitNumber = trimmedUnit,
            communityId = commId,
            memberIds = listOf(currentUser.id),
            createdBy = currentUser.id,
            createdAt = now
        )

        val adminMembership = HouseholdMember(
            id = "hm_${hhId}_${currentUser.id}",
            householdId = hhId,
            userId = currentUser.id,
            role = HouseholdRole.HOUSEHOLD_ADMIN,
            joinedAt = now
        )

        households.add(newHousehold)
        addOrUpdateHouseholdMember(adminMembership)

        // Household Admin is household-level only; community-level currentUser.role stays intact!
        currentUser = currentUser.copy(householdId = newHousehold.id)
        val userIndex = users.indexOfFirst { it.id == currentUser.id }
        if (userIndex != -1) {
            users[userIndex] = currentUser
        } else {
            users.add(currentUser)
        }

        dbHelper?.insertOrUpdateHousehold(newHousehold)
        dbHelper?.insertOrUpdateUser(currentUser)
        try { FirebaseManager.saveUserProfile(currentUser) } catch (_: Exception) {}
        try { FirebaseManager.syncHouseholdToFirestore(newHousehold) } catch (_: Exception) {}
        try { FirebaseManager.syncHouseholdMemberToFirestore(adminMembership) } catch (_: Exception) {}

        Log.d(TAG, "Created household ${newHousehold.name} (Flat $trimmedUnit) with Household Admin ${currentUser.name}")
        return AppResult.Success(buildHouseholdWithMembers(newHousehold))
    }

    /**
     * GET /households/me
     * Returns the current user's household and its member list, or null if not in one.
     */
    fun getMyHousehold(): AppResult<HouseholdWithMembers?> {
        val hhId = currentUser.householdId ?: householdMembers.find { it.userId == currentUser.id }?.householdId
        if (hhId.isNullOrBlank()) {
            return AppResult.Success(null)
        }
        val hh = households.find { it.id == hhId } ?: return AppResult.Success(null)
        return AppResult.Success(buildHouseholdWithMembers(hh))
    }

    private fun buildHouseholdWithMembers(household: Household): HouseholdWithMembers {
        val memberRecords = householdMembers
            .filter { it.householdId == household.id && it.userId.isNotBlank() }
            .sortedBy { it.joinedAt }

        val details = if (memberRecords.isNotEmpty()) {
            memberRecords.map { rec ->
                val u = users.find { it.id == rec.userId }
                HouseholdMemberDetail(
                    id = rec.id,
                    householdId = rec.householdId,
                    userId = rec.userId,
                    name = u?.name?.ifBlank { u.email } ?: rec.userId,
                    email = u?.email ?: "",
                    role = rec.role,
                    joinedAt = rec.joinedAt
                )
            }
        } else {
            // Fallback from legacy memberIds list
            household.memberIds.filter { it.isNotBlank() }.mapIndexed { idx, uid ->
                val u = users.find { it.id == uid }
                val role = if (uid == household.createdBy || (household.createdBy.isBlank() && idx == 0)) {
                    HouseholdRole.HOUSEHOLD_ADMIN
                } else {
                    HouseholdRole.MEMBER
                }
                HouseholdMemberDetail(
                    id = "hm_${household.id}_$uid",
                    householdId = household.id,
                    userId = uid,
                    name = u?.name?.ifBlank { u.email } ?: uid,
                    email = u?.email ?: "",
                    role = role,
                    joinedAt = household.createdAt
                )
            }
        }

        val myRole = details.find { it.userId == currentUser.id }?.role
        return HouseholdWithMembers(
            household = household,
            currentUserRole = myRole,
            members = details
        )
    }

    /**
     * POST /households/:id/invites (Household Admin only)
     */
    fun inviteToHousehold(householdId: String, name: String, email: String): AppResult<HouseholdInvite> {
        val commId = currentUser.communityId
            ?: return AppResult.Error("You must belong to a community first")
        val household = households.find { it.id == householdId }
            ?: return AppResult.Error("Household not found")

        // Only the Household Admin of THAT household can invite
        if (!isCurrentUserHouseholdAdmin(householdId)) {
            return AppResult.Error("403 Forbidden: Only the Household Admin of this household can send invites.", statusCode = 403)
        }

        if (household.isFull) {
            return AppResult.Error("Household is at maximum capacity (${household.maxCapacity} members).")
        }

        val cleanName = name.trim()
        val cleanEmail = email.trim()
        val emailErr = validateEmail(cleanEmail)
        if (emailErr != null) {
            return AppResult.Error(emailErr)
        }

        // Must match an existing community member by email (and name if provided)
        val targetUser = users.find { u ->
            u.communityId == household.communityId &&
                    u.id.isNotBlank() &&
                    u.email.equals(cleanEmail, ignoreCase = true) &&
                    (cleanName.isBlank() || u.name.equals(cleanName, ignoreCase = true))
        } ?: return AppResult.Error(
            if (cleanName.isBlank()) {
                "No member with email '$cleanEmail' found in your community. Only existing community members can be invited."
            } else {
                "No member named '$cleanName' with email '$cleanEmail' found in your community. Only existing community members can be invited."
            }
        )

        if (targetUser.id == currentUser.id) {
            return AppResult.Error("You are already a member of this household.")
        }

        // Prevent inviting someone who is already in a household
        if (!targetUser.householdId.isNullOrBlank() || householdMembers.any { it.userId == targetUser.id }) {
            return AppResult.Error("${targetUser.name} is already a member of a household.")
        }

        // Prevent duplicate pending invites to the same person for the same household
        val duplicatePending = householdInvites.any {
            it.householdId == householdId &&
                    (it.invitedUserId == targetUser.id || it.invitedEmail.equals(cleanEmail, ignoreCase = true)) &&
                    it.status == InviteStatus.PENDING
        }
        if (duplicatePending) {
            return AppResult.Error("An invitation is already pending for ${targetUser.name}.")
        }

        val invite = HouseholdInvite(
            id = "inv_${UUID.randomUUID().toString().take(8)}",
            householdId = household.id,
            householdName = household.name,
            flatNumber = household.unitNumber,
            invitedUserId = targetUser.id,
            invitedEmail = targetUser.email.lowercase(),
            invitedName = targetUser.name,
            status = InviteStatus.PENDING,
            invitedBy = currentUser.id,
            invitedByName = currentUser.name,
            createdAt = System.currentTimeMillis()
        )

        addOrUpdateHouseholdInvite(invite)
        try { FirebaseManager.syncInviteToFirestore(invite) } catch (_: Exception) {}

        Log.d(TAG, "Household invite sent by ${currentUser.name} to ${targetUser.name} (${targetUser.email}) for ${household.name}")
        return AppResult.Success(invite)
    }

    /**
     * Async invite helper that refreshes community users from Firestore if needed before validating name+email.
     */
    fun inviteToHouseholdWithCloud(
        householdId: String,
        name: String,
        email: String,
        onResult: (AppResult<HouseholdInvite>) -> Unit
    ) {
        val localResult = inviteToHousehold(householdId, name, email)
        if (localResult is AppResult.Success || (localResult as? AppResult.Error)?.statusCode == 403) {
            onResult(localResult)
            return
        }
        val commId = currentUser.communityId
        if (commId.isNullOrBlank()) {
            onResult(localResult)
            return
        }
        try {
            FirebaseManager.fetchCommunityUsers(commId) {
                onResult(inviteToHousehold(householdId, name, email))
            }
        } catch (_: Exception) {
            onResult(localResult)
        }
    }

    /**
     * DELETE /households/:id/invites/:inviteId (Household Admin only)
     */
    fun cancelHouseholdInvite(householdId: String, inviteId: String): AppResult<Unit> {
        if (!isCurrentUserHouseholdAdmin(householdId)) {
            return AppResult.Error("403 Forbidden: Only the Household Admin can cancel invites.", statusCode = 403)
        }
        val invite = householdInvites.find { it.id == inviteId && it.householdId == householdId }
            ?: return AppResult.Error("Invitation not found")
        if (invite.status != InviteStatus.PENDING) {
            return AppResult.Error("Only pending invitations can be cancelled")
        }

        removeHouseholdInviteById(inviteId)
        try { FirebaseManager.deleteInviteFromFirestore(inviteId) } catch (_: Exception) {}

        Log.d(TAG, "Cancelled household invite $inviteId by ${currentUser.name}")
        return AppResult.Success(Unit)
    }

    /**
     * GET /households/:id/invites (Household Admin only)
     */
    fun getHouseholdPendingInvites(householdId: String): AppResult<List<HouseholdInvite>> {
        if (!isCurrentUserHouseholdAdmin(householdId)) {
            return AppResult.Error("403 Forbidden: Only the Household Admin can view pending household invites.", statusCode = 403)
        }
        val list = householdInvites
            .filter { it.householdId == householdId && it.status == InviteStatus.PENDING }
            .sortedByDescending { it.createdAt }
        return AppResult.Success(list)
    }

    /**
     * GET /invites/me
     */
    fun getMyPendingInvites(): AppResult<List<HouseholdInvite>> {
        val list = householdInvites
            .filter {
                it.status == InviteStatus.PENDING &&
                        (it.invitedUserId == currentUser.id ||
                                (currentUser.email.isNotBlank() && it.invitedEmail.equals(currentUser.email, ignoreCase = true)))
            }
            .map { inv ->
                val hh = households.find { it.id == inv.householdId }
                val inviter = users.find { it.id == inv.invitedBy }
                inv.copy(
                    householdName = inv.householdName.ifBlank { hh?.name ?: "Household" },
                    flatNumber = inv.flatNumber.ifBlank { hh?.unitNumber ?: "" },
                    invitedByName = inv.invitedByName.ifBlank { inviter?.name ?: "Household Admin" }
                )
            }
            .sortedByDescending { it.createdAt }
        return AppResult.Success(list)
    }

    /**
     * POST /invites/:id/accept
     */
    fun acceptHouseholdInvite(inviteId: String): AppResult<HouseholdWithMembers> {
        val index = householdInvites.indexOfFirst { it.id == inviteId }
        if (index == -1) return AppResult.Error("Invitation not found")

        val invite = householdInvites[index]
        val isMine = invite.invitedUserId == currentUser.id ||
                (currentUser.email.isNotBlank() && invite.invitedEmail.equals(currentUser.email, ignoreCase = true))
        if (!isMine) {
            return AppResult.Error("403 Forbidden: This invitation does not belong to you.", statusCode = 403)
        }
        if (invite.status != InviteStatus.PENDING) {
            return AppResult.Error("This invitation has already been ${invite.status.displayName.lowercase()}.")
        }
        if (!currentUser.householdId.isNullOrBlank() || householdMembers.any { it.userId == currentUser.id }) {
            return AppResult.Error("You are already in a household. Leave your current household before accepting a new invitation.")
        }

        val hhIndex = households.indexOfFirst { it.id == invite.householdId }
        if (hhIndex == -1) return AppResult.Error("Target household no longer exists")
        val targetHh = households[hhIndex]

        if (targetHh.isFull) {
            return AppResult.Error("Household is at maximum capacity (${targetHh.maxCapacity} members). Cannot join.")
        }

        val now = System.currentTimeMillis()
        val updatedInvite = invite.copy(status = InviteStatus.ACCEPTED)
        addOrUpdateHouseholdInvite(updatedInvite)

        val newMember = HouseholdMember(
            id = "hm_${targetHh.id}_${currentUser.id}",
            householdId = targetHh.id,
            userId = currentUser.id,
            role = HouseholdRole.MEMBER,
            joinedAt = now
        )
        addOrUpdateHouseholdMember(newMember)

        val updatedMembersList = (targetHh.memberIds + currentUser.id).distinct()
        val updatedHh = targetHh.copy(memberIds = updatedMembersList)
        households[hhIndex] = updatedHh

        currentUser = currentUser.copy(householdId = updatedHh.id)
        val userIdx = users.indexOfFirst { it.id == currentUser.id }
        if (userIdx != -1) users[userIdx] = currentUser else users.add(currentUser)

        dbHelper?.insertOrUpdateHousehold(updatedHh)
        dbHelper?.insertOrUpdateUser(currentUser)
        try { FirebaseManager.saveUserProfile(currentUser) } catch (_: Exception) {}
        try { FirebaseManager.syncHouseholdToFirestore(updatedHh) } catch (_: Exception) {}
        try { FirebaseManager.syncHouseholdMemberToFirestore(newMember) } catch (_: Exception) {}
        try { FirebaseManager.syncInviteToFirestore(updatedInvite) } catch (_: Exception) {}

        Log.d(TAG, "User ${currentUser.name} accepted invite $inviteId and joined ${updatedHh.name} as Member")
        return AppResult.Success(buildHouseholdWithMembers(updatedHh))
    }

    /**
     * POST /invites/:id/decline
     */
    fun declineHouseholdInvite(inviteId: String): AppResult<HouseholdInvite> {
        val index = householdInvites.indexOfFirst { it.id == inviteId }
        if (index == -1) return AppResult.Error("Invitation not found")

        val invite = householdInvites[index]
        val isMine = invite.invitedUserId == currentUser.id ||
                (currentUser.email.isNotBlank() && invite.invitedEmail.equals(currentUser.email, ignoreCase = true))
        if (!isMine) {
            return AppResult.Error("403 Forbidden: This invitation does not belong to you.", statusCode = 403)
        }
        if (invite.status != InviteStatus.PENDING) {
            return AppResult.Error("This invitation has already been ${invite.status.displayName.lowercase()}.")
        }

        val updatedInvite = invite.copy(status = InviteStatus.DECLINED)
        addOrUpdateHouseholdInvite(updatedInvite)
        try { FirebaseManager.syncInviteToFirestore(updatedInvite) } catch (_: Exception) {}

        Log.d(TAG, "User ${currentUser.name} declined invite $inviteId")
        return AppResult.Success(updatedInvite)
    }

    /**
     * GET /admin/households (Community Admin / Incharge only)
     */
    fun getAdminHouseholds(): AppResult<List<AdminHouseholdSummary>> {
        if (!currentUser.role.isIncharge) {
            return AppResult.Error("403 Forbidden: Only community Incharge/Admin can list all households.", statusCode = 403)
        }
        val commId = currentUser.communityId
            ?: return AppResult.Error("You must belong to a community first")
        val list = households
            .filter { it.communityId == commId }
            .sortedBy { it.unitNumber.lowercase() }
            .map { hh ->
                val count = householdMembers.count { it.householdId == hh.id && it.userId.isNotBlank() }
                    .let { recCount -> if (recCount > 0) recCount else hh.memberIds.count { id -> id.isNotBlank() } }
                AdminHouseholdSummary(
                    id = hh.id,
                    communityId = hh.communityId,
                    name = hh.name,
                    flatNumber = hh.unitNumber,
                    memberCount = count,
                    createdBy = hh.createdBy,
                    createdAt = hh.createdAt
                )
            }
        return AppResult.Success(list)
    }

    /**
     * GET /admin/households/:id (Community Admin / Incharge only)
     */
    fun getAdminHouseholdDetail(householdId: String): AppResult<HouseholdWithMembers> {
        if (!currentUser.role.isIncharge) {
            return AppResult.Error("403 Forbidden: Only community Incharge/Admin can view household details.", statusCode = 403)
        }
        val commId = currentUser.communityId
            ?: return AppResult.Error("You must belong to a community first")
        val hh = households.find { it.id == householdId && it.communityId == commId }
            ?: return AppResult.Error("Household not found in this community")
        return AppResult.Success(buildHouseholdWithMembers(hh))
    }

    /**
     * Admin-only count of Residents in the community who are not yet in any household.
     */
    fun getUnassignedResidentsCount(): AppResult<Int> {
        if (!currentUser.role.isIncharge) {
            return AppResult.Error("403 Forbidden: Only community Incharge/Admin can view unassigned resident counts.", statusCode = 403)
        }
        val commId = currentUser.communityId
            ?: return AppResult.Error("You must belong to a community first")
        val count = users.count { u ->
            u.communityId == commId &&
                    u.role.isResident &&
                    u.householdId.isNullOrBlank() &&
                    householdMembers.none { it.userId == u.id }
        }
        return AppResult.Success(count)
    }

    /**
     * Leaves current household, reducing member count and persisting state to SQLite & Firestore.
     * Consistent admin-leave rule:
     * - If the leaving user is HOUSEHOLD_ADMIN and other members remain, transfer HOUSEHOLD_ADMIN to the earliest-joined remaining member.
     * - If no members remain, delete the empty household and cancel its pending invites so the flat number is freed.
     */
    fun leaveHousehold(): AppResult<Unit> {
        val currentHhId = currentUser.householdId
            ?: householdMembers.find { it.userId == currentUser.id }?.householdId
            ?: return AppResult.Error("You are not currently in any household")

        val leavingMember = householdMembers.find { it.userId == currentUser.id && it.householdId == currentHhId }
        val wasAdmin = leavingMember?.role == HouseholdRole.HOUSEHOLD_ADMIN

        removeHouseholdMemberByUserId(currentUser.id)
        try { FirebaseManager.deleteHouseholdMemberFromFirestore(leavingMember?.id ?: "hm_${currentHhId}_${currentUser.id}") } catch (_: Exception) {}

        val index = households.indexOfFirst { it.id == currentHhId }
        if (index != -1) {
            val hh = households[index]
            val updatedMembers = hh.memberIds.filter { it != currentUser.id }
            val remainingMemberRecords = householdMembers
                .filter { it.householdId == currentHhId }
                .sortedBy { it.joinedAt }

            if (updatedMembers.isEmpty() && remainingMemberRecords.isEmpty()) {
                // Empty household cleanup
                households.removeAt(index)
                dbHelper?.deleteHousehold(currentHhId)
                try { FirebaseManager.deleteHouseholdFromFirestore(currentHhId) } catch (_: Exception) {}

                val pendingForHh = householdInvites.filter { it.householdId == currentHhId && it.status == InviteStatus.PENDING }
                pendingForHh.forEach { inv ->
                    removeHouseholdInviteById(inv.id)
                    try { FirebaseManager.deleteInviteFromFirestore(inv.id) } catch (_: Exception) {}
                }
            } else {
                val updatedHh = hh.copy(memberIds = updatedMembers)
                households[index] = updatedHh
                dbHelper?.insertOrUpdateHousehold(updatedHh)
                try { FirebaseManager.syncHouseholdToFirestore(updatedHh) } catch (_: Exception) {}

                // Transfer Household Admin role to earliest remaining member if needed
                if (wasAdmin && remainingMemberRecords.none { it.role == HouseholdRole.HOUSEHOLD_ADMIN }) {
                    val nextAdmin = remainingMemberRecords.firstOrNull()
                    if (nextAdmin != null) {
                        val promoted = nextAdmin.copy(role = HouseholdRole.HOUSEHOLD_ADMIN)
                        addOrUpdateHouseholdMember(promoted)
                        try { FirebaseManager.syncHouseholdMemberToFirestore(promoted) } catch (_: Exception) {}
                        Log.d(TAG, "Transferred Household Admin role in $currentHhId to user ${promoted.userId}")
                    }
                }
            }
        }

        currentUser = currentUser.copy(householdId = null)
        val userIndex = users.indexOfFirst { it.id == currentUser.id }
        if (userIndex != -1) {
            users[userIndex] = currentUser
        }
        dbHelper?.insertOrUpdateUser(currentUser)
        try { FirebaseManager.saveUserProfile(currentUser) } catch (_: Exception) {}

        Log.d(TAG, "User ${currentUser.name} left household $currentHhId")
        return AppResult.Success(Unit)
    }

    /**
     * Leaves current community (and any household within it), resetting user community state.
     */
    fun leaveCommunity(): AppResult<Unit> {
        val currentCommId = currentUser.communityId
            ?: return AppResult.Error("You are not currently in any community")

        // First leave household if joined
        if (currentUser.householdId != null) {
            leaveHousehold()
        }

        currentUser = currentUser.copy(
            communityId = null,
            householdId = null
        )
        val userIndex = users.indexOfFirst { it.id == currentUser.id }
        if (userIndex != -1) {
            users[userIndex] = currentUser
        }
        dbHelper?.insertOrUpdateUser(currentUser)
        try { FirebaseManager.saveUserProfile(currentUser) } catch (_: Exception) {}

        Log.d(TAG, "User ${currentUser.name} left community $currentCommId")
        return AppResult.Success(Unit)
    }

    /**
     * Adds or updates a user in memory and in SQLite.
     */
    fun addOrUpdateUser(user: User) {
        val index = users.indexOfFirst { it.id == user.id }
        if (index != -1) {
            users[index] = user
        } else {
            users.add(user)
        }
        if (user.id == currentUser.id && isAuthenticated) {
            currentUser = currentUser.copy(
                name = user.name,
                email = user.email,
                phone = user.phone,
                role = user.role,
                communityId = user.communityId,
                householdId = user.householdId
            )
        }
        dbHelper?.insertOrUpdateUser(user)
    }

    /**
     * Adds or updates a household in memory and in SQLite.
     */
    fun addOrUpdateHousehold(household: Household) {
        val index = households.indexOfFirst { it.id == household.id }
        if (index != -1) {
            households[index] = household
        } else {
            households.add(household)
        }
        dbHelper?.insertOrUpdateHousehold(household)
    }

    fun removeHouseholdById(householdId: String) {
        households.removeAll { it.id == householdId }
        dbHelper?.deleteHousehold(householdId)
    }

    fun addOrUpdateHouseholdMember(member: HouseholdMember) {
        if (member.userId.isBlank()) return
        val existingIdx = householdMembers.indexOfFirst { it.id == member.id || it.userId == member.userId }
        if (existingIdx != -1) {
            householdMembers[existingIdx] = member
        } else {
            householdMembers.add(member)
        }
        dbHelper?.insertOrUpdateHouseholdMember(member)
    }

    fun removeHouseholdMemberByUserId(userId: String) {
        householdMembers.removeAll { it.userId == userId }
        dbHelper?.deleteHouseholdMemberByUserId(userId)
    }

    fun addOrUpdateHouseholdInvite(invite: HouseholdInvite) {
        val existingIdx = householdInvites.indexOfFirst { it.id == invite.id }
        if (existingIdx != -1) {
            householdInvites[existingIdx] = invite
        } else {
            householdInvites.add(0, invite)
        }
        dbHelper?.insertOrUpdateHouseholdInvite(invite)
    }

    fun removeHouseholdInviteById(inviteId: String) {
        householdInvites.removeAll { it.id == inviteId }
        dbHelper?.deleteHouseholdInvite(inviteId)
    }

    /**
     * Adds or updates an alert in memory and in SQLite.
     */
    fun addOrUpdateAlert(alert: CommunityAlert) {
        val index = alerts.indexOfFirst { it.id == alert.id }
        if (index != -1) {
            alerts[index] = alert
        } else {
            alerts.add(0, alert)
        }
        dbHelper?.insertOrUpdateAlert(alert)
    }

    /**
     * Adds or updates a ticket in memory and in SQLite.
     */
    fun addOrUpdateTicket(ticket: Ticket) {
        val index = tickets.indexOfFirst { it.id == ticket.id }
        if (index != -1) {
            tickets[index] = ticket
        } else {
            tickets.add(0, ticket)
        }
        dbHelper?.insertOrUpdateTicket(ticket)
    }

    /**
     * Adds or updates a meeting in memory and in SQLite.
     */
    fun addOrUpdateMeeting(meeting: Meeting) {
        val index = meetings.indexOfFirst { it.id == meeting.id }
        if (index != -1) {
            meetings[index] = meeting
        } else {
            meetings.add(0, meeting)
        }
        dbHelper?.insertOrUpdateMeeting(meeting)
    }

    // -------------------------------------------------------------
    // Ticket operations with strict validation & role restrictions
    // -------------------------------------------------------------

    fun raiseTicket(
        title: String,
        description: String,
        category: TicketCategory,
        priority: TicketPriority,
        imageUri: String?
    ): AppResult<Ticket> {
        val trimmedTitle = title.trim()
        val trimmedDesc = description.trim()

        // Validation rules
        if (trimmedTitle.length < 5) {
            return AppResult.Error("Title must be at least 5 characters")
        }
        if (trimmedDesc.length < 15) {
            return AppResult.Error("Description must be at least 15 characters")
        }
        if (imageUri.isNullOrBlank()) {
            return AppResult.Error("A photo is required when reporting an issue")
        }

        // Prevent duplicate tickets with identical title within 1 minute
        val oneMinuteAgo = System.currentTimeMillis() - 60_000L
        val isDuplicate = tickets.any {
            it.title.equals(trimmedTitle, ignoreCase = true) && it.createdAt >= oneMinuteAgo
        }
        if (isDuplicate) {
            Log.w(TAG, "Duplicate ticket rejected: '$trimmedTitle'")
            return AppResult.Error("A ticket with an identical title was submitted recently. Please wait a minute.")
        }

        val ticket = Ticket(
            id = "t_${UUID.randomUUID().toString().take(8)}",
            title = trimmedTitle,
            description = trimmedDesc,
            category = category,
            priority = priority,
            imageUri = imageUri,
            reporter = currentUser.name.ifBlank { "Resident" },
            reporterId = currentUser.id.ifBlank { "user_resident" },
            createdAt = System.currentTimeMillis(),
            status = TicketStatus.OPEN,
            history = listOf(
                TicketHistoryEntry(
                    fromStatus = null,
                    toStatus = TicketStatus.OPEN,
                    changedBy = currentUser.name.ifBlank { "Resident" },
                    comment = "Issue reported"
                )
            )
        )

        // Insert at beginning so newest tickets appear first
        tickets.add(0, ticket)
        dbHelper?.insertOrUpdateTicket(ticket)
        try { FirebaseManager.syncTicketToFirestore(ticket) } catch (_: Exception) {}
        Log.d(TAG, "Ticket raised successfully: [${ticket.id}] ${ticket.title} by ${ticket.reporter}")
        return AppResult.Success(ticket)
    }

    fun assignAndVerifyTicket(
        ticketId: String,
        workerName: String,
        workerPhone: String,
        targetDate: String,
        targetDateMillis: Long?
    ): AppResult<Ticket> {
        // Role check: Only Incharge can assign worker and transition status
        if (!currentUser.role.isIncharge) {
            Log.w(TAG, "Unauthorized status change attempt by ${currentUser.name} (${currentUser.role})")
            return AppResult.Error("Only an Incharge can verify and assign tickets")
        }

        val index = tickets.indexOfFirst { it.id == ticketId }
        if (index == -1) return AppResult.Error("Ticket not found")

        val currentTicket = tickets[index]

        // Status transition check: Must move strictly forward from OPEN to ACTIVE
        if (!currentTicket.status.canTransitionTo(TicketStatus.ACTIVE)) {
            return AppResult.Error("Invalid status transition from ${currentTicket.status} to ACTIVE")
        }

        val trimmedWorker = workerName.trim()
        val trimmedPhone = workerPhone.trim().replace(Regex("[^0-9]"), "")
        val trimmedDate = targetDate.trim()

        if (trimmedWorker.length < 3) {
            return AppResult.Error("Worker name must be at least 3 characters")
        }
        if (trimmedPhone.length != 10) {
            return AppResult.Error("Worker phone must be exactly 10 digits")
        }
        if (trimmedDate.isBlank()) {
            return AppResult.Error("Target completion date is required")
        }

        // Validate target date cannot be in the past (allow today until start of yesterday)
        if (targetDateMillis != null) {
            val startOfToday = System.currentTimeMillis() - 86400000L
            if (targetDateMillis < startOfToday) {
                return AppResult.Error("Target date cannot be in the past")
            }
        }

        val newHistory = currentTicket.history + TicketHistoryEntry(
            fromStatus = currentTicket.status,
            toStatus = TicketStatus.ACTIVE,
            changedBy = "${currentUser.name} (Incharge)",
            comment = "Assigned to $trimmedWorker (Ph: $trimmedPhone), target: $trimmedDate"
        )

        val updatedTicket = currentTicket.copy(
            status = TicketStatus.ACTIVE,
            assignedWorker = trimmedWorker,
            workerPhone = trimmedPhone,
            targetDate = trimmedDate,
            targetDateMillis = targetDateMillis,
            history = newHistory
        )

        tickets[index] = updatedTicket
        dbHelper?.insertOrUpdateTicket(updatedTicket)
        try { FirebaseManager.syncTicketToFirestore(updatedTicket) } catch (_: Exception) {}
        Log.d(TAG, "Ticket [${updatedTicket.id}] moved to ACTIVE, worker: $trimmedWorker")
        return AppResult.Success(updatedTicket)
    }

    fun markTicketVerified(ticketId: String, verificationNote: String = "Work verified and completed"): AppResult<Ticket> {
        // Role check
        if (!currentUser.role.isIncharge) {
            Log.w(TAG, "Unauthorized verify attempt by ${currentUser.name}")
            return AppResult.Error("Only an Incharge can mark tickets as verified")
        }

        val index = tickets.indexOfFirst { it.id == ticketId }
        if (index == -1) return AppResult.Error("Ticket not found")

        val currentTicket = tickets[index]

        // Status transition check: Must move strictly forward from ACTIVE to DONE
        if (!currentTicket.status.canTransitionTo(TicketStatus.DONE)) {
            return AppResult.Error("Cannot mark as verified: ticket must be in 'Active' status first")
        }

        val newHistory = currentTicket.history + TicketHistoryEntry(
            fromStatus = currentTicket.status,
            toStatus = TicketStatus.DONE,
            changedBy = "${currentUser.name} (Incharge)",
            comment = verificationNote.ifBlank { "Work completed and verified by Incharge" }
        )

        val updatedTicket = currentTicket.copy(
            status = TicketStatus.DONE,
            history = newHistory
        )

        tickets[index] = updatedTicket
        dbHelper?.insertOrUpdateTicket(updatedTicket)
        try { FirebaseManager.syncTicketToFirestore(updatedTicket) } catch (_: Exception) {}
        Log.d(TAG, "Ticket [${updatedTicket.id}] marked as DONE by ${currentUser.name}")
        return AppResult.Success(updatedTicket)
    }

    fun addTicketComment(ticketId: String, message: String): AppResult<TicketComment> {
        val trimmed = message.trim()
        if (trimmed.isBlank()) {
            return AppResult.Error("Comment cannot be empty")
        }

        val index = tickets.indexOfFirst { it.id == ticketId }
        if (index == -1) return AppResult.Error("Ticket not found")

        val comment = TicketComment(
            ticketId = ticketId,
            authorName = currentUser.name,
            authorRole = currentUser.role,
            message = trimmed
        )

        val ticket = tickets[index]
        val updatedTicket = ticket.copy(comments = ticket.comments + comment)
        tickets[index] = updatedTicket
        dbHelper?.insertOrUpdateTicket(updatedTicket)
        try {
            FirebaseManager.syncTicketToFirestore(updatedTicket)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing comment to Firestore", e)
        }
        Log.d(TAG, "Comment added to ticket $ticketId by ${currentUser.name}")
        return AppResult.Success(comment)
    }

    // -------------------------------------------------------------
    // Alert operations
    // -------------------------------------------------------------

    fun createAlert(title: String, message: String, severity: AlertSeverity, dateTime: String?): AppResult<CommunityAlert> {
        if (!currentUser.role.isIncharge) {
            return AppResult.Error("Only an Incharge can post alerts")
        }

        val trimmedTitle = title.trim()
        val trimmedMsg = message.trim()

        if (trimmedTitle.length < 3) return AppResult.Error("Title must be at least 3 characters")
        if (trimmedMsg.length < 5) return AppResult.Error("Message must be at least 5 characters")

        val alert = CommunityAlert(
            id = "alert_${UUID.randomUUID().toString().take(8)}",
            title = trimmedTitle,
            message = trimmedMsg,
            severity = severity,
            dateTime = dateTime?.trim()?.ifBlank { null },
            postedBy = "${currentUser.name} (Incharge)",
            createdAt = System.currentTimeMillis()
        )

        addOrUpdateAlert(alert)
        try {
            FirebaseManager.syncAlertToFirestore(alert)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing alert to Firestore", e)
        }
        Log.d(TAG, "Alert posted and synced to cloud: [${alert.severity}] ${alert.title}")
        return AppResult.Success(alert)
    }

    // -------------------------------------------------------------
    // Meeting operations
    // -------------------------------------------------------------

    fun createMeeting(title: String, place: String, date: String, time: String, agenda: String): AppResult<Meeting> {
        if (!currentUser.role.isIncharge) {
            return AppResult.Error("Only an Incharge can schedule meetings")
        }

        if (title.trim().length < 3) return AppResult.Error("Meeting title must be at least 3 characters")
        if (place.trim().isBlank()) return AppResult.Error("Meeting place is required")
        if (date.trim().isBlank()) return AppResult.Error("Meeting date is required")
        if (time.trim().isBlank()) return AppResult.Error("Meeting time is required")
        if (agenda.trim().length < 5) return AppResult.Error("Agenda must be at least 5 characters")

        val meeting = Meeting(
            id = "meet_${UUID.randomUUID().toString().take(8)}",
            title = title.trim(),
            place = place.trim(),
            date = date.trim(),
            time = time.trim(),
            agenda = agenda.trim(),
            attendeeIds = listOf(currentUser.id),
            createdBy = "${currentUser.name} (Incharge)",
            createdAt = System.currentTimeMillis()
        )

        addOrUpdateMeeting(meeting)
        try {
            FirebaseManager.syncMeetingToFirestore(meeting)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing meeting to Firestore", e)
        }
        Log.d(TAG, "Meeting scheduled and synced to cloud: ${meeting.title}")
        return AppResult.Success(meeting)
    }

    fun toggleMeetingAttendance(meetingId: String): AppResult<Meeting> {
        val index = meetings.indexOfFirst { it.id == meetingId }
        if (index == -1) return AppResult.Error("Meeting not found")

        val meeting = meetings[index]
        val userId = currentUser.id
        val newAttendees = if (meeting.attendeeIds.contains(userId)) {
            meeting.attendeeIds - userId
        } else {
            meeting.attendeeIds + userId
        }

        val updatedMeeting = meeting.copy(attendeeIds = newAttendees)
        addOrUpdateMeeting(updatedMeeting)
        try {
            FirebaseManager.syncMeetingToFirestore(updatedMeeting)
        } catch (e: Exception) {
            Log.e(TAG, "Error syncing meeting attendance to Firestore", e)
        }
        Log.d(TAG, "Meeting attendance toggled for $userId on ${meeting.title}: now ${newAttendees.size} attending")
        return AppResult.Success(updatedMeeting)
    }

    // -------------------------------------------------------------
    // Discussion operations
    // -------------------------------------------------------------

    fun createTopic(title: String): AppResult<Topic> {
        val trimmed = title.trim()
        if (trimmed.length < 5) {
            return AppResult.Error("Topic title must be at least 5 characters")
        }

        val topic = Topic(
            id = "top_${UUID.randomUUID().toString().take(8)}",
            title = trimmed,
            author = currentUser.name
        )

        topics.add(0, topic)
        Log.d(TAG, "Discussion topic created: ${topic.title} by ${topic.author}")
        return AppResult.Success(topic)
    }

    fun addTopicComment(topicId: String, text: String): AppResult<TopicComment> {
        val trimmed = text.trim()
        if (trimmed.isBlank()) {
            return AppResult.Error("Comment cannot be empty")
        }

        val index = topics.indexOfFirst { it.id == topicId }
        if (index == -1) return AppResult.Error("Topic not found")

        val comment = TopicComment(
            topicId = topicId,
            author = currentUser.name,
            text = trimmed
        )

        val topic = topics[index]
        topics[index] = topic.copy(comments = topic.comments + comment)
        Log.d(TAG, "Discussion comment added to topic $topicId by ${currentUser.name}")
        return AppResult.Success(comment)
    }

    // -------------------------------------------------------------
    // Query & Filtering helpers (using Kotlin collection functions)
    // -------------------------------------------------------------

    fun getTicketById(id: String): Ticket? {
        return tickets.find { it.id == id }
    }

    fun getTopicById(id: String): Topic? {
        return topics.find { it.id == id }
    }

    fun getTicketsByStatus(status: TicketStatus): List<Ticket> {
        return tickets.filter { it.status == status }
    }

    fun filterTickets(
        status: TicketStatus,
        category: TicketCategory? = null,
        query: String = ""
    ): List<Ticket> {
        val cleanQuery = query.trim().lowercase()
        return tickets
            .filter { it.status == status }
            .filter { category == null || it.category == category }
            .filter {
                cleanQuery.isEmpty() ||
                        it.title.lowercase().contains(cleanQuery) ||
                        it.description.lowercase().contains(cleanQuery) ||
                        it.reporter.lowercase().contains(cleanQuery) ||
                        (it.assignedWorker?.lowercase()?.contains(cleanQuery) == true)
            }
            .sortedByDescending { it.createdAt }
    }

    fun getCriticalAlerts(): List<CommunityAlert> {
        return alerts.filter { it.severity == AlertSeverity.CRITICAL }
    }

    fun getUpcomingMeetings(): List<Meeting> {
        return meetings.sortedBy { it.date }
    }

    fun getLatestTickets(limit: Int = 3): List<Ticket> {
        return tickets.sortedByDescending { it.createdAt }.take(limit)
    }

    // -------------------------------------------------------------
    // Form Validation helper methods
    // -------------------------------------------------------------

    fun validateTitle(title: String): String? = when {
        title.isBlank() -> "Title is required"
        title.trim().length < 5 -> "Title must be at least 5 characters"
        title.trim().length > 80 -> "Title must not exceed 80 characters"
        else -> null
    }

    fun validateDescription(desc: String): String? = when {
        desc.isBlank() -> "Description is required"
        desc.trim().length < 15 -> "Description must be at least 15 characters"
        desc.trim().length > 1000 -> "Description must not exceed 1000 characters"
        else -> null
    }

    fun validateWorkerName(name: String): String? = when {
        name.isBlank() -> "Worker name is required"
        name.trim().length < 3 -> "Name must be at least 3 characters"
        else -> null
    }

    fun validatePhoneNumber(phone: String): String? {
        val digitsOnly = phone.trim().replace(Regex("[^0-9]"), "")
        return when {
            digitsOnly.isBlank() -> "Phone number is required"
            digitsOnly.length != 10 -> "Phone number must be exactly 10 digits"
            else -> null
        }
    }

    fun validateCommunityName(name: String): String? = when {
        name.isBlank() -> "Community name is required"
        name.trim().length < 3 -> "Name must be at least 3 characters"
        else -> null
    }

    fun validateJoinCode(code: String): String? = when {
        code.isBlank() -> "Join code is required"
        code.trim().length != 6 -> "Join code must be 6 characters"
        else -> null
    }

    fun validateEmail(email: String): String? {
        val trimmed = email.trim()
        return when {
            trimmed.isBlank() -> "Email address is required"
            !trimmed.contains("@") || !trimmed.contains(".") || trimmed.length < 5 -> "Please enter a valid email address"
            else -> null
        }
    }

    fun validatePassword(password: String): String? {
        val trimmed = password.trim()
        return when {
            trimmed.isBlank() -> "Password is required"
            trimmed.length < 6 -> "Password must be at least 6 characters"
            else -> null
        }
    }

    fun validateFullName(name: String): String? {
        val trimmed = name.trim()
        return when {
            trimmed.isBlank() -> "Full name is required"
            trimmed.length < 3 -> "Name must be at least 3 characters"
            else -> null
        }
    }

    fun validateConfirmPassword(password: String, confirm: String): String? {
        val trimmedConfirm = confirm.trim()
        return when {
            trimmedConfirm.isBlank() -> "Please confirm your password"
            password != confirm -> "Passwords do not match"
            else -> null
        }
    }
}

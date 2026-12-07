package com.example.communitycare.data

import android.content.Context
import android.util.Log
import com.example.communitycare.model.*
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

/**
 * Official Firebase Manager for CommunityCare.
 * Provides cloud-synchronized Authentication via FirebaseAuth and real-time database via Cloud Firestore.
 * Handles graceful offline fallback and network exceptions without crashing.
 */
object FirebaseManager {
    private const val TAG = "FirebaseManager"

    // Lazy Firebase instances
    val auth: FirebaseAuth by lazy {
        try {
            FirebaseAuth.getInstance()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize FirebaseAuth", e)
            throw e
        }
    }

    val firestore: FirebaseFirestore by lazy {
        try {
            FirebaseFirestore.getInstance()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize FirebaseFirestore", e)
            throw e
        }
    }

    private var ticketsListener: ListenerRegistration? = null
    private var alertsListener: ListenerRegistration? = null
    private var meetingsListener: ListenerRegistration? = null
    private var householdsListener: ListenerRegistration? = null
    private var householdMembersListener: ListenerRegistration? = null
    private var householdInvitesListener: ListenerRegistration? = null
    private var usersListener: ListenerRegistration? = null

    // -------------------------------------------------------------
    // Firebase Authentication
    // -------------------------------------------------------------

    /**
     * Signs in with email and password via Firebase Auth.
     */
    fun signIn(
        email: String,
        pass: String,
        onComplete: (AppResult<User>) -> Unit
    ) {
        val cleanEmail = email.trim()
        val cleanPass = pass.trim()

        if (cleanEmail.isBlank()) {
            onComplete(AppResult.Error("Email cannot be blank"))
            return
        }
        if (cleanPass.isBlank()) {
            onComplete(AppResult.Error("Password cannot be blank"))
            return
        }

        try {
            auth.signInWithEmailAndPassword(cleanEmail, cleanPass)
                .addOnSuccessListener { authResult ->
                    val fbUser = authResult.user
                    Log.d(TAG, "Firebase Auth sign-in successful: uid=${fbUser?.uid}")
                    // Fetch user profile from Firestore or local repository
                    fetchUserProfile(fbUser?.uid ?: "", cleanEmail) { user ->
                        startRealtimeListeners()
                        onComplete(AppResult.Success(user))
                    }
                }
                .addOnFailureListener { exception ->
                    Log.w(TAG, "Firebase Auth sign-in failed: ${exception.localizedMessage}")
                    val msg = exception.localizedMessage ?: ""
                    if (exception is com.google.firebase.auth.FirebaseAuthInvalidCredentialsException ||
                        msg.contains("password", ignoreCase = true) ||
                        msg.contains("invalid", ignoreCase = true) ||
                        msg.contains("credential", ignoreCase = true)
                    ) {
                        val localResult = CommunityCareRepository.login(cleanEmail, cleanPass)
                        if (localResult is AppResult.Success) {
                            onComplete(localResult)
                        } else {
                            onComplete(AppResult.Error("Incorrect password for '$cleanEmail'. Please check your password."))
                        }
                    } else if (exception is com.google.firebase.auth.FirebaseAuthInvalidUserException ||
                        msg.contains("no user", ignoreCase = true) ||
                        msg.contains("user not found", ignoreCase = true)
                    ) {
                        val localResult = CommunityCareRepository.login(cleanEmail, cleanPass)
                        if (localResult is AppResult.Success) {
                            onComplete(localResult)
                        } else {
                            onComplete(AppResult.Error("No account found with '$cleanEmail'. Please tap 'Create account' to register."))
                        }
                    } else {
                        val localResult = CommunityCareRepository.login(cleanEmail, cleanPass)
                        if (localResult is AppResult.Success) {
                            onComplete(localResult)
                        } else {
                            onComplete(AppResult.Error(exception.localizedMessage ?: "Sign in failed. Please check your credentials."))
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during Firebase signIn", e)
            val localResult = CommunityCareRepository.login(cleanEmail, cleanPass)
            onComplete(localResult)
        }
    }

    /**
     * Signs up a new user via Firebase Auth and stores profile in Firestore.
     */
    fun signUp(
        name: String,
        email: String,
        pass: String,
        phone: String = "",
        role: UserRole = UserRole.RESIDENT,
        communityId: String? = null,
        householdId: String? = null,
        onComplete: (AppResult<User>) -> Unit
    ) {
        val cleanEmail = email.trim()
        val cleanPass = pass.trim()

        try {
            auth.createUserWithEmailAndPassword(cleanEmail, cleanPass)
                .addOnSuccessListener { authResult ->
                    val fbUser = authResult.user
                    val userId = fbUser?.uid ?: "user_${System.currentTimeMillis()}"
                    val newUser = User(
                        id = userId,
                        name = name.trim(),
                        email = cleanEmail,
                        phone = phone.trim(),
                        role = role,
                        password = cleanPass,
                        communityId = communityId,
                        householdId = householdId
                    )
                    Log.d(TAG, "Firebase Auth account created: ${newUser.email} ($role)")
                    // Save to Firestore
                    saveUserProfile(newUser)
                    // Also save to local repository & SQLite
                    CommunityCareRepository.register(
                        name = name,
                        email = cleanEmail,
                        password = cleanPass,
                        phone = phone,
                        role = role,
                        communityId = communityId,
                        householdId = householdId,
                        id = userId
                    )
                    startRealtimeListeners()
                    onComplete(AppResult.Success(newUser))
                }
                .addOnFailureListener { exception ->
                    Log.w(TAG, "Firebase Auth signUp failed: ${exception.localizedMessage}")
                    if (exception is FirebaseAuthUserCollisionException) {
                        Log.d(TAG, "FirebaseAuthUserCollisionException for $cleanEmail - attempting cloud sign in")
                        auth.signInWithEmailAndPassword(cleanEmail, cleanPass)
                            .addOnSuccessListener { authResult ->
                                val fbUser = authResult.user
                                Log.d(TAG, "Sign-in collision fallback successful for uid=${fbUser?.uid}")
                                fetchUserProfile(fbUser?.uid ?: "", cleanEmail) { loadedUser ->
                                    val updatedUser = loadedUser.copy(
                                        name = if (loadedUser.name.isBlank() || loadedUser.name == "Community Member") name.trim() else loadedUser.name,
                                        phone = if (loadedUser.phone.isBlank()) phone.trim() else loadedUser.phone,
                                        role = if (loadedUser.role == UserRole.RESIDENT && role == UserRole.INCHARGE) role else loadedUser.role
                                    )
                                    saveUserProfile(updatedUser)
                                    CommunityCareRepository.setCurrentUserSession(updatedUser)
                                    startRealtimeListeners()
                                    onComplete(AppResult.Success(updatedUser))
                                }
                            }
                            .addOnFailureListener {
                                onComplete(AppResult.Error("An account with email '$cleanEmail' already exists in Firebase Auth. Please switch to the 'Sign in' tab to log in."))
                            }
                        return@addOnFailureListener
                    }
                    // Offline/network fallback to local registration, then sync profile when online
                    val localResult = CommunityCareRepository.register(
                        name = name,
                        email = cleanEmail,
                        password = cleanPass,
                        phone = phone,
                        role = role,
                        communityId = communityId,
                        householdId = householdId
                    )
                    if (localResult is AppResult.Success) {
                        saveUserProfile(localResult.data)
                    }
                    onComplete(localResult)
                }
        } catch (e: Exception) {
            Log.e(TAG, "Exception during Firebase signUp", e)
            val localResult = CommunityCareRepository.register(
                name = name,
                email = cleanEmail,
                password = cleanPass,
                phone = phone,
                role = role,
                communityId = communityId,
                householdId = householdId
            )
            onComplete(localResult)
        }
    }

    fun signOut() {
        stopRealtimeListeners()
        try {
            auth.signOut()
            Log.d(TAG, "Firebase Auth signed out")
        } catch (e: Exception) {
            Log.e(TAG, "Error signing out of Firebase", e)
        }
        CommunityCareRepository.logout()
    }

    /**
     * Completely wipes all documents across Cloud Firestore collections.
     */
    fun wipeCloudFirestoreDatabase(onComplete: (() -> Unit)? = null) {
        stopRealtimeListeners()
        try {
            auth.signOut()
        } catch (_: Exception) {}

        val collections = listOf(
            "users",
            "communities",
            "households",
            "household_members",
            "household_invites",
            "tickets",
            "alerts",
            "meetings",
            "topics"
        )
        var pending = collections.size
        for (col in collections) {
            try {
                firestore.collection(col).get()
                    .addOnSuccessListener { snapshot ->
                        if (!snapshot.isEmpty) {
                            val batch = firestore.batch()
                            for (doc in snapshot.documents) {
                                batch.delete(doc.reference)
                            }
                            batch.commit().addOnCompleteListener {
                                pending--
                                if (pending <= 0) {
                                    Log.d(TAG, "All Cloud Firestore collections wiped clean.")
                                    onComplete?.invoke()
                                }
                            }
                        } else {
                            pending--
                            if (pending <= 0) onComplete?.invoke()
                        }
                    }
                    .addOnFailureListener {
                        pending--
                        if (pending <= 0) onComplete?.invoke()
                    }
            } catch (_: Exception) {
                pending--
                if (pending <= 0) onComplete?.invoke()
            }
        }
    }

    /**
     * Restores active Firebase/SQLite session on startup without requiring re-authentication.
     */
    fun restoreCurrentSession(onComplete: (AppResult<User>) -> Unit) {
        val fbUser = try { auth.currentUser } catch (_: Exception) { null }
        if (fbUser != null) {
            val email = fbUser.email ?: ""
            fetchUserProfile(fbUser.uid, email) { user ->
                startRealtimeListeners()
                onComplete(AppResult.Success(user))
            }
        } else if (CommunityCareRepository.isAuthenticated && !CommunityCareRepository.currentUser.id.isBlank()) {
            onComplete(AppResult.Success(CommunityCareRepository.currentUser))
        } else {
            onComplete(AppResult.Error("No active session"))
        }
    }

    // -------------------------------------------------------------
    // Cloud Firestore Syncing
    // -------------------------------------------------------------

    fun saveUserProfile(user: User) {
        if (user.id.isBlank()) {
            Log.w(TAG, "Refusing to save user profile with blank id")
            return
        }
        try {
            val userMap = hashMapOf(
                "id" to user.id,
                "name" to user.name,
                "email" to user.email,
                "phone" to user.phone,
                "role" to user.role.name,
                "communityId" to (user.communityId ?: ""),
                "householdId" to (user.householdId ?: "")
            )
            firestore.collection("users").document(user.id)
                .set(userMap, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "User profile saved to Firestore: ${user.id}") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed saving user to Firestore: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "Firestore saveUserProfile exception", e)
        }
    }

    fun syncCommunityToFirestore(community: Community) {
        try {
            val map = hashMapOf(
                "id" to community.id,
                "name" to community.name,
                "description" to community.description,
                "location" to community.location,
                "joinCode" to community.joinCode,
                "createdById" to community.createdById
            )
            firestore.collection("communities").document(community.id)
                .set(map, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "Community ${community.name} (${community.joinCode}) synced to Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed syncing community: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "syncCommunityToFirestore exception", e)
        }
    }

    /**
     * Fetches a community from Firestore by its join code.
     * Caches it into CommunityCareRepository and SQLite.
     */
    fun fetchCommunityByJoinCode(joinCode: String, onResult: (Community?) -> Unit) {
        val clean = joinCode.trim().uppercase()
        if (clean.isBlank()) {
            onResult(null)
            return
        }
        try {
            firestore.collection("communities")
                .whereEqualTo("joinCode", clean)
                .get()
                .addOnSuccessListener { snapshot ->
                    if (!snapshot.isEmpty) {
                        val doc = snapshot.documents.first()
                        val comm = parseCommunityDoc(doc)
                        if (comm != null) {
                            CommunityCareRepository.addOrUpdateCommunity(comm)
                        }
                        onResult(comm)
                    } else {
                        // Fallback: fetch all communities to handle case insensitivity
                        firestore.collection("communities").get()
                            .addOnSuccessListener { allDocs ->
                                val matched = allDocs.documents.firstNotNullOfOrNull { doc ->
                                    val code = doc.getString("joinCode") ?: doc.getString("code") ?: ""
                                    if (code.trim().equals(clean, ignoreCase = true)) {
                                        parseCommunityDoc(doc)
                                    } else null
                                }
                                if (matched != null) {
                                    CommunityCareRepository.addOrUpdateCommunity(matched)
                                }
                                onResult(matched)
                            }
                            .addOnFailureListener {
                                onResult(null)
                            }
                    }
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "Failed to fetch community by join code: ${e.message}")
                    onResult(null)
                }
        } catch (e: Exception) {
            Log.e(TAG, "fetchCommunityByJoinCode exception", e)
            onResult(null)
        }
    }

    /**
     * Syncs all communities from Firestore into local repository and SQLite.
     */
    fun fetchAllCommunities(onComplete: (List<Community>) -> Unit = {}) {
        try {
            firestore.collection("communities").get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<Community>()
                    for (doc in snapshot.documents) {
                        parseCommunityDoc(doc)?.let {
                            list.add(it)
                            CommunityCareRepository.addOrUpdateCommunity(it)
                        }
                    }
                    Log.d(TAG, "Fetched ${list.size} communities from Firestore")
                    onComplete(list)
                }
                .addOnFailureListener { e ->
                    Log.w(TAG, "fetchAllCommunities failed: ${e.message}")
                    onComplete(emptyList())
                }
        } catch (e: Exception) {
            Log.e(TAG, "fetchAllCommunities exception", e)
            onComplete(emptyList())
        }
    }

    private fun parseCommunityDoc(doc: com.google.firebase.firestore.DocumentSnapshot): Community? {
        return try {
            Community(
                id = doc.getString("id") ?: doc.id,
                name = doc.getString("name") ?: "Community",
                description = doc.getString("description") ?: "Residential Community",
                location = doc.getString("location") ?: "",
                joinCode = doc.getString("joinCode") ?: doc.getString("code") ?: "",
                createdById = doc.getString("createdById") ?: "",
                createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Log.e(TAG, "parseCommunityDoc error", e)
            null
        }
    }

    private fun fetchUserProfile(userId: String, fallbackEmail: String, onFound: (User) -> Unit) {
        val safeUid = userId.ifBlank { "user_${java.util.UUID.randomUUID().toString().take(8)}" }

        fun applyLoadedUser(user: User) {
            CommunityCareRepository.setCurrentUserSession(user)
            val commId = user.communityId
            if (!commId.isNullOrBlank()) {
                fetchAllCommunities()
                fetchAllHouseholds(commId)
                fetchAllHouseholdMembers()
                fetchAllHouseholdInvites()
                fetchCommunityUsers(commId)
            }
            onFound(user)
        }

        fun resolveFallbackUser() {
            // Check Firestore by email first in case account was created offline under local id
            try {
                firestore.collection("users")
                    .whereEqualTo("email", fallbackEmail.trim())
                    .get()
                    .addOnSuccessListener { snap ->
                        val doc = snap.documents.firstOrNull()
                        if (doc != null) {
                            val loaded = parseUserDoc(doc)?.copy(id = safeUid)
                            if (loaded != null) {
                                saveUserProfile(loaded)
                                applyLoadedUser(loaded)
                                return@addOnSuccessListener
                            }
                        }
                        val local = CommunityCareRepository.users.find { it.email.equals(fallbackEmail, ignoreCase = true) }
                            ?: CommunityCareRepository.databaseHelper?.getUserByEmail(fallbackEmail)
                        val resolved = (local ?: User(
                            id = safeUid,
                            name = auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                                ?: fallbackEmail.substringBefore("@").ifBlank { "Resident" },
                            email = fallbackEmail.trim(),
                            phone = "",
                            role = UserRole.RESIDENT
                        )).copy(id = safeUid)
                        saveUserProfile(resolved)
                        applyLoadedUser(resolved)
                    }
                    .addOnFailureListener {
                        val local = CommunityCareRepository.users.find { it.email.equals(fallbackEmail, ignoreCase = true) }
                            ?: CommunityCareRepository.databaseHelper?.getUserByEmail(fallbackEmail)
                        val resolved = (local ?: User(
                            id = safeUid,
                            name = fallbackEmail.substringBefore("@").ifBlank { "Resident" },
                            email = fallbackEmail.trim(),
                            phone = "",
                            role = UserRole.RESIDENT
                        )).copy(id = safeUid)
                        applyLoadedUser(resolved)
                    }
            } catch (_: Exception) {
                val local = CommunityCareRepository.users.find { it.email.equals(fallbackEmail, ignoreCase = true) }
                val resolved = (local ?: User(
                    id = safeUid,
                    name = fallbackEmail.substringBefore("@").ifBlank { "Resident" },
                    email = fallbackEmail.trim(),
                    phone = "",
                    role = UserRole.RESIDENT
                )).copy(id = safeUid)
                applyLoadedUser(resolved)
            }
        }

        try {
            firestore.collection("users").document(safeUid).get()
                .addOnSuccessListener { doc ->
                    if (doc.exists()) {
                        val roleStr = doc.getString("role") ?: "RESIDENT"
                        val role = UserRole.fromString(roleStr)
                        val commId = doc.getString("communityId")?.takeIf { it.isNotBlank() }
                        val hhId = doc.getString("householdId")?.takeIf { it.isNotBlank() }
                        val user = User(
                            id = safeUid,
                            name = doc.getString("name")?.takeIf { it.isNotBlank() }
                                ?: fallbackEmail.substringBefore("@").ifBlank { "Community Member" },
                            email = doc.getString("email")?.takeIf { it.isNotBlank() } ?: fallbackEmail,
                            phone = doc.getString("phone") ?: "",
                            role = role,
                            communityId = commId,
                            householdId = hhId
                        )
                        applyLoadedUser(user)
                    } else {
                        resolveFallbackUser()
                    }
                }
                .addOnFailureListener {
                    resolveFallbackUser()
                }
        } catch (e: Exception) {
            resolveFallbackUser()
        }
    }

    fun syncTicketToFirestore(ticket: Ticket) {
        try {
            val commentsList = ticket.comments.map { c ->
                hashMapOf(
                    "id" to c.id,
                    "ticketId" to c.ticketId,
                    "authorName" to c.authorName,
                    "authorRole" to c.authorRole.name,
                    "message" to c.message,
                    "createdAt" to c.createdAt
                )
            }
            val map = hashMapOf(
                "id" to ticket.id,
                "title" to ticket.title,
                "description" to ticket.description,
                "category" to ticket.category.name,
                "priority" to ticket.priority.name,
                "imageUri" to (ticket.imageUri ?: ""),
                "reporter" to ticket.reporter,
                "reporterId" to ticket.reporterId,
                "createdAt" to ticket.createdAt,
                "status" to ticket.status.name,
                "assignedWorker" to (ticket.assignedWorker ?: ""),
                "workerPhone" to (ticket.workerPhone ?: ""),
                "targetDate" to (ticket.targetDate ?: ""),
                "comments" to commentsList
            )
            firestore.collection("tickets").document(ticket.id)
                .set(map, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "Ticket ${ticket.id} synced to Cloud Firestore with ${ticket.comments.size} comments") }
                .addOnFailureListener { e -> Log.w(TAG, "Ticket sync failed: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "syncTicketToFirestore exception", e)
        }
    }

    private fun parseComments(raw: Any?): List<TicketComment> {
        if (raw !is List<*>) return emptyList()
        val list = mutableListOf<TicketComment>()
        for (item in raw) {
            if (item is Map<*, *>) {
                val id = item["id"] as? String ?: java.util.UUID.randomUUID().toString()
                val ticketId = item["ticketId"] as? String ?: ""
                val authorName = item["authorName"] as? String ?: "Resident"
                val authorRoleStr = item["authorRole"] as? String
                val authorRole = UserRole.fromString(authorRoleStr)
                val message = item["message"] as? String ?: ""
                val createdAt = (item["createdAt"] as? Number)?.toLong()
                    ?: (item["timestamp"] as? Number)?.toLong()
                    ?: System.currentTimeMillis()
                list.add(
                    TicketComment(
                        id = id,
                        ticketId = ticketId,
                        authorName = authorName,
                        authorRole = authorRole,
                        message = message,
                        createdAt = createdAt
                    )
                )
            }
        }
        return list
    }

    fun syncAlertToFirestore(alert: CommunityAlert) {
        try {
            val map = hashMapOf(
                "id" to alert.id,
                "title" to alert.title,
                "message" to alert.message,
                "severity" to alert.severity.name,
                "dateTime" to (alert.dateTime ?: ""),
                "postedBy" to alert.postedBy,
                "createdAt" to alert.createdAt
            )
            firestore.collection("alerts").document(alert.id)
                .set(map, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "Alert ${alert.id} synced to Cloud Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Alert sync failed: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "syncAlertToFirestore exception", e)
        }
    }

    fun syncMeetingToFirestore(meeting: Meeting) {
        try {
            val map = hashMapOf(
                "id" to meeting.id,
                "title" to meeting.title,
                "place" to meeting.place,
                "date" to meeting.date,
                "time" to meeting.time,
                "agenda" to meeting.agenda,
                "attendeeIds" to meeting.attendeeIds,
                "createdBy" to meeting.createdBy,
                "createdAt" to meeting.createdAt
            )
            firestore.collection("meetings").document(meeting.id)
                .set(map, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "Meeting ${meeting.id} synced to Cloud Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Meeting sync failed: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "syncMeetingToFirestore exception", e)
        }
    }

    fun syncHouseholdToFirestore(household: Household) {
        try {
            val map = hashMapOf(
                "id" to household.id,
                "name" to household.name,
                "unitNumber" to household.unitNumber,
                "flatNumber" to household.unitNumber,
                "communityId" to household.communityId,
                "memberIds" to household.memberIds,
                "maxCapacity" to household.maxCapacity,
                "createdBy" to household.createdBy,
                "createdAt" to household.createdAt
            )
            firestore.collection("households").document(household.id)
                .set(map, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "Household ${household.name} synced to Cloud Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed syncing household: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "syncHouseholdToFirestore exception", e)
        }
    }

    fun deleteHouseholdFromFirestore(householdId: String) {
        try {
            firestore.collection("households").document(householdId).delete()
                .addOnSuccessListener { Log.d(TAG, "Deleted household $householdId from Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed deleting household: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "deleteHouseholdFromFirestore exception", e)
        }
    }

    fun syncHouseholdMemberToFirestore(member: HouseholdMember) {
        try {
            val map = hashMapOf(
                "id" to member.id,
                "householdId" to member.householdId,
                "userId" to member.userId,
                "role" to member.role.dbValue,
                "joinedAt" to member.joinedAt
            )
            firestore.collection("household_members").document(member.id)
                .set(map, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "HouseholdMember ${member.id} synced to Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed syncing household member: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "syncHouseholdMemberToFirestore exception", e)
        }
    }

    fun deleteHouseholdMemberFromFirestore(memberId: String) {
        try {
            firestore.collection("household_members").document(memberId).delete()
                .addOnSuccessListener { Log.d(TAG, "Deleted household member $memberId from Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed deleting household member: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "deleteHouseholdMemberFromFirestore exception", e)
        }
    }

    fun syncInviteToFirestore(invite: HouseholdInvite) {
        try {
            val map = hashMapOf(
                "id" to invite.id,
                "householdId" to invite.householdId,
                "householdName" to invite.householdName,
                "flatNumber" to invite.flatNumber,
                "invitedUserId" to invite.invitedUserId,
                "invitedEmail" to invite.invitedEmail,
                "invitedName" to invite.invitedName,
                "status" to invite.status.dbValue,
                "invitedBy" to invite.invitedBy,
                "invitedByName" to invite.invitedByName,
                "createdAt" to invite.createdAt
            )
            firestore.collection("household_invites").document(invite.id)
                .set(map, SetOptions.merge())
                .addOnSuccessListener { Log.d(TAG, "Invite ${invite.id} synced to Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed syncing invite: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "syncInviteToFirestore exception", e)
        }
    }

    fun deleteInviteFromFirestore(inviteId: String) {
        try {
            firestore.collection("household_invites").document(inviteId).delete()
                .addOnSuccessListener { Log.d(TAG, "Deleted invite $inviteId from Firestore") }
                .addOnFailureListener { e -> Log.w(TAG, "Failed deleting invite: ${e.message}") }
        } catch (e: Exception) {
            Log.e(TAG, "deleteInviteFromFirestore exception", e)
        }
    }

    fun fetchAllHouseholds(communityId: String? = null, onComplete: (List<Household>) -> Unit = {}) {
        try {
            val query = if (!communityId.isNullOrBlank()) {
                firestore.collection("households").whereEqualTo("communityId", communityId)
            } else {
                firestore.collection("households")
            }
            query.get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<Household>()
                    for (doc in snapshot.documents) {
                        parseHouseholdDoc(doc)?.let { hh ->
                            list.add(hh)
                            CommunityCareRepository.addOrUpdateHousehold(hh)
                        }
                    }
                    Log.d(TAG, "Fetched ${list.size} households from Firestore")
                    onComplete(list)
                }
                .addOnFailureListener { onComplete(emptyList()) }
        } catch (e: Exception) {
            onComplete(emptyList())
        }
    }

    private fun parseHouseholdDoc(doc: com.google.firebase.firestore.DocumentSnapshot): Household? {
        return try {
            @Suppress("UNCHECKED_CAST")
            val members = doc.get("memberIds") as? List<String> ?: emptyList()
            Household(
                id = doc.getString("id") ?: doc.id,
                name = doc.getString("name") ?: "Household",
                unitNumber = doc.getString("unitNumber") ?: doc.getString("flatNumber") ?: "",
                communityId = doc.getString("communityId") ?: "",
                memberIds = members,
                maxCapacity = doc.getLong("maxCapacity")?.toInt() ?: 6,
                createdBy = doc.getString("createdBy") ?: "",
                createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error parsing household doc", e)
            null
        }
    }

    fun fetchAllHouseholdMembers(onComplete: (List<HouseholdMember>) -> Unit = {}) {
        try {
            firestore.collection("household_members").get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<HouseholdMember>()
                    for (doc in snapshot.documents) {
                        parseHouseholdMemberDoc(doc)?.let { m ->
                            list.add(m)
                            CommunityCareRepository.addOrUpdateHouseholdMember(m)
                        }
                    }
                    onComplete(list)
                }
                .addOnFailureListener { onComplete(emptyList()) }
        } catch (e: Exception) {
            onComplete(emptyList())
        }
    }

    private fun parseHouseholdMemberDoc(doc: com.google.firebase.firestore.DocumentSnapshot): HouseholdMember? {
        return try {
            val userId = doc.getString("userId") ?: ""
            if (userId.isBlank()) return null
            HouseholdMember(
                id = doc.getString("id") ?: doc.id,
                householdId = doc.getString("householdId") ?: "",
                userId = userId,
                role = HouseholdRole.fromString(doc.getString("role")),
                joinedAt = doc.getLong("joinedAt") ?: System.currentTimeMillis()
            )
        } catch (e: Exception) {
            null
        }
    }

    fun fetchAllHouseholdInvites(onComplete: (List<HouseholdInvite>) -> Unit = {}) {
        try {
            firestore.collection("household_invites").get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<HouseholdInvite>()
                    for (doc in snapshot.documents) {
                        parseHouseholdInviteDoc(doc)?.let { inv ->
                            list.add(inv)
                            CommunityCareRepository.addOrUpdateHouseholdInvite(inv)
                        }
                    }
                    onComplete(list)
                }
                .addOnFailureListener { onComplete(emptyList()) }
        } catch (e: Exception) {
            onComplete(emptyList())
        }
    }

    private fun parseHouseholdInviteDoc(doc: com.google.firebase.firestore.DocumentSnapshot): HouseholdInvite? {
        return try {
            HouseholdInvite(
                id = doc.getString("id") ?: doc.id,
                householdId = doc.getString("householdId") ?: "",
                householdName = doc.getString("householdName") ?: "",
                flatNumber = doc.getString("flatNumber") ?: "",
                invitedUserId = doc.getString("invitedUserId") ?: "",
                invitedEmail = doc.getString("invitedEmail") ?: "",
                invitedName = doc.getString("invitedName") ?: "",
                status = InviteStatus.fromString(doc.getString("status")),
                invitedBy = doc.getString("invitedBy") ?: "",
                invitedByName = doc.getString("invitedByName") ?: "",
                createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
            )
        } catch (e: Exception) {
            null
        }
    }

    fun fetchCommunityUsers(communityId: String, onComplete: (List<User>) -> Unit = {}) {
        if (communityId.isBlank()) {
            onComplete(emptyList())
            return
        }
        try {
            firestore.collection("users")
                .whereEqualTo("communityId", communityId)
                .get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<User>()
                    for (doc in snapshot.documents) {
                        parseUserDoc(doc)?.let { u ->
                            list.add(u)
                            CommunityCareRepository.addOrUpdateUser(u)
                        }
                    }
                    Log.d(TAG, "Fetched ${list.size} community users from Firestore")
                    onComplete(list)
                }
                .addOnFailureListener { onComplete(emptyList()) }
        } catch (e: Exception) {
            onComplete(emptyList())
        }
    }

    private fun parseUserDoc(doc: com.google.firebase.firestore.DocumentSnapshot): User? {
        return try {
            val id = doc.getString("id") ?: doc.id
            val roleStr = doc.getString("role") ?: "RESIDENT"
            User(
                id = id,
                name = doc.getString("name") ?: "Community Member",
                email = doc.getString("email") ?: "",
                phone = doc.getString("phone") ?: "",
                role = UserRole.fromString(roleStr),
                password = "",
                communityId = doc.getString("communityId")?.takeIf { it.isNotBlank() },
                householdId = doc.getString("householdId")?.takeIf { it.isNotBlank() }
            )
        } catch (e: Exception) {
            null
        }
    }

    // -------------------------------------------------------------
    // Real-Time Firestore Snapshot Listeners & Cloud Fetchers
    // -------------------------------------------------------------

    fun startRealtimeListeners() {
        Log.d(TAG, "Starting Firestore real-time snapshot listeners...")
        listenForAlerts()
        listenForTickets()
        listenForMeetings()
        listenForHouseholds()
        listenForHouseholdMembers()
        listenForHouseholdInvites()
        val commId = CommunityCareRepository.currentUser.communityId
        if (!commId.isNullOrBlank()) {
            listenForCommunityUsers(commId)
        }
    }

    fun stopRealtimeListeners() {
        Log.d(TAG, "Stopping Firestore real-time snapshot listeners...")
        try {
            alertsListener?.remove()
            alertsListener = null
            ticketsListener?.remove()
            ticketsListener = null
            meetingsListener?.remove()
            meetingsListener = null
            householdsListener?.remove()
            householdsListener = null
            householdMembersListener?.remove()
            householdMembersListener = null
            householdInvitesListener?.remove()
            householdInvitesListener = null
            usersListener?.remove()
            usersListener = null
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping listeners", e)
        }
    }

    fun listenForHouseholds() {
        try {
            householdsListener?.remove()
            val commId = CommunityCareRepository.currentUser.communityId
            val query = if (!commId.isNullOrBlank()) {
                firestore.collection("households").whereEqualTo("communityId", commId)
            } else {
                firestore.collection("households")
            }
            householdsListener = query.addSnapshotListener { snapshot, error ->
                if (error != null) {
                    Log.w(TAG, "Listen for households failed: ${error.message}")
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    for (change in snapshot.documentChanges) {
                        if (change.type == DocumentChange.Type.REMOVED) {
                            val hhId = change.document.getString("id") ?: change.document.id
                            CommunityCareRepository.removeHouseholdById(hhId)
                        } else {
                            parseHouseholdDoc(change.document)?.let { CommunityCareRepository.addOrUpdateHousehold(it) }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "listenForHouseholds exception", e)
        }
    }

    fun listenForHouseholdMembers() {
        try {
            householdMembersListener?.remove()
            householdMembersListener = firestore.collection("household_members")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Listen for household members failed: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        for (change in snapshot.documentChanges) {
                            if (change.type == DocumentChange.Type.REMOVED) {
                                val userId = change.document.getString("userId") ?: ""
                                if (userId.isNotBlank()) {
                                    CommunityCareRepository.removeHouseholdMemberByUserId(userId)
                                }
                            } else {
                                parseHouseholdMemberDoc(change.document)?.let { CommunityCareRepository.addOrUpdateHouseholdMember(it) }
                            }
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenForHouseholdMembers exception", e)
        }
    }

    fun listenForHouseholdInvites() {
        try {
            householdInvitesListener?.remove()
            householdInvitesListener = firestore.collection("household_invites")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Listen for household invites failed: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        for (change in snapshot.documentChanges) {
                            if (change.type == DocumentChange.Type.REMOVED) {
                                val invId = change.document.getString("id") ?: change.document.id
                                CommunityCareRepository.removeHouseholdInviteById(invId)
                            } else {
                                parseHouseholdInviteDoc(change.document)?.let { CommunityCareRepository.addOrUpdateHouseholdInvite(it) }
                            }
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenForHouseholdInvites exception", e)
        }
    }

    fun listenForCommunityUsers(communityId: String) {
        if (communityId.isBlank()) return
        try {
            usersListener?.remove()
            usersListener = firestore.collection("users")
                .whereEqualTo("communityId", communityId)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Listen for community users failed: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        for (doc in snapshot.documents) {
                            parseUserDoc(doc)?.let { CommunityCareRepository.addOrUpdateUser(it) }
                        }
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenForCommunityUsers exception", e)
        }
    }

    fun listenForAlerts() {
        try {
            alertsListener?.remove()
            alertsListener = firestore.collection("alerts")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Listen for alerts failed: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        for (doc in snapshot.documents) {
                            try {
                                val id = doc.getString("id") ?: doc.id
                                val title = doc.getString("title") ?: ""
                                val message = doc.getString("message") ?: ""
                                val sevStr = doc.getString("severity") ?: "INFO"
                                val severity = try { AlertSeverity.valueOf(sevStr) } catch (_: Exception) { AlertSeverity.INFO }
                                val dateTime = doc.getString("dateTime")?.takeIf { it.isNotBlank() }
                                val postedBy = doc.getString("postedBy") ?: "Incharge"
                                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                                val alert = CommunityAlert(
                                    id = id,
                                    title = title,
                                    message = message,
                                    severity = severity,
                                    dateTime = dateTime,
                                    postedBy = postedBy,
                                    createdAt = createdAt
                                )
                                CommunityCareRepository.addOrUpdateAlert(alert)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error parsing alert document", e)
                            }
                        }
                        Log.d(TAG, "Realtime alerts synced from Firestore: ${snapshot.size()} items")
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenForAlerts exception", e)
        }
    }

    fun listenForTickets() {
        try {
            ticketsListener?.remove()
            ticketsListener = firestore.collection("tickets")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Listen for tickets failed: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        for (doc in snapshot.documents) {
                            try {
                                val id = doc.getString("id") ?: doc.id
                                val title = doc.getString("title") ?: ""
                                val description = doc.getString("description") ?: ""
                                val catStr = doc.getString("category") ?: "Other"
                                val category = TicketCategory.entries.find { it.name.equals(catStr, ignoreCase = true) } ?: TicketCategory.Other
                                val prioStr = doc.getString("priority") ?: "Medium"
                                val priority = TicketPriority.entries.find { it.name.equals(prioStr, ignoreCase = true) } ?: TicketPriority.Medium
                                val statusStr = doc.getString("status") ?: "OPEN"
                                val status = TicketStatus.entries.find { it.name.equals(statusStr, ignoreCase = true) } ?: TicketStatus.OPEN
                                val reporter = doc.getString("reporter") ?: "Resident"
                                val reporterId = doc.getString("reporterId") ?: ""
                                val assignedWorker = doc.getString("assignedWorker")?.takeIf { it.isNotBlank() }
                                val workerPhone = doc.getString("workerPhone")?.takeIf { it.isNotBlank() }
                                val targetDate = doc.getString("targetDate")?.takeIf { it.isNotBlank() }
                                val imageUri = doc.getString("imageUri")?.takeIf { it.isNotBlank() }
                                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                                val comments = parseComments(doc.get("comments"))

                                val ticket = Ticket(
                                    id = id,
                                    title = title,
                                    description = description,
                                    category = category,
                                    priority = priority,
                                    status = status,
                                    reporter = reporter,
                                    reporterId = reporterId,
                                    assignedWorker = assignedWorker,
                                    workerPhone = workerPhone,
                                    targetDate = targetDate,
                                    imageUri = imageUri,
                                    createdAt = createdAt,
                                    comments = comments
                                )
                                CommunityCareRepository.addOrUpdateTicket(ticket)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error parsing ticket document", e)
                            }
                        }
                        Log.d(TAG, "Realtime tickets synced from Firestore: ${snapshot.size()} items")
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenForTickets exception", e)
        }
    }

    fun listenForMeetings() {
        try {
            meetingsListener?.remove()
            meetingsListener = firestore.collection("meetings")
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Listen for meetings failed: ${error.message}")
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        for (doc in snapshot.documents) {
                            try {
                                val id = doc.getString("id") ?: doc.id
                                val title = doc.getString("title") ?: ""
                                val place = doc.getString("place") ?: ""
                                val date = doc.getString("date") ?: ""
                                val time = doc.getString("time") ?: ""
                                val agenda = doc.getString("agenda") ?: ""
                                @Suppress("UNCHECKED_CAST")
                                val attendeeIds = doc.get("attendeeIds") as? List<String> ?: emptyList()
                                val createdBy = doc.getString("createdBy") ?: "Incharge"
                                val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()

                                val meeting = Meeting(
                                    id = id,
                                    title = title,
                                    place = place,
                                    date = date,
                                    time = time,
                                    agenda = agenda,
                                    attendeeIds = attendeeIds,
                                    createdBy = createdBy,
                                    createdAt = createdAt
                                )
                                CommunityCareRepository.addOrUpdateMeeting(meeting)
                            } catch (e: Exception) {
                                Log.e(TAG, "Error parsing meeting document", e)
                            }
                        }
                        Log.d(TAG, "Realtime meetings synced from Firestore: ${snapshot.size()} items")
                    }
                }
        } catch (e: Exception) {
            Log.e(TAG, "listenForMeetings exception", e)
        }
    }

    fun fetchAllAlerts(onComplete: (List<CommunityAlert>) -> Unit = {}) {
        try {
            firestore.collection("alerts").get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<CommunityAlert>()
                    for (doc in snapshot.documents) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val title = doc.getString("title") ?: ""
                            val message = doc.getString("message") ?: ""
                            val sevStr = doc.getString("severity") ?: "INFO"
                            val severity = try { AlertSeverity.valueOf(sevStr) } catch (_: Exception) { AlertSeverity.INFO }
                            val dateTime = doc.getString("dateTime")?.takeIf { it.isNotBlank() }
                            val postedBy = doc.getString("postedBy") ?: "Incharge"
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                            val alert = CommunityAlert(
                                id = id,
                                title = title,
                                message = message,
                                severity = severity,
                                dateTime = dateTime,
                                postedBy = postedBy,
                                createdAt = createdAt
                            )
                            list.add(alert)
                            CommunityCareRepository.addOrUpdateAlert(alert)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing alert doc", e)
                        }
                    }
                    onComplete(list)
                }
                .addOnFailureListener { onComplete(emptyList()) }
        } catch (e: Exception) {
            onComplete(emptyList())
        }
    }

    fun fetchAllTickets(onComplete: (List<Ticket>) -> Unit = {}) {
        try {
            firestore.collection("tickets").get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<Ticket>()
                    for (doc in snapshot.documents) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val title = doc.getString("title") ?: ""
                            val description = doc.getString("description") ?: ""
                            val catStr = doc.getString("category") ?: "Other"
                            val category = TicketCategory.entries.find { it.name.equals(catStr, ignoreCase = true) } ?: TicketCategory.Other
                            val prioStr = doc.getString("priority") ?: "Medium"
                            val priority = TicketPriority.entries.find { it.name.equals(prioStr, ignoreCase = true) } ?: TicketPriority.Medium
                            val statusStr = doc.getString("status") ?: "OPEN"
                            val status = TicketStatus.entries.find { it.name.equals(statusStr, ignoreCase = true) } ?: TicketStatus.OPEN
                            val reporter = doc.getString("reporter") ?: "Resident"
                            val reporterId = doc.getString("reporterId") ?: ""
                            val assignedWorker = doc.getString("assignedWorker")?.takeIf { it.isNotBlank() }
                            val workerPhone = doc.getString("workerPhone")?.takeIf { it.isNotBlank() }
                            val targetDate = doc.getString("targetDate")?.takeIf { it.isNotBlank() }
                            val imageUri = doc.getString("imageUri")?.takeIf { it.isNotBlank() }
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                            val comments = parseComments(doc.get("comments"))

                            val ticket = Ticket(
                                id = id,
                                title = title,
                                description = description,
                                category = category,
                                priority = priority,
                                status = status,
                                reporter = reporter,
                                reporterId = reporterId,
                                assignedWorker = assignedWorker,
                                workerPhone = workerPhone,
                                targetDate = targetDate,
                                imageUri = imageUri,
                                createdAt = createdAt,
                                comments = comments
                            )
                            list.add(ticket)
                            CommunityCareRepository.addOrUpdateTicket(ticket)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing ticket doc in fetchAllTickets", e)
                        }
                    }
                    onComplete(list)
                }
                .addOnFailureListener { onComplete(emptyList()) }
        } catch (e: Exception) {
            onComplete(emptyList())
        }
    }

    fun fetchAllMeetings(onComplete: (List<Meeting>) -> Unit = {}) {
        try {
            firestore.collection("meetings").get()
                .addOnSuccessListener { snapshot ->
                    val list = mutableListOf<Meeting>()
                    for (doc in snapshot.documents) {
                        try {
                            val id = doc.getString("id") ?: doc.id
                            val title = doc.getString("title") ?: ""
                            val place = doc.getString("place") ?: ""
                            val date = doc.getString("date") ?: ""
                            val time = doc.getString("time") ?: ""
                            val agenda = doc.getString("agenda") ?: ""
                            val createdBy = doc.getString("createdBy") ?: "Incharge"
                            val createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                            @Suppress("UNCHECKED_CAST")
                            val attIds = (doc.get("attendeeIds") as? List<String>) ?: emptyList()

                            val meeting = Meeting(
                                id = id,
                                title = title,
                                place = place,
                                date = date,
                                time = time,
                                agenda = agenda,
                                attendeeIds = attIds,
                                createdBy = createdBy,
                                createdAt = createdAt
                            )
                            list.add(meeting)
                            CommunityCareRepository.addOrUpdateMeeting(meeting)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error parsing meeting doc in fetchAllMeetings", e)
                        }
                    }
                    onComplete(list)
                }
                .addOnFailureListener { onComplete(emptyList()) }
        } catch (e: Exception) {
            onComplete(emptyList())
        }
    }
}


package com.example.communitycare.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.util.Log
import com.example.communitycare.model.*
import org.json.JSONArray
import org.json.JSONObject

/**
 * Native Android SQLite Database Helper for CommunityCare.
 * Provides complete local persistence across app restarts with zero external 3rd-party dependencies.
 */
class CommunityCareDbHelper(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {

    companion object {
        private const val TAG = "CommunityCareDb"
        const val DATABASE_NAME = "community_care.db"
        const val DATABASE_VERSION = 7

        // Table Names
        const val TABLE_USERS = "users"
        const val TABLE_COMMUNITIES = "communities"
        const val TABLE_HOUSEHOLDS = "households"
        const val TABLE_HOUSEHOLD_MEMBERS = "household_members"
        const val TABLE_HOUSEHOLD_INVITES = "household_invites"
        const val TABLE_HOUSEHOLD_META = "household_meta"
        const val TABLE_TICKETS = "tickets"
        const val TABLE_ALERTS = "alerts"
        const val TABLE_MEETINGS = "meetings"
        const val TABLE_TOPICS = "topics"

        @Volatile
        private var instance: CommunityCareDbHelper? = null

        fun getInstance(context: Context): CommunityCareDbHelper {
            return instance ?: synchronized(this) {
                instance ?: CommunityCareDbHelper(context.applicationContext).also { instance = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        Log.d(TAG, "Creating SQLite tables for CommunityCare database v$DATABASE_VERSION...")

        // 1. Users table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_USERS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                email TEXT UNIQUE NOT NULL,
                phone TEXT NOT NULL,
                role TEXT NOT NULL,
                password TEXT NOT NULL,
                community_id TEXT,
                household_id TEXT
            )
            """.trimIndent()
        )

        // 2. Communities table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_COMMUNITIES (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                description TEXT NOT NULL,
                location TEXT NOT NULL,
                join_code TEXT UNIQUE NOT NULL,
                created_by_id TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // 3. Households / Rooms table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HOUSEHOLDS (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                unit_number TEXT NOT NULL,
                community_id TEXT NOT NULL,
                member_ids TEXT NOT NULL,
                max_capacity INTEGER DEFAULT 6
            )
            """.trimIndent()
        )

        // 4. Tickets table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_TICKETS (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                description TEXT NOT NULL,
                category TEXT NOT NULL,
                priority TEXT NOT NULL,
                image_uri TEXT,
                reporter TEXT NOT NULL,
                reporter_id TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                status TEXT NOT NULL,
                assigned_worker TEXT,
                worker_phone TEXT,
                target_date TEXT,
                target_date_millis INTEGER,
                history_json TEXT,
                comments_json TEXT
            )
            """.trimIndent()
        )

        // 5. Alerts table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_ALERTS (
                id TEXT PRIMARY KEY,
                community_id TEXT NOT NULL,
                title TEXT NOT NULL,
                message TEXT NOT NULL,
                severity TEXT NOT NULL,
                date_time TEXT,
                posted_by TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // 6. Meetings table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_MEETINGS (
                id TEXT PRIMARY KEY,
                community_id TEXT NOT NULL,
                title TEXT NOT NULL,
                place TEXT NOT NULL,
                date TEXT NOT NULL,
                time TEXT NOT NULL,
                agenda TEXT NOT NULL,
                attendee_ids TEXT NOT NULL,
                created_by TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // 7. Topics table
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_TOPICS (
                id TEXT PRIMARY KEY,
                community_id TEXT NOT NULL,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                author_id TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                comments_json TEXT
            )
            """.trimIndent()
        )

        // 8-10. Household members, invites, and metadata (additive migration v4)
        createHouseholdFeatureTables(db)

        Log.d(TAG, "All SQLite tables successfully created.")
    }

    /**
     * Additive schema creation/migration for household_members, household_invites, and household_meta.
     * Does not alter or drop existing tables or columns.
     */
    private fun createHouseholdFeatureTables(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HOUSEHOLD_MEMBERS (
                id TEXT PRIMARY KEY,
                household_id TEXT NOT NULL,
                user_id TEXT UNIQUE NOT NULL,
                role TEXT NOT NULL,
                joined_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HOUSEHOLD_INVITES (
                id TEXT PRIMARY KEY,
                household_id TEXT NOT NULL,
                invited_user_id TEXT NOT NULL,
                invited_email TEXT NOT NULL,
                invited_name TEXT NOT NULL,
                status TEXT NOT NULL,
                invited_by TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HOUSEHOLD_META (
                household_id TEXT PRIMARY KEY,
                created_by TEXT NOT NULL,
                created_at INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // Enforce unique flat/unit number within a community where compatible
        try {
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_households_community_unit ON $TABLE_HOUSEHOLDS(community_id, unit_number COLLATE NOCASE)"
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not create unique index on households(community_id, unit_number): ${e.message}")
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        Log.d(TAG, "Resetting SQLite database from v$oldVersion to v$newVersion for a fresh start...")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_USERS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_COMMUNITIES")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_HOUSEHOLDS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_HOUSEHOLD_MEMBERS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_HOUSEHOLD_INVITES")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_HOUSEHOLD_META")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TICKETS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_ALERTS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_MEETINGS")
        db.execSQL("DROP TABLE IF EXISTS $TABLE_TOPICS")
        onCreate(db)
    }

    // ==========================================
    // USER CRUD
    // ==========================================

    fun insertOrUpdateUser(user: User) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", user.id)
            put("name", user.name)
            put("email", user.email.trim().lowercase())
            put("phone", user.phone)
            put("role", user.role.name)
            put("password", user.password)
            put("community_id", user.communityId)
            put("household_id", user.householdId)
        }
        db.insertWithOnConflict(TABLE_USERS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getUserByEmail(email: String): User? {
        val db = readableDatabase
        val cursor = db.query(
            TABLE_USERS,
            null,
            "LOWER(email) = ?",
            arrayOf(email.trim().lowercase()),
            null, null, null
        )
        return cursor.use {
            if (it.moveToFirst()) parseUser(it) else null
        }
    }

    fun getAllUsers(): List<User> {
        val list = mutableListOf<User>()
        val db = readableDatabase
        val cursor = db.query(TABLE_USERS, null, null, null, null, null, null)
        cursor.use {
            while (it.moveToNext()) {
                list.add(parseUser(it))
            }
        }
        return list
    }

    private fun parseUser(cursor: Cursor): User {
        val roleStr = cursor.getString(cursor.getColumnIndexOrThrow("role"))
        val role = UserRole.fromString(roleStr)
        return User(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
            email = cursor.getString(cursor.getColumnIndexOrThrow("email")),
            phone = cursor.getString(cursor.getColumnIndexOrThrow("phone")),
            role = role,
            password = cursor.getString(cursor.getColumnIndexOrThrow("password")),
            communityId = cursor.getString(cursor.getColumnIndexOrThrow("community_id")),
            householdId = cursor.getString(cursor.getColumnIndexOrThrow("household_id"))
        )
    }

    // ==========================================
    // COMMUNITY CRUD
    // ==========================================

    fun insertOrUpdateCommunity(community: Community) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", community.id)
            put("name", community.name)
            put("description", community.description)
            put("location", community.location)
            put("join_code", community.joinCode.uppercase())
            put("created_by_id", community.createdById)
            put("created_at", community.createdAt)
        }
        db.insertWithOnConflict(TABLE_COMMUNITIES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getCommunityById(id: String): Community? {
        val db = readableDatabase
        val cursor = db.query(TABLE_COMMUNITIES, null, "id = ?", arrayOf(id), null, null, null)
        return cursor.use { if (it.moveToFirst()) parseCommunity(it) else null }
    }

    fun getCommunityByJoinCode(code: String): Community? {
        val db = readableDatabase
        val cursor = db.query(
            TABLE_COMMUNITIES,
            null,
            "UPPER(join_code) = ?",
            arrayOf(code.trim().uppercase()),
            null, null, null
        )
        return cursor.use { if (it.moveToFirst()) parseCommunity(it) else null }
    }

    fun getAllCommunities(): List<Community> {
        val list = mutableListOf<Community>()
        val db = readableDatabase
        val cursor = db.query(TABLE_COMMUNITIES, null, null, null, null, null, "created_at DESC")
        cursor.use {
            while (it.moveToNext()) {
                list.add(parseCommunity(it))
            }
        }
        return list
    }

    private fun parseCommunity(cursor: Cursor): Community {
        return Community(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
            description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
            location = cursor.getString(cursor.getColumnIndexOrThrow("location")),
            joinCode = cursor.getString(cursor.getColumnIndexOrThrow("join_code")),
            createdById = cursor.getString(cursor.getColumnIndexOrThrow("created_by_id")),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at"))
        )
    }

    // ==========================================
    // HOUSEHOLD / ROOM CRUD
    // ==========================================

    fun insertOrUpdateHousehold(household: Household) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", household.id)
            put("name", household.name)
            put("unit_number", household.unitNumber)
            put("community_id", household.communityId)
            put("member_ids", household.memberIds.joinToString(","))
            put("max_capacity", household.maxCapacity)
        }
        db.insertWithOnConflict(TABLE_HOUSEHOLDS, null, values, SQLiteDatabase.CONFLICT_REPLACE)

        val metaValues = ContentValues().apply {
            put("household_id", household.id)
            put("created_by", household.createdBy)
            put("created_at", household.createdAt)
        }
        db.insertWithOnConflict(TABLE_HOUSEHOLD_META, null, metaValues, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteHousehold(householdId: String) {
        val db = writableDatabase
        db.delete(TABLE_HOUSEHOLDS, "id = ?", arrayOf(householdId))
        db.delete(TABLE_HOUSEHOLD_META, "household_id = ?", arrayOf(householdId))
    }

    fun getAllHouseholds(): List<Household> {
        val list = mutableListOf<Household>()
        val db = readableDatabase
        val metaMap = mutableMapOf<String, Pair<String, Long>>()
        try {
            db.query(TABLE_HOUSEHOLD_META, null, null, null, null, null, null).use { mc ->
                while (mc.moveToNext()) {
                    val hId = mc.getString(mc.getColumnIndexOrThrow("household_id"))
                    val createdBy = mc.getString(mc.getColumnIndexOrThrow("created_by"))
                    val createdAt = mc.getLong(mc.getColumnIndexOrThrow("created_at"))
                    metaMap[hId] = createdBy to createdAt
                }
            }
        } catch (_: Exception) {}

        val cursor = db.query(TABLE_HOUSEHOLDS, null, null, null, null, null, "unit_number ASC")
        cursor.use {
            while (it.moveToNext()) {
                val base = parseHousehold(it)
                val meta = metaMap[base.id]
                list.add(
                    if (meta != null) base.copy(createdBy = meta.first, createdAt = meta.second)
                    else base
                )
            }
        }
        return list
    }

    private fun parseHousehold(cursor: Cursor): Household {
        val membersCsv = cursor.getString(cursor.getColumnIndexOrThrow("member_ids")) ?: ""
        val membersList = if (membersCsv.isBlank()) emptyList() else membersCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return Household(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            name = cursor.getString(cursor.getColumnIndexOrThrow("name")),
            unitNumber = cursor.getString(cursor.getColumnIndexOrThrow("unit_number")),
            communityId = cursor.getString(cursor.getColumnIndexOrThrow("community_id")),
            memberIds = membersList,
            maxCapacity = cursor.getInt(cursor.getColumnIndexOrThrow("max_capacity"))
        )
    }

    // ==========================================
    // HOUSEHOLD MEMBERS & INVITES CRUD
    // ==========================================

    fun insertOrUpdateHouseholdMember(member: HouseholdMember) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", member.id)
            put("household_id", member.householdId)
            put("user_id", member.userId)
            put("role", member.role.dbValue)
            put("joined_at", member.joinedAt)
        }
        db.insertWithOnConflict(TABLE_HOUSEHOLD_MEMBERS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteHouseholdMemberByUserId(userId: String) {
        val db = writableDatabase
        db.delete(TABLE_HOUSEHOLD_MEMBERS, "user_id = ?", arrayOf(userId))
    }

    fun deleteHouseholdMembersByHouseholdId(householdId: String) {
        val db = writableDatabase
        db.delete(TABLE_HOUSEHOLD_MEMBERS, "household_id = ?", arrayOf(householdId))
    }

    fun getAllHouseholdMembers(): List<HouseholdMember> {
        val list = mutableListOf<HouseholdMember>()
        val db = readableDatabase
        try {
            val cursor = db.query(TABLE_HOUSEHOLD_MEMBERS, null, null, null, null, null, "joined_at ASC")
            cursor.use {
                while (it.moveToNext()) {
                    list.add(
                        HouseholdMember(
                            id = it.getString(it.getColumnIndexOrThrow("id")),
                            householdId = it.getString(it.getColumnIndexOrThrow("household_id")),
                            userId = it.getString(it.getColumnIndexOrThrow("user_id")),
                            role = HouseholdRole.fromString(it.getString(it.getColumnIndexOrThrow("role"))),
                            joinedAt = it.getLong(it.getColumnIndexOrThrow("joined_at"))
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getAllHouseholdMembers error: ${e.message}")
        }
        return list
    }

    fun insertOrUpdateHouseholdInvite(invite: HouseholdInvite) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", invite.id)
            put("household_id", invite.householdId)
            put("invited_user_id", invite.invitedUserId)
            put("invited_email", invite.invitedEmail.trim().lowercase())
            put("invited_name", invite.invitedName)
            put("status", invite.status.dbValue)
            put("invited_by", invite.invitedBy)
            put("created_at", invite.createdAt)
        }
        db.insertWithOnConflict(TABLE_HOUSEHOLD_INVITES, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteHouseholdInvite(inviteId: String) {
        val db = writableDatabase
        db.delete(TABLE_HOUSEHOLD_INVITES, "id = ?", arrayOf(inviteId))
    }

    fun getAllHouseholdInvites(): List<HouseholdInvite> {
        val list = mutableListOf<HouseholdInvite>()
        val db = readableDatabase
        try {
            val cursor = db.query(TABLE_HOUSEHOLD_INVITES, null, null, null, null, null, "created_at DESC")
            cursor.use {
                while (it.moveToNext()) {
                    list.add(
                        HouseholdInvite(
                            id = it.getString(it.getColumnIndexOrThrow("id")),
                            householdId = it.getString(it.getColumnIndexOrThrow("household_id")),
                            invitedUserId = it.getString(it.getColumnIndexOrThrow("invited_user_id")),
                            invitedEmail = it.getString(it.getColumnIndexOrThrow("invited_email")),
                            invitedName = it.getString(it.getColumnIndexOrThrow("invited_name")),
                            status = InviteStatus.fromString(it.getString(it.getColumnIndexOrThrow("status"))),
                            invitedBy = it.getString(it.getColumnIndexOrThrow("invited_by")),
                            createdAt = it.getLong(it.getColumnIndexOrThrow("created_at"))
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "getAllHouseholdInvites error: ${e.message}")
        }
        return list
    }

    // ==========================================
    // TICKET CRUD
    // ==========================================

    fun insertOrUpdateTicket(ticket: Ticket) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", ticket.id)
            put("title", ticket.title)
            put("description", ticket.description)
            put("category", ticket.category.name)
            put("priority", ticket.priority.name)
            put("image_uri", ticket.imageUri)
            put("reporter", ticket.reporter)
            put("reporter_id", ticket.reporterId)
            put("created_at", ticket.createdAt)
            put("status", ticket.status.name)
            put("assigned_worker", ticket.assignedWorker)
            put("worker_phone", ticket.workerPhone)
            put("target_date", ticket.targetDate)
            put("target_date_millis", ticket.targetDateMillis)
            put("history_json", encodeHistory(ticket.history))
            put("comments_json", encodeComments(ticket.comments))
        }
        db.insertWithOnConflict(TABLE_TICKETS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllTickets(): List<Ticket> {
        val list = mutableListOf<Ticket>()
        val db = readableDatabase
        val cursor = db.query(TABLE_TICKETS, null, null, null, null, null, "created_at DESC")
        cursor.use {
            while (it.moveToNext()) {
                list.add(parseTicket(it))
            }
        }
        return list
    }

    fun deleteTicket(ticketId: String) {
        val db = writableDatabase
        db.delete(TABLE_TICKETS, "id = ?", arrayOf(ticketId))
    }

    private fun parseTicket(cursor: Cursor): Ticket {
        val categoryStr = cursor.getString(cursor.getColumnIndexOrThrow("category"))
        val priorityStr = cursor.getString(cursor.getColumnIndexOrThrow("priority"))
        val statusStr = cursor.getString(cursor.getColumnIndexOrThrow("status"))

        val category = try { TicketCategory.valueOf(categoryStr) } catch (_: Exception) { TicketCategory.Other }
        val priority = try { TicketPriority.valueOf(priorityStr) } catch (_: Exception) { TicketPriority.Medium }
        val status = TicketStatus.fromString(statusStr)

        val historyJson = cursor.getString(cursor.getColumnIndexOrThrow("history_json"))
        val commentsJson = cursor.getString(cursor.getColumnIndexOrThrow("comments_json"))

        return Ticket(
            id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
            title = cursor.getString(cursor.getColumnIndexOrThrow("title")),
            description = cursor.getString(cursor.getColumnIndexOrThrow("description")),
            category = category,
            priority = priority,
            imageUri = cursor.getString(cursor.getColumnIndexOrThrow("image_uri")),
            reporter = cursor.getString(cursor.getColumnIndexOrThrow("reporter")),
            reporterId = cursor.getString(cursor.getColumnIndexOrThrow("reporter_id")),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow("created_at")),
            status = status,
            assignedWorker = cursor.getString(cursor.getColumnIndexOrThrow("assigned_worker")),
            workerPhone = cursor.getString(cursor.getColumnIndexOrThrow("worker_phone")),
            targetDate = cursor.getString(cursor.getColumnIndexOrThrow("target_date")),
            targetDateMillis = if (cursor.isNull(cursor.getColumnIndexOrThrow("target_date_millis"))) null else cursor.getLong(cursor.getColumnIndexOrThrow("target_date_millis")),
            history = decodeHistory(historyJson),
            comments = decodeComments(commentsJson)
        )
    }

    // ==========================================
    // ALERT CRUD
    // ==========================================

    fun insertOrUpdateAlert(alert: CommunityAlert) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", alert.id)
            put("community_id", "default")
            put("title", alert.title)
            put("message", alert.message)
            put("severity", alert.severity.name)
            put("date_time", alert.dateTime)
            put("posted_by", alert.postedBy)
            put("created_at", alert.createdAt)
        }
        db.insertWithOnConflict(TABLE_ALERTS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllAlerts(): List<CommunityAlert> {
        val list = mutableListOf<CommunityAlert>()
        val db = readableDatabase
        val cursor = db.query(TABLE_ALERTS, null, null, null, null, null, "created_at DESC")
        cursor.use {
            while (it.moveToNext()) {
                val sevStr = it.getString(it.getColumnIndexOrThrow("severity"))
                val severity = try { AlertSeverity.valueOf(sevStr) } catch (_: Exception) { AlertSeverity.INFO }
                list.add(
                    CommunityAlert(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        title = it.getString(it.getColumnIndexOrThrow("title")),
                        message = it.getString(it.getColumnIndexOrThrow("message")),
                        severity = severity,
                        dateTime = it.getString(it.getColumnIndexOrThrow("date_time")),
                        postedBy = it.getString(it.getColumnIndexOrThrow("posted_by")),
                        createdAt = it.getLong(it.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        return list
    }

    // ==========================================
    // MEETING CRUD
    // ==========================================

    fun insertOrUpdateMeeting(meeting: Meeting) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", meeting.id)
            put("community_id", "default")
            put("title", meeting.title)
            put("place", meeting.place)
            put("date", meeting.date)
            put("time", meeting.time)
            put("agenda", meeting.agenda)
            put("attendee_ids", meeting.attendeeIds.joinToString(","))
            put("created_by", meeting.createdBy)
            put("created_at", meeting.createdAt)
        }
        db.insertWithOnConflict(TABLE_MEETINGS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllMeetings(): List<Meeting> {
        val list = mutableListOf<Meeting>()
        val db = readableDatabase
        val cursor = db.query(TABLE_MEETINGS, null, null, null, null, null, "created_at DESC")
        cursor.use {
            while (it.moveToNext()) {
                val attCsv = it.getString(it.getColumnIndexOrThrow("attendee_ids")) ?: ""
                val attList = if (attCsv.isBlank()) emptyList() else attCsv.split(",").map { s -> s.trim() }.filter { s -> s.isNotEmpty() }
                list.add(
                    Meeting(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        title = it.getString(it.getColumnIndexOrThrow("title")),
                        place = it.getString(it.getColumnIndexOrThrow("place")),
                        date = it.getString(it.getColumnIndexOrThrow("date")),
                        time = it.getString(it.getColumnIndexOrThrow("time")),
                        agenda = it.getString(it.getColumnIndexOrThrow("agenda")),
                        attendeeIds = attList,
                        createdBy = it.getString(it.getColumnIndexOrThrow("created_by")),
                        createdAt = it.getLong(it.getColumnIndexOrThrow("created_at"))
                    )
                )
            }
        }
        return list
    }

    // ==========================================
    // TOPIC CRUD
    // ==========================================

    fun insertOrUpdateTopic(topic: Topic) {
        val db = writableDatabase
        val values = ContentValues().apply {
            put("id", topic.id)
            put("community_id", "default")
            put("title", topic.title)
            put("author", topic.author)
            put("author_id", topic.author)
            put("created_at", topic.createdAt)
            put("comments_json", encodeTopicComments(topic.comments))
        }
        db.insertWithOnConflict(TABLE_TOPICS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getAllTopics(): List<Topic> {
        val list = mutableListOf<Topic>()
        val db = readableDatabase
        val cursor = db.query(TABLE_TOPICS, null, null, null, null, null, "created_at DESC")
        cursor.use {
            while (it.moveToNext()) {
                val cJson = it.getString(it.getColumnIndexOrThrow("comments_json"))
                list.add(
                    Topic(
                        id = it.getString(it.getColumnIndexOrThrow("id")),
                        title = it.getString(it.getColumnIndexOrThrow("title")),
                        author = it.getString(it.getColumnIndexOrThrow("author")),
                        createdAt = it.getLong(it.getColumnIndexOrThrow("created_at")),
                        comments = decodeTopicComments(cJson)
                    )
                )
            }
        }
        return list
    }

    // ==========================================
    // RESET / CLEAN DATABASE
    // ==========================================

    fun clearAllData() {
        val db = writableDatabase
        db.delete(TABLE_USERS, null, null)
        db.delete(TABLE_COMMUNITIES, null, null)
        db.delete(TABLE_HOUSEHOLDS, null, null)
        db.delete(TABLE_HOUSEHOLD_MEMBERS, null, null)
        db.delete(TABLE_HOUSEHOLD_INVITES, null, null)
        db.delete(TABLE_HOUSEHOLD_META, null, null)
        db.delete(TABLE_TICKETS, null, null)
        db.delete(TABLE_ALERTS, null, null)
        db.delete(TABLE_MEETINGS, null, null)
        db.delete(TABLE_TOPICS, null, null)
        Log.d(TAG, "All tables wiped clean in SQLite.")
    }

    // ==========================================
    // JSON ENCODING / DECODING HELPERS
    // ==========================================

    private fun encodeHistory(history: List<TicketHistoryEntry>): String {
        val arr = JSONArray()
        for (h in history) {
            val obj = JSONObject().apply {
                put("id", h.id)
                put("timestamp", h.timestamp)
                put("fromStatus", h.fromStatus?.name)
                put("toStatus", h.toStatus.name)
                put("changedBy", h.changedBy)
                put("comment", h.comment)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeHistory(json: String?): List<TicketHistoryEntry> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val list = mutableListOf<TicketHistoryEntry>()
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val fromStr = if (obj.isNull("fromStatus")) null else obj.getString("fromStatus")
                val toStr = obj.getString("toStatus")
                list.add(
                    TicketHistoryEntry(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        timestamp = obj.optLong("timestamp", System.currentTimeMillis()),
                        fromStatus = fromStr?.let { TicketStatus.fromString(it) },
                        toStatus = TicketStatus.fromString(toStr),
                        changedBy = obj.optString("changedBy", "System"),
                        comment = obj.optString("comment", "")
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeComments(comments: List<TicketComment>): String {
        val arr = JSONArray()
        for (c in comments) {
            val obj = JSONObject().apply {
                put("id", c.id)
                put("ticketId", c.ticketId)
                put("authorName", c.authorName)
                put("authorRole", c.authorRole.name)
                put("message", c.message)
                put("createdAt", c.createdAt)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeComments(json: String?): List<TicketComment> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val list = mutableListOf<TicketComment>()
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val roleStr = obj.optString("authorRole", "RESIDENT")
                val role = UserRole.fromString(roleStr)
                list.add(
                    TicketComment(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        ticketId = obj.optString("ticketId", ""),
                        authorName = obj.optString("authorName", "Resident"),
                        authorRole = role,
                        message = obj.optString("message", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeTopicComments(comments: List<TopicComment>): String {
        val arr = JSONArray()
        for (c in comments) {
            val obj = JSONObject().apply {
                put("id", c.id)
                put("topicId", c.topicId)
                put("author", c.author)
                put("text", c.text)
                put("createdAt", c.createdAt)
            }
            arr.put(obj)
        }
        return arr.toString()
    }

    private fun decodeTopicComments(json: String?): List<TopicComment> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val list = mutableListOf<TopicComment>()
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    TopicComment(
                        id = obj.optString("id", java.util.UUID.randomUUID().toString()),
                        topicId = obj.optString("topicId", ""),
                        author = obj.optString("author", "Resident"),
                        text = obj.optString("text", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                )
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }
}

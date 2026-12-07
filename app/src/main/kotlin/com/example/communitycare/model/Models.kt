package com.example.communitycare.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Result sealed class to represent operational success or failure with strict typing.
 * Demonstrates Kotlin sealed class hierarchy and generics.
 */
sealed class AppResult<out T> {
    data class Success<out T>(val data: T) : AppResult<T>()
    data class Error(val message: String, val statusCode: Int = 400) : AppResult<Nothing>()

    val isSuccess: Boolean get() = this is Success
    val isError: Boolean get() = this is Error

    fun getOrNull(): T? = when (this) {
        is Success -> data
        is Error -> null
    }

    fun errorMessageOrNull(): String? = when (this) {
        is Success -> null
        is Error -> message
    }
}

/**
 * Roles supported in CommunityCare:
 * - INCHARGE: Community Incharge (Verify tickets, assign workers, move Open -> Active -> Done, post alerts, schedule meetings)
 * - RESIDENT: Resident (Report issues, join with code/household, comment, RSVP, start discussions)
 */
enum class UserRole(val displayName: String) {
    INCHARGE("Incharge"),
    RESIDENT("Resident");

    val isIncharge: Boolean get() = this == INCHARGE
    val isResident: Boolean get() = this == RESIDENT

    companion object {
        fun fromString(value: String?): UserRole {
            return when (value?.uppercase()) {
                "INCHARGE", "HEAD" -> INCHARGE
                else -> RESIDENT
            }
        }
    }
}

/**
 * App user representation with password for local authentication.
 */
data class User(
    val id: String,
    val name: String,
    val email: String,
    val phone: String,
    val role: UserRole,
    val password: String = "password123",
    val communityId: String? = null,
    val householdId: String? = null
)

/**
 * Community details. Size is unlimited.
 */
data class Community(
    val id: String,
    val name: String,
    val description: String,
    val location: String,
    val joinCode: String,
    val createdById: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Household-level role. Does NOT change the user's community-level UserRole.
 */
enum class HouseholdRole(val dbValue: String, val displayName: String) {
    HOUSEHOLD_ADMIN("household_admin", "Household Admin"),
    MEMBER("member", "Member");

    companion object {
        fun fromString(value: String?): HouseholdRole {
            return when (value?.lowercase()) {
                "household_admin", "admin" -> HOUSEHOLD_ADMIN
                else -> MEMBER
            }
        }
    }
}

/**
 * Household within a community. Maximum 6 members enforced.
 */
data class Household(
    val id: String,
    val name: String,
    val unitNumber: String,
    val communityId: String,
    val memberIds: List<String> = emptyList(),
    val maxCapacity: Int = 6,
    val createdBy: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val flatNumber: String get() = unitNumber
    val isFull: Boolean get() = memberIds.size >= maxCapacity
    val memberCount: Int get() = memberIds.size
    val remainingSlots: Int get() = (maxCapacity - memberIds.size).coerceAtLeast(0)
}

/**
 * Persisted membership record linking a user to at most one household with a household-level role.
 */
data class HouseholdMember(
    val id: String = java.util.UUID.randomUUID().toString(),
    val householdId: String,
    val userId: String,
    val role: HouseholdRole = HouseholdRole.MEMBER,
    val joinedAt: Long = System.currentTimeMillis()
)

/**
 * Safe member summary returned for GET /households/me and GET /admin/households/:id.
 */
data class HouseholdMemberDetail(
    val id: String,
    val householdId: String,
    val userId: String,
    val name: String,
    val email: String,
    val role: HouseholdRole,
    val joinedAt: Long
)

/**
 * Status of a household invitation.
 */
enum class InviteStatus(val dbValue: String, val displayName: String) {
    PENDING("pending", "Pending"),
    ACCEPTED("accepted", "Accepted"),
    DECLINED("declined", "Declined");

    companion object {
        fun fromString(value: String?): InviteStatus {
            return when (value?.lowercase()) {
                "accepted" -> ACCEPTED
                "declined" -> DECLINED
                else -> PENDING
            }
        }
    }
}

/**
 * Invitation from a Household Admin to an existing community member.
 */
data class HouseholdInvite(
    val id: String = java.util.UUID.randomUUID().toString(),
    val householdId: String,
    val householdName: String = "",
    val flatNumber: String = "",
    val invitedUserId: String,
    val invitedEmail: String,
    val invitedName: String,
    val status: InviteStatus = InviteStatus.PENDING,
    val invitedBy: String,
    val invitedByName: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Response model for GET /households/me and GET /admin/households/:id.
 */
data class HouseholdWithMembers(
    val household: Household,
    val currentUserRole: HouseholdRole?,
    val members: List<HouseholdMemberDetail>
)

/**
 * Response model for GET /admin/households (Admin-only summary).
 */
data class AdminHouseholdSummary(
    val id: String,
    val communityId: String,
    val name: String,
    val flatNumber: String,
    val memberCount: Int,
    val createdBy: String,
    val createdAt: Long
)

/**
 * Search result item for Household Admin email search, showing eligibility state.
 */
data class CommunityMemberInviteCandidate(
    val userId: String,
    val name: String,
    val email: String,
    val alreadyInHousehold: Boolean,
    val hasPendingInvite: Boolean
)

/**
 * Community member summary visible ONLY to Community Admin / Incharge.
 */
data class CommunityMemberDetail(
    val id: String,
    val name: String,
    val email: String,
    val phone: String,
    val role: UserRole,
    val householdId: String?
)

/**
 * Lifecycle status of an issue ticket.
 * Strict linear progression: Open -> Active -> Done.
 */
enum class TicketStatus(val displayName: String) {
    OPEN("Open"),
    ACTIVE("Active"),
    DONE("Done");

    fun canTransitionTo(target: TicketStatus): Boolean {
        return when (this) {
            OPEN -> target == ACTIVE
            ACTIVE -> target == DONE
            DONE -> false
        }
    }

    companion object {
        fun fromString(value: String?): TicketStatus {
            return when (value?.uppercase()) {
                "ACTIVE", "WILL_BE_DONE" -> ACTIVE
                "DONE", "VERIFIED" -> DONE
                else -> OPEN
            }
        }
    }
}

/**
 * Ticket category enum.
 */
enum class TicketCategory(val displayName: String) {
    Water("Water"),
    Electricity("Electricity"),
    Road("Road"),
    Cleaning("Cleaning"),
    Security("Security"),
    Other("Other")
}

/**
 * Priority levels for issue resolution.
 */
enum class TicketPriority(val displayName: String) {
    Low("Low"),
    Medium("Medium"),
    High("High")
}

/**
 * Audit log entry for tracking ticket timeline.
 */
data class TicketHistoryEntry(
    val id: String = java.util.UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis(),
    val fromStatus: TicketStatus?,
    val toStatus: TicketStatus,
    val changedBy: String,
    val comment: String
)

/**
 * Comment entry on an issue ticket.
 */
data class TicketComment(
    val id: String = java.util.UUID.randomUUID().toString(),
    val ticketId: String,
    val authorName: String,
    val authorRole: UserRole,
    val message: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Comprehensive Ticket entity.
 */
data class Ticket(
    val id: String,
    val title: String,
    val description: String,
    val category: TicketCategory,
    val priority: TicketPriority,
    val imageUri: String? = null,
    val reporter: String,
    val reporterId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val status: TicketStatus = TicketStatus.OPEN,
    val assignedWorker: String? = null,
    val workerPhone: String? = null,
    val targetDate: String? = null,
    val targetDateMillis: Long? = null,
    val history: List<TicketHistoryEntry> = emptyList(),
    val comments: List<TicketComment> = emptyList()
)

/**
 * Alert severity enum for broadcast notices.
 */
enum class AlertSeverity {
    INFO,
    WARNING,
    CRITICAL
}

/**
 * Broadcast announcement for the community.
 */
data class CommunityAlert(
    val id: String,
    val title: String,
    val message: String,
    val severity: AlertSeverity,
    val dateTime: String? = null,
    val postedBy: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Scheduled meeting for residents and heads.
 */
data class Meeting(
    val id: String,
    val title: String,
    val place: String,
    val date: String,
    val time: String,
    val agenda: String,
    val attendeeIds: List<String> = emptyList(),
    val createdBy: String,
    val createdAt: Long = System.currentTimeMillis()
) {
    val attendeeCount: Int get() = attendeeIds.size
    fun isAttending(userId: String): Boolean = attendeeIds.contains(userId)
}

/**
 * Comment entry in a discussion thread.
 */
data class TopicComment(
    val id: String = java.util.UUID.randomUUID().toString(),
    val topicId: String,
    val author: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis()
)

/**
 * Community discussion topic.
 */
data class Topic(
    val id: String,
    val title: String,
    val author: String,
    val createdAt: Long = System.currentTimeMillis(),
    val comments: List<TopicComment> = emptyList()
)

// -------------------------------------------------------------
// Extension functions demonstrating Kotlin idiomatic datetime extensions
// -------------------------------------------------------------

fun Long.toFormattedDate(): String {
    val sdf = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    return sdf.format(Date(this))
}

fun Long.toFormattedDateTime(): String {
    val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
    return sdf.format(Date(this))
}

fun Long.toRelativeTime(): String {
    val diff = System.currentTimeMillis() - this
    val seconds = diff / 1000
    val minutes = seconds / 60
    val hours = minutes / 60
    val days = hours / 24

    return when {
        seconds < 60 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        hours < 24 -> "${hours}h ago"
        days < 7 -> "${days}d ago"
        else -> this.toFormattedDate()
    }
}

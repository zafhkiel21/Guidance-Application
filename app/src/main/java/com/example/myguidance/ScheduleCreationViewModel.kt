package com.example.myguidance

import androidx.lifecycle.ViewModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

data class Schedules(
    val scheduleId: String = "",
    val reportId: String = "",
    val targetUserId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val status: String = "",
    val category: String = "",
    val title: String = "",
    val date: String = "",
    val time: String = "",
    val location: String = "",
    val purpose: String = "",
    val selectablePeopleList: List<Map<String, String>> = emptyList(),
    val timestamp: Long = System.currentTimeMillis(),
    val startTimeMillis: Long = 0L,
    val endTimeInMillis: Long = 0L
)

fun Schedules.isFor(idNumber: String): Boolean =
    idNumber.isNotBlank() && selectablePeopleList.any { person ->
        person["idNumber"]?.trim().equals(idNumber.trim(), ignoreCase = true)
    }


class ScheduleCreation : ViewModel() {
    private val db = FirebaseFirestore.getInstance("guidance")
    private val auth = FirebaseAuth.getInstance()

    private val _isUploading = MutableStateFlow(false)
    val isUploading: StateFlow<Boolean> = _isUploading.asStateFlow()


    fun createSchedule(
        status: String,
        reportId: String,
        targetUserId: String,
        title: String,
        authorName: String,
        date: String,
        time: String,
        location: String,
        purpose: String,
        selectablePeopleList: List<Map<String, String>> = emptyList(),
        selectedDateInMillis: Long,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val currentUser = auth.currentUser
        if (currentUser == null) {
            onError("User not authenticated.")
            return
        }

        val resolvedName = authorName.ifBlank {
            currentUser.displayName ?: currentUser.email?.substringBefore("@") ?: "Anonymous"
        }

        _isUploading.value = true

        // Calculate start and end epoch timestamps in milliseconds
        val startTimeMillis = calculateTimestamp(selectedDateInMillis, startHour, startMinute)
        val endTimeInMillis = calculateTimestamp(selectedDateInMillis, endHour, endMinute)

        saveScheduleToFirestore(
            status = status,
            reportId = reportId,
            targetUserId = targetUserId,
            title = title,
            authorId = currentUser.uid,
            authorName = resolvedName,
            date = date,
            time = time,
            location = location,
            purpose = purpose,
            selectedPeople = selectablePeopleList,
            startTimeMillis = startTimeMillis,
            endTimeInMillis = endTimeInMillis,
            onSuccess = {
                _isUploading.value = false
                onSuccess()
            },
            onError = { err ->
                _isUploading.value = false
                onError(err)
            }
        )
    }

    fun emailScheduledStudents(
        people: List<Map<String, String>>,
        title: String,
        date: String,
        time: String,
        location: String,
        purpose: String,
        fromName: String
    ) {
        android.util.Log.d("EMAIL_DEBUG", "called with ${people.size} people: $people")
        people.forEach { person ->
            val id = person["idNumber"]?.trim()
            if (id.isNullOrBlank()) {
                android.util.Log.e("EMAIL_DEBUG", "no idNumber in $person")
                return@forEach
            }
            db.collection("users").whereEqualTo("idNumber", id).get()
                .addOnSuccessListener { snap ->
                    android.util.Log.d("EMAIL_DEBUG", "lookup '$id' found ${snap.size()} users")
                    val doc = snap.documents.firstOrNull() ?: return@addOnSuccessListener
                    val email = doc.getString("email")
                    if (email.isNullOrBlank()) {
                        android.util.Log.e("EMAIL_DEBUG", "user $id has no email")
                        return@addOnSuccessListener
                    }
                    val name = doc.getString("name") ?: "Student"

                    val message = """
                        Hi $name,

                        A guidance session has been scheduled for you by $fromName.

                        Session: ${title.ifBlank { "Guidance Session" }}
                        Date: $date
                        Time: $time
                        Location: $location
                        Purpose: $purpose

                        Please open the app to view your schedule.
                    """.trimIndent()

                    viewModelScope.launch {
                        val ok = EmailService.sendNotificationEmail(email, message)
                        android.util.Log.d("EMAIL_DEBUG", "send to $email result=$ok")
                    }
                }
                .addOnFailureListener {
                    android.util.Log.e("EMAIL_DEBUG", "lookup failed: ${it.message}")
                }
        }
    }


    private fun saveScheduleToFirestore(
        status: String,
        category: String = "Appointment",
        reportId: String,
        targetUserId: String,
        title: String,
        authorId: String,
        authorName: String,
        date: String,
        time: String,
        location: String,
        purpose: String,
        selectedPeople: List<Map<String, String>> = emptyList(),
        startTimeMillis: Long,
        endTimeInMillis: Long,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val newScheduleRef = db.collection("schedules").document()

        val scheduleMap = mapOf(
            "scheduleId" to newScheduleRef.id,
            "reportId" to reportId,
            "targetUserId" to targetUserId,
            "authorId" to authorId,
            "authorName" to authorName,
            "status" to status,
            "category" to category,
            "title" to title,
            "date" to date,
            "time" to time,
            "location" to location,
            "purpose" to purpose,
            "selectablePeopleList" to selectedPeople,
            "timestamp" to System.currentTimeMillis(),
            "startTimeMillis" to startTimeMillis,
            "endTimeInMillis" to endTimeInMillis
        )

        newScheduleRef.set(scheduleMap)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e -> onError(e.localizedMessage ?: "Failed to save schedule.") }
    }

    private fun calculateTimestamp(dateInMillis: Long, hour: Int, minute: Int): Long {
        val calendar = Calendar.getInstance().apply {
            timeInMillis = dateInMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return calendar.timeInMillis
    }

    fun markReportAsScheduled(
        reportId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (reportId.isBlank()) return

        db.collection("reports").document(reportId)
            .update("status", "Scheduled")
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Failed to update report status.")
            }
    }

    fun markReportAsResolved(
        reportId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (reportId.isBlank()) return


        db.collection("reports").document(reportId)
            .update("status", "Resolved")
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Failed to update report status.")
            }
    }



fun markReportAsDismissed(
    reportId: String,
    onSuccess: () -> Unit = {},
    onError: (String) -> Unit = {}
) {
    if (reportId.isBlank()) return


    db.collection("reports").document(reportId)
        .update("status", "Dismissed")
        .addOnSuccessListener {
            onSuccess()
        }
        .addOnFailureListener { e ->
            onError(e.localizedMessage ?: "Failed to update report status.")
        }
}



fun markReportAsTBS(
    reportId: String,
    onSuccess: () -> Unit = {},
    onError: (String) -> Unit = {}
) {
    if (reportId.isBlank()) return


    db.collection("reports").document(reportId)
        .update("status", "TBS")
        .addOnSuccessListener {
            onSuccess()
        }
        .addOnFailureListener { e ->
            onError(e.localizedMessage ?: "Failed to update report status.")
        }
}

    fun removeReport(
        reportId: String,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        if (reportId.isBlank()) return


        db.collection("reports").document(reportId)
            .delete()
            .addOnSuccessListener {
                onSuccess()
            }
            .addOnFailureListener { e ->
                onError(e.localizedMessage ?: "Failed to update report status.")
            }
    }

}






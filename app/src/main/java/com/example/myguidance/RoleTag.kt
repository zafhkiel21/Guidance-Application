package com.example.myguidance

import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FirebaseFirestore

/** App-wide cache so each user's role is read from Firestore only once. */
object RoleCache {
    val roles = mutableStateMapOf<String, String>()
    private val requested = mutableSetOf<String>()
    @SuppressLint("StaticFieldLeak")
    private val db = FirebaseFirestore.getInstance("guidance")

    fun load(userId: String) {
        if (userId.isBlank() || !requested.add(userId)) return
        db.collection("users").document(userId).get()
            .addOnSuccessListener { roles[userId] = it.getString("role").orEmpty() }
            .addOnFailureListener { roles[userId] = "" }
    }
}

/** The small coloured pill. Hidden when the role is blank. */
@Composable
fun RoleTag(role: String, modifier: Modifier = Modifier) {
    if (role.isBlank()) return

    val key = role.trim().lowercase()
    val color = when (key) {
        "admin" -> Color(0xFF7B1FA2)
        "counselor", "counsellor" -> Color(0xFF1565C0)
        "student" -> Color(0xFF2E7D32)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Text(
        text = key.replaceFirstChar { it.uppercase() },
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** Same idea as UserAvatar: give it a user ID and it loads the role itself. */
@Composable
fun UserRoleTag(userId: String, modifier: Modifier = Modifier) {
    LaunchedEffect(userId) { RoleCache.load(userId) }
    RoleTag(role = RoleCache.roles[userId].orEmpty(), modifier = modifier)
}
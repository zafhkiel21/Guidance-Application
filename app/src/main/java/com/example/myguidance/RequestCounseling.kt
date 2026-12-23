package com.example.myguidance

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel

/** Someone taking part in a request: the requester, an invitee, or (on old reports) an involved person. */
data class PersonInvolved(
    val name: String = "",
    val year: String = "",
    val course: String = "",
    val section: String = "",
    val role: String = "",
    val idList: String = "",
    val uid: String = ""
)

private const val MAX_INVITEES = 4

/**
 * Student-only screen. A student asks for counseling either alone or as a group.
 * For a group they invite other student accounts, who then accept or decline.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestCounselingScreen(
    authViewModel: AuthViewModel,
    profileViewModel: ProfileViewModel = viewModel(),
    postViewModel: PostViewModel,
    onBackClick: () -> Unit = {},
    onPostSuccess: () -> Unit = {}
) {
    val profile by profileViewModel.userProfile.collectAsState()
    val currentUser by authViewModel.currentUser.collectAsState()
    val userIdNumber by authViewModel.userIdNumber.collectAsState()
    val isUploading by postViewModel.isUploading.collectAsState()
    val context = LocalContext.current

    val topicOptions = listOf(
        "Academic",
        "Personal",
        "Family",
        "Career or course guidance",
        "Peer or social",
        "Other"
    )

    var requestType by remember { mutableStateOf("Individual") }
    var selectedTopic by remember { mutableStateOf("") }
    var otherTopic by remember { mutableStateOf("") }
    var topicDropdownExpanded by remember { mutableStateOf(false) }
    var textContent by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf("") }

    var selectedDateInMillis by remember { mutableStateOf<Long?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var startHour by remember { mutableIntStateOf(9) }
    var startMinute by remember { mutableIntStateOf(0) }
    var showStartTimePicker by remember { mutableStateOf(false) }

    val formattedDate = formatDate(selectedDateInMillis)
    val formattedStartTime = formatTime(startHour, startMinute)

    // Invite search (accounts only)
    val invitees = remember { mutableStateListOf<PersonInvolved>() }
    val users by postViewModel.usersList.collectAsState()
    LaunchedEffect(Unit) { postViewModel.fetchUsers() }
    var personQuery by remember { mutableStateOf("") }

    val matches = remember(users, personQuery, invitees.size) {
        val q = personQuery.trim()
        if (q.length < 2) emptyList()
        else users.filter { u ->
            !u.uid.isNullOrBlank() &&
                    u.idNumber != userIdNumber &&                          // not yourself
                    UserRole.fromString(u.role).isStudent &&               // students only
                    invitees.none { it.uid == u.uid } &&                   // not already invited
                    (u.name.contains(q, ignoreCase = true) ||
                            u.idNumber.contains(q, ignoreCase = true))
        }.take(5)
    }

    val isGroup = requestType == "Group"

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Request Counseling",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    Button(
                        onClick = {
                            errorMessage = ""

                            val topic = if (selectedTopic == "Other")
                                otherTopic.trim().ifBlank { "Other" }
                            else selectedTopic

                            when {
                                selectedTopic.isBlank() -> errorMessage = "Please choose a topic."
                                isGroup && invitees.isEmpty() ->
                                    errorMessage = "Invite at least one person, or switch to Individual."
                                selectedDateInMillis == null ->
                                    errorMessage = "Please choose a preferred date."
                                else -> {
                                    val requester = PersonInvolved(
                                        name = profile.name,
                                        year = profile.year,
                                        course = profile.course,
                                        section = profile.section,
                                        role = profile.role,
                                        idList = profile.studentId,
                                        uid = currentUser?.uid.orEmpty()
                                    )

                                    postViewModel.createCounselingRequest(
                                        requestType = requestType,
                                        topic = topic,
                                        title = "$topic counseling ($requestType)",
                                        description = textContent.trim(),
                                        date = formattedDate,
                                        time = formattedStartTime,
                                        selectedDateInMillis = selectedDateInMillis!!,
                                        hour = startHour,
                                        minute = startMinute,
                                        userIdNumber = userIdNumber,
                                        authorName = profile.name,
                                        requester = requester,
                                        invitees = if (isGroup) invitees.toList() else emptyList(),
                                        context = context,
                                        onSuccess = onPostSuccess,
                                        onError = { errorMessage = it }
                                    )
                                }
                            }
                        },
                        enabled = !isUploading && textContent.isNotBlank(),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Send")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .background(MaterialTheme.colorScheme.background)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Requester
            Row(verticalAlignment = Alignment.CenterVertically) {
                UserAvatar(userId = currentUser?.uid.orEmpty(), size = 48.dp)
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = profile.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = listOf(profile.course, profile.year)
                            .filter { it.isNotBlank() }
                            .joinToString(" • "),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Individual or group
            Text(
                text = "Who is this session for?",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                FilterChip(
                    selected = !isGroup,
                    onClick = { requestType = "Individual" },
                    label = { Text("Just me") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = isGroup,
                    onClick = { requestType = "Group" },
                    label = { Text("With others") },
                    leadingIcon = {
                        Icon(Icons.Outlined.Groups, contentDescription = null, modifier = Modifier.size(18.dp))
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            // Invite section (group only)
            if (isGroup) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Invite someone (${invitees.size}/$MAX_INVITEES)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                        Text(
                            text = "They'll get a notification and can accept or decline.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (invitees.size < MAX_INVITEES) {
                            Spacer(modifier = Modifier.height(12.dp))
                            OutlinedTextField(
                                value = personQuery,
                                onValueChange = { personQuery = it },
                                placeholder = { Text("Search name or ID number") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            )

                            if (personQuery.trim().length >= 2) {
                                Spacer(modifier = Modifier.height(8.dp))
                                if (matches.isEmpty()) {
                                    Text(
                                        text = "No student account found.",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                } else {
                                    matches.forEach { user ->
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    invitees.add(
                                                        PersonInvolved(
                                                            name = user.name,
                                                            year = user.year,
                                                            course = user.course,
                                                            section = user.section,
                                                            role = user.role,
                                                            idList = user.idNumber,
                                                            uid = user.uid.orEmpty()
                                                        )
                                                    )
                                                    personQuery = ""
                                                }
                                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                        ) {
                                            UserAvatar(userId = user.uid.orEmpty(), size = 36.dp)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(user.name, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                                                Text(
                                                    text = "${user.idNumber} • ${user.course}",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Group limit reached. Remove someone to invite another person.",
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (invitees.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 12.dp)
                            ) {
                                invitees.forEach { person ->
                                    InputChip(
                                        selected = true,
                                        onClick = { invitees.remove(person) },
                                        label = { Text(person.inviteeLabel()) },
                                        trailingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.Close,
                                                contentDescription = "Remove ${person.name}",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Topic
            ExposedDropdownMenuBox(
                expanded = topicDropdownExpanded,
                onExpandedChange = { topicDropdownExpanded = !topicDropdownExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = selectedTopic,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("What would you like to talk about?") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = topicDropdownExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = topicDropdownExpanded,
                    onDismissRequest = { topicDropdownExpanded = false }
                ) {
                    topicOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                selectedTopic = option
                                topicDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            if (selectedTopic == "Other") {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = otherTopic,
                    onValueChange = { otherTopic = it },
                    placeholder = { Text("Tell us the topic") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = textContent,
                onValueChange = { textContent = it },
                label = { Text("Share a little about what's going on") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 200.dp),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Preferred date and time
            Text(
                text = "Preferred schedule",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PickerField(
                    value = formattedDate,
                    label = "Date",
                    icon = Icons.Default.CalendarToday,
                    onClick = { showDatePicker = true },
                    modifier = Modifier.weight(1f)
                )
                PickerField(
                    value = formattedStartTime,
                    label = "Time",
                    icon = Icons.Default.AccessTime,
                    onClick = { showStartTimePicker = true },
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = "The counselor will confirm the final date, time and place.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )

            if (errorMessage.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = errorMessage,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }

    AppDateTimePickerContainer(
        showDatePicker = showDatePicker,
        onDismissDatePicker = { showDatePicker = false },
        onDateSelected = { selectedDateInMillis = it },
        showStartTimePicker = showStartTimePicker,
        onDismissStartTimePicker = { showStartTimePicker = false },
        startHour = startHour,
        startMinute = startMinute,
        onStartTimeSelected = { h, m -> startHour = h; startMinute = m },
        showEndTimePicker = false,
        onDismissEndTimePicker = {},
        endHour = 10,
        endMinute = 0,
        onEndTimeSelected = { _, _ -> }
    )
}

private fun PersonInvolved.inviteeLabel(): String {
    val details = listOf(course, year).filter { it.isNotBlank() }.joinToString(" • ")
    return if (details.isEmpty()) name else "$name • $details"
}
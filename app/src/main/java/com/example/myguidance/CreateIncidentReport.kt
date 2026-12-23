package com.example.myguidance

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import java.util.Calendar

/**
 * Staff-only screen. A counselor or admin records an incident now (who, what, where, when)
 * and schedules a session for it later from the Reports screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IncidentReportScreen(
    authViewModel: AuthViewModel,
    profileViewModel: ProfileViewModel = viewModel(),
    postViewModel: PostViewModel,
    onBackClick: () -> Unit = {},
    onPostSuccess: () -> Unit = {}
) {
    val profile by profileViewModel.userProfile.collectAsState()
    val userRole by authViewModel.userRole.collectAsState()
    val userIdNumber by authViewModel.userIdNumber.collectAsState()
    val isUploading by postViewModel.isUploading.collectAsState()
    val context = LocalContext.current

    val incidentOptions = listOf("Physical fighting", "Improper Uniform", "Other")
    var selectedIncident by remember { mutableStateOf("") }
    var otherIncident by remember { mutableStateOf("") }
    var incidentDropdownExpanded by remember { mutableStateOf(false) }

    var titleText by remember { mutableStateOf("") }
    var textLocation by remember { mutableStateOf("") }
    var textContent by remember { mutableStateOf("") }
    var selectedMediaUri by remember { mutableStateOf<Uri?>(null) }
    var errorMessage by remember { mutableStateOf("") }

    // The incident usually just happened, so default to today and the current time
    val now = remember { Calendar.getInstance() }
    var selectedDateInMillis by remember { mutableStateOf<Long?>(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }
    var startHour by remember { mutableIntStateOf(now.get(Calendar.HOUR_OF_DAY)) }
    var startMinute by remember { mutableIntStateOf(now.get(Calendar.MINUTE)) }
    var showStartTimePicker by remember { mutableStateOf(false) }

    val formattedDate = formatDate(selectedDateInMillis)
    val formattedStartTime = formatTime(startHour, startMinute)

    // People involved: search accounts first, manual entry only as an exception
    val peopleList = remember { mutableStateListOf<PersonInvolved>() }
    val users by postViewModel.usersList.collectAsState()
    LaunchedEffect(Unit) { postViewModel.fetchUsers() }
    var personQuery by remember { mutableStateOf("") }
    var isManualEntry by remember { mutableStateOf(false) }
    var textName by remember { mutableStateOf("") }
    var textRole by remember { mutableStateOf("") }

    val matches = remember(users, personQuery, peopleList.size) {
        val q = personQuery.trim()
        if (q.length < 2) emptyList()
        else users.filter { u ->
            u.idNumber != userIdNumber &&                                   // not yourself
                    peopleList.none { it.idList == u.idNumber } &&          // not already added
                    (u.name.contains(q, ignoreCase = true) ||
                            u.idNumber.contains(q, ignoreCase = true))
        }.take(5)
    }

    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? -> selectedMediaUri = uri }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Record Report",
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

                            val incident = if (selectedIncident == "Other")
                                otherIncident.trim().ifBlank { "Other" }
                            else selectedIncident

                            when {
                                selectedIncident.isBlank() ->
                                    errorMessage = "Please choose an incident type."
                                titleText.isBlank() ->
                                    errorMessage = "Please enter a title."
                                else -> postViewModel.createReport(
                                    location = textLocation,
                                    userIdNumber = userIdNumber,
                                    selectedDateInMillis = selectedDateInMillis
                                        ?: System.currentTimeMillis(),
                                    estimatedHour = startHour,
                                    estimatedMinute = startMinute,
                                    date = formattedDate,
                                    time = formattedStartTime,
                                    title = titleText,
                                    peopleList = peopleList.toList(),
                                    authorName = profile.name,
                                    category = "Incident Report",
                                    incident = incident,
                                    textContent = textContent,
                                    context = context,
                                    selectedMediaUri = selectedMediaUri,
                                    onSuccess = onPostSuccess,
                                    onError = { errorMessage = it }
                                )
                            }
                        },
                        enabled = !isUploading && (textContent.isNotBlank() || selectedMediaUri != null),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        if (isUploading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text("Submit")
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
            // Recorded by
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        text = "Recorded by",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = profile.name,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (userRole != UserRole.UNKNOWN) {
                    Spacer(modifier = Modifier.width(8.dp))
                    RoleTag(role = userRole.name)
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Incident type
            ExposedDropdownMenuBox(
                expanded = incidentDropdownExpanded,
                onExpandedChange = { incidentDropdownExpanded = !incidentDropdownExpanded },
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = selectedIncident,
                    onValueChange = {},
                    readOnly = true,
                    label = { Text("Incident Type") },
                    trailingIcon = {
                        ExposedDropdownMenuDefaults.TrailingIcon(expanded = incidentDropdownExpanded)
                    },
                    modifier = Modifier
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                        .fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                ExposedDropdownMenu(
                    expanded = incidentDropdownExpanded,
                    onDismissRequest = { incidentDropdownExpanded = false }
                ) {
                    incidentOptions.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(option) },
                            onClick = {
                                selectedIncident = option
                                incidentDropdownExpanded = false
                            }
                        )
                    }
                }
            }

            if (selectedIncident == "Other") {
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = otherIncident,
                    onValueChange = { otherIncident = it },
                    placeholder = { Text("Incident type") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = titleText,
                onValueChange = { titleText = it },
                placeholder = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Incident details
            Text(
                text = "Incident Details",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(12.dp))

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
                    label = "Estimated Time",
                    icon = Icons.Default.AccessTime,
                    onClick = { showStartTimePicker = true },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = textLocation,
                onValueChange = { textLocation = it },
                placeholder = { Text("Location") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            // People involved
            Text(
                text = "People Involved",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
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
                        text = "No account found.",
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
                                    peopleList.add(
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
                            RoleTag(user.role)
                        }
                    }
                }
            }

            TextButton(onClick = { isManualEntry = !isManualEntry }) {
                Text(if (isManualEntry) "Hide manual entry" else "Person has no account? Add manually")
            }

            if (isManualEntry) {
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = textName,
                    onValueChange = { textName = it },
                    placeholder = { Text("Person name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = textRole,
                    onValueChange = { textRole = it },
                    placeholder = { Text("Role (e.g. Witness, Visitor)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = {
                        if (textName.isNotBlank()) {
                            peopleList.add(
                                PersonInvolved(name = textName.trim(), role = textRole.trim())
                            )
                            textName = ""
                            textRole = ""
                            isManualEntry = false
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Person")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (peopleList.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    peopleList.forEach { person ->
                        InputChip(
                            selected = true,
                            onClick = { peopleList.remove(person) },
                            label = { Text(person.chipLabel()) },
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

            Spacer(modifier = Modifier.height(20.dp))

            OutlinedTextField(
                value = textContent,
                onValueChange = { textContent = it },
                label = { Text("Describe the incident") },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 200.dp),
                shape = RoundedCornerShape(12.dp)
            )

            selectedMediaUri?.let { uri ->
                Spacer(modifier = Modifier.height(16.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                ) {
                    AsyncImage(
                        model = uri,
                        contentDescription = "Selected media",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                    IconButton(
                        onClick = { selectedMediaUri = null },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                            .size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Remove Media",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Card(
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Add to your incident report",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = { mediaPickerLauncher.launch("image/*") }) {
                        Icon(
                            imageVector = Icons.Outlined.Image,
                            contentDescription = "Add Photo",
                            tint = Color(0xFF45BD62)
                        )
                    }
                }
            }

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

private fun PersonInvolved.chipLabel(): String {
    val details = listOf(course, year, section, role)
        .filter { it.isNotBlank() }
        .joinToString(" • ")
    return buildString {
        append(name)
        if (details.isNotEmpty()) append(" • $details")
        if (idList.isNotBlank()) append(" ($idList)")
    }
}
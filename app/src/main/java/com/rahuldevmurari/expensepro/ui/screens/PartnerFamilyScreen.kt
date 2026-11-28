package com.rahuldevmurari.expensepro.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import java.net.URLEncoder


// 2. Proper Usable Partner / Family Hub Screen (Real-Time Multi-Device Sync)
// --------------------------------------------------------------------------
@Composable
fun PartnerScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val transactions by viewModel.transactions.collectAsState()
    val familyCode by viewModel.familyCode.collectAsState()
    val familyMembers by viewModel.familyMembers.collectAsState()
    val userName by viewModel.userName.collectAsState()

    var showAddMemberDialog by remember { mutableStateOf(false) }
    var showChangeCodeDialog by remember { mutableStateOf(false) }
    var memberName by remember { mutableStateOf("") }
    var memberRelation by remember { mutableStateOf("Wife / Partner") }
    var memberPhone by remember { mutableStateOf("") }
    var newCodeInput by remember(familyCode) { mutableStateOf(familyCode) }

    val sharedTransactions = remember(transactions) {
        transactions.filter {
            it.scope.equals("family", ignoreCase = true) || it.scope.equals("shared", ignoreCase = true)
        }
    }
    val sharedIncome = remember(sharedTransactions) {
        sharedTransactions.filter { it.type == "Income" }.sumOf { it.amount }
    }
    val sharedExpense = remember(sharedTransactions) {
        sharedTransactions.filter { it.type == "Expense" }.sumOf { it.amount }
    }
    val familyNetBalance = remember(sharedIncome, sharedExpense) {
        sharedIncome - sharedExpense
    }

    // Calculate member-wise contribution (how much each person spent & added)
    val memberContributions = remember(sharedTransactions, userName, familyMembers) {
        val map = linkedMapOf<String, Pair<Double, Double>>() // memberName -> (Expense, Income)
        val headName = userName.ifBlank { "Family Head" }
        map[headName] = 0.0 to 0.0
        familyMembers.forEach { entry ->
            val mName = entry.split("|").firstOrNull()?.trim() ?: ""
            if (mName.isNotBlank() && !map.containsKey(mName)) {
                map[mName] = 0.0 to 0.0
            }
        }
        sharedTransactions.forEach { tx ->
            val who = tx.remarks.trim().ifBlank { headName }
            val current = map[who] ?: (0.0 to 0.0)
            if (tx.type == "Income") {
                map[who] = current.first to (current.second + tx.amount)
            } else if (tx.type == "Expense") {
                map[who] = (current.first + tx.amount) to current.second
            }
        }
        map.entries.toList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = 80.dp)
    ) {
        item(key = "partner_header") {
            SubScreenHeader(
                title = "Partner / Family Hub",
                subtitle = "Husband, Wife & Family Live Expense Sharing",
                onBack = { viewModel.navigateTo("home") },
                actionButton = {
                    Button(
                        onClick = { viewModel.openAddTransactionSheet(prefilledScope = "family") },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text("+ Family Entry", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            )
        }

        // Shared Family Summary Card
        item(key = "shared_summary_card") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF2563EB).copy(alpha = 0.15f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.People, contentDescription = null, tint = Color(0xFF2563EB))
                            }
                            Column {
                                Text("Total Family Hisab", color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (familyCode.isNotBlank()) "Family Room Code: $familyCode" else "No Family Room Linked Yet",
                                    color = if (familyCode.isNotBlank()) Color(0xFF2563EB) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                newCodeInput = familyCode
                                showChangeCodeDialog = true
                            },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (familyCode.isNotBlank()) "Change Code" else "Create / Join",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            color = Color(0xFFEF4444).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("FAMILY EXPENSE", color = Color(0xFFEF4444), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                Text(formatInr(sharedExpense), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }
                        Surface(
                            color = Color(0xFF10B981).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("FAMILY INCOME", color = Color(0xFF10B981), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                Text(formatInr(sharedIncome), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }
                        Surface(
                            color = Color(0xFF2563EB).copy(alpha = 0.12f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("NET BALANCE", color = Color(0xFF2563EB), fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                                Text(formatInr(familyNetBalance), color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val codeToShare = if (familyCode.isNotBlank()) {
                                    familyCode
                                } else {
                                    val generated = "FAM-${(1000..9999).random()}"
                                    viewModel.updateFamilyCode(generated)
                                    generated
                                }
                                val msg = "Namaste! 👨‍👩‍👧‍👦 Join our Family Expense Group on ExpensePro!\n\n" +
                                    "🔑 Family Code: *$codeToShare*\n" +
                                    "1. Open ExpensePro app -> Partner / Family\n" +
                                    "2. Tap 'Create / Join' and enter *$codeToShare*\n\n" +
                                    "📊 Current Family Expense: ${formatInr(sharedExpense)}\n" +
                                    "💰 Family Income: ${formatInr(sharedIncome)}"
                                val url = "https://wa.me/?text=${URLEncoder.encode(msg, "UTF-8")}"
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Invite Wife on WhatsApp", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }

                        Button(
                            onClick = { showAddMemberDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("+ Add Wife / Member", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Step-by-Step Guide Card: How Husband & Wife Connect
        item(key = "how_to_invite_wife_card") {
            val displayCodeHint = if (familyCode.isNotBlank()) familyCode else "apna Unique Code"
            Surface(
                color = Color(0xFF2563EB).copy(alpha = 0.08f),
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.3f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "💡 Wife / Partner ko Family Group me Kaise Jodein?",
                        color = Color(0xFF2563EB),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "1️⃣ Aap (Family Head): Upar 'Create / Join' ya 'Invite Wife on WhatsApp' dabayein aur $displayCodeHint Wife ko bhejein.",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "2️⃣ Wife ke Mobile me: ExpensePro kholein -> Partner/Family -> 'Create / Join' dabayein aur same code daal kar Connect karein.",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 11.sp
                    )
                    Text(
                        text = "3️⃣ Live Family Sharing: Ab aap ya aapki Wife jo bhi '+ Family Entry' karenge, dono ke phone me turant dikhega ki kisne kitna kharch kiya aur Total Family Expense kitna hai!",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 11.sp
                    )
                }
            }
        }

        // Member-Wise Expense Breakdown (Who Spent How Much)
        item(key = "member_wise_breakdown") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "📊 KISNE KITNA KHARCH KIYA (MEMBER HISAB)",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Total: ${formatInr(sharedExpense)}",
                            color = Color(0xFFEF4444),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    memberContributions.forEach { (mName, pair) ->
                        val (spent, credited) = pair
                        val pct = if (sharedExpense > 0) ((spent / sharedExpense) * 100).toInt().coerceIn(0, 100) else 0
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "👤 $mName",
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (credited > 0) {
                                        Text(
                                            text = "+${formatInr(credited)}",
                                            color = Color(0xFF10B981),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        text = "-${formatInr(spent)} ($pct%)",
                                        color = Color(0xFFEF4444),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                }
                            }
                            LinearProgressIndicator(
                                progress = { (pct / 100f).coerceIn(0f, 1f) },
                                color = Color(0xFF2563EB),
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp))
                            )
                        }
                    }
                }
            }
        }

        // Family Members List Section
        item(key = "family_members_title") {
            Text(
                text = "FAMILY & PARTNER MEMBERS (${familyMembers.size})",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
        }

        items(familyMembers, key = { "mem_$it" }) { entry ->
            val parts = entry.split("|")
            val name = parts.getOrNull(0) ?: "Family Member"
            val relation = parts.getOrNull(1) ?: "Family"
            val phone = parts.getOrNull(2) ?: ""

            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF2563EB).copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = name.firstOrNull()?.uppercase() ?: "F",
                                color = Color(0xFF2563EB),
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                        Column {
                            Text(name, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = if (phone.isNotBlank()) "$relation • $phone" else relation,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (phone.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    val cleanPhone = phone.replace("[^0-9+]".toRegex(), "")
                                    val finalPhone = if (cleanPhone.length == 10) "91$cleanPhone" else cleanPhone
                                    val msg = "Namaste $name! 👨‍👩‍👧‍👦 Join our ExpensePro Family Group!\n" +
                                        "🔑 Family Code: *$familyCode*\n" +
                                        "📊 Total Family Expense: ${formatInr(sharedExpense)}\n" +
                                        "💰 Total Family Income: ${formatInr(sharedIncome)}"
                                    val url = "https://wa.me/$finalPhone?text=${URLEncoder.encode(msg, "UTF-8")}"
                                    try {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Chat, contentDescription = "WhatsApp Invite", tint = Color(0xFF10B981), modifier = Modifier.size(20.dp))
                            }
                        }
                        IconButton(onClick = { viewModel.removeFamilyMember(entry) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Shared Transactions List + Quick Toggle
        item(key = "shared_tx_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "SHARED FAMILY TRANSACTIONS (${sharedTransactions.size})",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "+ Add Shared",
                    color = Color(0xFF10B981),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clickable {
                        viewModel.openAddTransactionSheet(prefilledScope = "family")
                    }
                )
            }
        }

        if (sharedTransactions.isEmpty()) {
            item(key = "no_shared_tx") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            "Abhi koi Shared Family entry nahi hai.",
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "Upar '+ Family Entry' button dabayein ya niche kisi bhi Personal entry ko Family me share karein.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        } else {
            items(sharedTransactions, key = { "shared_${it.id}" }) { tx ->
                val addedByMember = tx.remarks.ifBlank { userName.ifBlank { "Family Head" } }
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFF10B981).copy(alpha = 0.4f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 5.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(tx.category, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                                Surface(
                                    color = Color(0xFF2563EB).copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "👤 $addedByMember",
                                        color = Color(0xFF2563EB),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${tx.date} • ${tx.account}" + if (tx.note.isNotBlank()) " • ${tx.note}" else "",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = (if (tx.type == "Income") "+ " else "- ") + formatInr(tx.amount),
                                color = if (tx.type == "Income") Color(0xFF10B981) else Color(0xFFEF4444),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            OutlinedButton(
                                onClick = { viewModel.toggleTransactionScope(tx) },
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("Make Private", fontSize = 9.sp)
                            }
                        }
                    }
                }
            }
        }

        // Convert Personal Transactions to Shared
        val personalTxs = transactions.filter {
            !it.scope.equals("family", ignoreCase = true) && !it.scope.equals("shared", ignoreCase = true)
        }.take(8)
        if (personalTxs.isNotEmpty()) {
            item(key = "personal_to_shared_title") {
                Text(
                    text = "RECENT PERSONAL ENTRIES (TAP TO SHARE WITH FAMILY)",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                )
            }
            items(personalTxs, key = { "pers_${it.id}" }) { tx ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("🔒 ${tx.category}", color = MaterialTheme.colorScheme.onSurface, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            Text("${tx.date} • ${formatInr(tx.amount)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
                        }
                        Button(
                            onClick = { viewModel.toggleTransactionScope(tx) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("Share 👨‍👩‍👧‍👦", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    if (showAddMemberDialog) {
        AlertDialog(
            onDismissRequest = { showAddMemberDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Add Wife / Family Member", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = memberName,
                        onValueChange = { memberName = it },
                        label = { Text("Member Name (e.g. Priya)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = memberRelation,
                        onValueChange = { memberRelation = it },
                        label = { Text("Relation (e.g. Wife, Husband, Brother)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = memberPhone,
                        onValueChange = { memberPhone = it },
                        label = { Text("WhatsApp Mobile Number (for 1-click invite)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (memberName.isNotBlank()) {
                            viewModel.addFamilyMember(memberName, memberRelation, memberPhone)
                            memberName = ""
                            memberPhone = ""
                            showAddMemberDialog = false
                            Toast.makeText(context, "Family member added & synced!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("Add Member", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMemberDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    if (showChangeCodeDialog) {
        AlertDialog(
            onDismissRequest = { showChangeCodeDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            title = { Text("Create or Join Family Group Code", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Husband aur Wife dono ke mobile me SAME Family Code daalein. Aap naya code generate kar sakte hain ya Partner ka bheja hua code daal sakte hain:",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                    OutlinedTextField(
                        value = newCodeInput,
                        onValueChange = { newCodeInput = it.uppercase() },
                        label = { Text("Family Group Code (e.g. FAM-4829)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            newCodeInput = "FAM-${(1000..9999).random()}"
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Generate New Unique Code", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newCodeInput.isNotBlank()) {
                            viewModel.updateFamilyCode(newCodeInput)
                            showChangeCodeDialog = false
                            Toast.makeText(context, "Connected to Family Room: ${newCodeInput.trim().uppercase()}", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB))
                ) {
                    Text("Connect & Sync", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showChangeCodeDialog = false }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

// --------------------------------------------------------------------------

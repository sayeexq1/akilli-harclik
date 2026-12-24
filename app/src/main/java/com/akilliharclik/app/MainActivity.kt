package com.akilliharclik.app

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

data class Expense(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val category: String,
    val amount: Double,
    val timestampMillis: Long = System.currentTimeMillis()
)

data class RecurringBill(
    val id: Long = System.currentTimeMillis(),
    val title: String,
    val amount: Double,
    val dayOfMonth: Int,
    val isPaidThisMonth: Boolean = false
)

const val BILL_CHANNEL_ID = "bills_reminder_channel"
private const val PREFS_NAME = "akilli_harclik_prefs"
private const val KEY_BILLS_JSON = "recurring_bills_json"
private const val KEY_EXPENSES_JSON = "expenses_json"
private const val KEY_TOTAL_BUDGET = "total_budget"
private const val DEFAULT_BUDGET = 5000.0

private val BrandTeal = Color(0xFF0F766E)
private val BrandMint = Color(0xFF14B8A6)
private val BrandAmberBg = Color(0xFFFEF3C7)
private val BrandAmberText = Color(0xFF92400E)
private val BrandCoral = Color(0xFFE11D48)
private val BrandSoftBg = Color(0xFFF4FBF9)

fun categoryColor(category: String): Color = when (category) {
    "Yemek" -> Color(0xFFF97316)
    "Ulaşım" -> Color(0xFF0284C7)
    "Kahve" -> Color(0xFF9333EA)
    "Eğitim" -> Color(0xFF16A34A)
    "Düzenli" -> Color(0xFFE11D48)
    else -> Color(0xFF64748B)
}

fun saveBudgetToPrefs(context: Context, budget: Double) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putFloat(KEY_TOTAL_BUDGET, budget.toFloat())
        .apply()
}

fun loadBudgetFromPrefs(context: Context): Double {
    val saved = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getFloat(KEY_TOTAL_BUDGET, DEFAULT_BUDGET.toFloat())
    return if (saved > 0f) saved.toDouble() else DEFAULT_BUDGET
}

fun saveExpensesToPrefs(context: Context, expenses: List<Expense>) {
    val array = JSONArray()
    expenses.forEach { item ->
        val obj = JSONObject().apply {
            put("id", item.id)
            put("title", item.title)
            put("category", item.category)
            put("amount", item.amount)
            put("timestampMillis", item.timestampMillis)
        }
        array.put(obj)
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_EXPENSES_JSON, array.toString())
        .apply()
}

fun loadExpensesFromPrefs(context: Context): List<Expense> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_EXPENSES_JSON, null) ?: return emptyList()

    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    Expense(
                        id = obj.optLong("id", System.currentTimeMillis() + i),
                        title = obj.optString("title", ""),
                        category = obj.optString("category", "Diğer"),
                        amount = obj.optDouble("amount", 0.0),
                        timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis())
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

fun saveBillsToPrefs(context: Context, bills: List<RecurringBill>) {
    val array = JSONArray()
    bills.forEach { bill ->
        val obj = JSONObject().apply {
            put("id", bill.id)
            put("title", bill.title)
            put("amount", bill.amount)
            put("dayOfMonth", bill.dayOfMonth)
            put("isPaidThisMonth", bill.isPaidThisMonth)
        }
        array.put(obj)
    }
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit()
        .putString(KEY_BILLS_JSON, array.toString())
        .apply()
}

fun loadBillsFromPrefs(context: Context): List<RecurringBill> {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .getString(KEY_BILLS_JSON, null) ?: return emptyList()

    return runCatching {
        val array = JSONArray(raw)
        buildList {
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                add(
                    RecurringBill(
                        id = obj.optLong("id", System.currentTimeMillis() + i),
                        title = obj.optString("title", ""),
                        amount = obj.optDouble("amount", 0.0),
                        dayOfMonth = obj.optInt("dayOfMonth", 1).coerceIn(1, 28),
                        isPaidThisMonth = obj.optBoolean("isPaidThisMonth", false)
                    )
                )
            }
        }
    }.getOrDefault(emptyList())
}

fun daysUntilBillingDay(dayOfMonth: Int, today: LocalDate = LocalDate.now()): Long {
    val safeDay = dayOfMonth.coerceIn(1, today.lengthOfMonth())
    var target = today.withDayOfMonth(safeDay)
    if (target.isBefore(today)) {
        val nextMonth = today.plusMonths(1)
        val nextSafeDay = dayOfMonth.coerceIn(1, nextMonth.lengthOfMonth())
        target = nextMonth.withDayOfMonth(nextSafeDay)
    }
    return ChronoUnit.DAYS.between(today, target)
}

fun ensureBillNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            BILL_CHANNEL_ID,
            "Düzenli Harcama Hatırlatıcıları",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Aylık düzenli harcama günleri yaklaştığında bildirim gönderir."
        }
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(channel)
    }
}

fun showBillReminderNotification(context: Context, bill: RecurringBill, daysLeft: Long) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) return
    }

    ensureBillNotificationChannel(context)
    val amountText = "%.0f".format(bill.amount)
    val body = if (daysLeft == 0L) {
        "${bill.title} ($amountText TL) için bugün son gün!"
    } else {
        "${bill.title} ($amountText TL) ödemesine $daysLeft gün kaldı."
    }

    val notification = NotificationCompat.Builder(context, BILL_CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_dialog_info)
        .setContentTitle("Akıllı Harçlık • Harcama Hatırlatıcısı")
        .setContentText(body)
        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
        .setAutoCancel(true)
        .build()

    NotificationManagerCompat.from(context).notify((bill.id % Int.MAX_VALUE).toInt(), notification)
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = BrandSoftBg
                ) {
                    SmartAllowanceScreen()
                }
            }
        }
    }
}

@Composable
fun SmartAllowanceScreen() {
    val context = LocalContext.current
    var totalBudget by remember { mutableStateOf(loadBudgetFromPrefs(context)) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var budgetInput by remember { mutableStateOf("") }

    var expenseTitle by remember { mutableStateOf("") }
    var expenseAmount by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Yemek") }
    val categories = listOf("Yemek", "Ulaşım", "Kahve", "Eğitim", "Düzenli", "Diğer")
    val quickTags = listOf(
        "Kampüs Yemeği" to "Yemek",
        "Akbil / Dolmuş" to "Ulaşım",
        "Filtre Kahve" to "Kahve",
        "Fotokopi / Not" to "Eğitim"
    )

    val expenses = remember {
        mutableStateListOf<Expense>().apply {
            addAll(loadExpensesFromPrefs(context))
        }
    }
    val bills = remember {
        mutableStateListOf<RecurringBill>().apply {
            addAll(loadBillsFromPrefs(context))
        }
    }

    var showAddBillDialog by remember { mutableStateOf(false) }
    var billTitle by remember { mutableStateOf("") }
    var billAmount by remember { mutableStateOf("") }
    var billDay by remember { mutableStateOf("10") }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            var sentCount = 0
            bills.filter { !it.isPaidThisMonth }.forEach { bill ->
                val daysLeft = daysUntilBillingDay(bill.dayOfMonth)
                if (daysLeft <= 3L) {
                    showBillReminderNotification(context, bill, daysLeft)
                    sentCount++
                }
            }
            statusMessage = if (sentCount > 0) {
                "$sentCount yaklaşan harcama için bildirim gönderildi."
            } else {
                "3 gün içinde yaklaşan ödenmemiş harcama yok."
            }
        } else {
            statusMessage = "Bildirim izni verilmedi."
        }
    }

    fun checkAndNotifyUpcomingBills() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                return
            }
        }
        var sentCount = 0
        bills.filter { !it.isPaidThisMonth }.forEach { bill ->
            val daysLeft = daysUntilBillingDay(bill.dayOfMonth)
            if (daysLeft <= 3L) {
                showBillReminderNotification(context, bill, daysLeft)
                sentCount++
            }
        }
        statusMessage = if (sentCount > 0) {
            "$sentCount yaklaşan harcama için bildirim gönderildi."
        } else {
            "3 gün içinde yaklaşan ödenmemiş harcama yok."
        }
    }

    val today = LocalDate.now()
    val zoneId = ZoneId.systemDefault()
    val todaySpent = expenses.filter {
        Instant.ofEpochMilli(it.timestampMillis).atZone(zoneId).toLocalDate() == today
    }.sumOf { it.amount }

    val totalSpent = expenses.sumOf { it.amount }
    val remaining = totalBudget - totalSpent
    val usageRatio = (totalSpent / totalBudget).toFloat().coerceIn(0f, 1f)

    val smartTip = when {
        remaining < 0 -> "Bütçeyi aştın! Bugünlük harcamalara mola ver."
        usageRatio >= 0.8f -> "Kritik eşik: Harçlığın %80'i geçti. Küçük kahveleri kıs."
        usageRatio >= 0.5f -> "Yarıyı geçtin. Kampüs içi seçenekleri değerlendir."
        expenses.isEmpty() -> "Günlük harcamalarını yazmaya başla, ritmini yakala!"
        else -> "Süper gidiyorsun! Bütçe dengen gayet iyi."
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 30.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Akıllı Harçlık",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = BrandTeal
                )
                Text(
                    text = "Öğrenci Günlük Takip Defteri",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF475569)
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0xFFE0F2FE)
            ) {
                Text(
                    text = "Bugün: %.0f TL".format(todaySpent),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF0369A1)
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent)
        ) {
            Column(
                modifier = Modifier
                    .background(
                        Brush.horizontalGradient(listOf(BrandTeal, BrandMint))
                    )
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Kalan Bakiye",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    TextButton(onClick = {
                        budgetInput = if (totalBudget % 1.0 == 0.0) {
                            totalBudget.toInt().toString()
                        } else {
                            totalBudget.toString()
                        }
                        showBudgetDialog = true
                    }) {
                        Text(
                            "Bütçeyi Düzenle",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Text(
                    text = "%.2f TL".format(remaining),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (remaining < 0) Color(0xFFFFE4E6) else Color.White
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { usageRatio },
                    color = if (remaining < 0) Color(0xFFFDE047) else Color.White,
                    trackColor = Color.White.copy(alpha = 0.25f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Toplam: %.0f TL  •  Harcanan: %.2f TL".format(totalBudget, totalSpent),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.92f)
                )
            }
        }

        if (totalSpent > 0.0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        categories.forEach { cat ->
                            val sum = expenses.filter { it.category == cat }.sumOf { it.amount }
                            if (sum > 0.0) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(categoryColor(cat))
                                    )
                                    Text(
                                        "$cat %.0f TL".format(sum),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF334155)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = BrandAmberBg)
        ) {
            Text(
                text = "✨ $smartTip",
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                style = MaterialTheme.typography.bodySmall,
                color = BrandAmberText,
                fontWeight = FontWeight.Medium
            )
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Düzenli Harcamalar", fontWeight = FontWeight.Bold, color = Color(0xFF0F172A))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { showAddBillDialog = true }) {
                            Text("+ Ekle", style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = { checkAndNotifyUpcomingBills() },
                            colors = ButtonDefaults.buttonColors(containerColor = BrandTeal)
                        ) {
                            Text("Bildir", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }

                if (statusMessage != null) {
                    Text(
                        text = statusMessage!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = BrandTeal
                    )
                }

                if (bills.isEmpty()) {
                    Text(
                        text = "Henüz düzenli harcama yok. + Ekle ile istediğin harcamayı girebilirsin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF64748B)
                    )
                }

                bills.forEachIndexed { index, bill ->
                    val daysLeft = daysUntilBillingDay(bill.dayOfMonth)
                    val infoText = when {
                        bill.isPaidThisMonth -> "Ödendi"
                        daysLeft == 0L -> "Bugün son gün!"
                        daysLeft <= 3L -> "$daysLeft gün kaldı (Yaklaşıyor)"
                        else -> "Her ayın ${bill.dayOfMonth}. günü ($daysLeft gün)"
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${bill.title} • %.0f TL".format(bill.amount),
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                infoText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (!bill.isPaidThisMonth && daysLeft <= 3L) {
                                    BrandCoral
                                } else {
                                    Color(0xFF64748B)
                                }
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!bill.isPaidThisMonth) {
                                TextButton(onClick = {
                                    bills[index] = bill.copy(isPaidThisMonth = true)
                                    saveBillsToPrefs(context, bills)
                                    expenses.add(
                                        0,
                                        Expense(
                                            title = bill.title,
                                            category = "Düzenli",
                                            amount = bill.amount
                                        )
                                    )
                                    saveExpensesToPrefs(context, expenses)
                                }) {
                                    Text("Ödendi", style = MaterialTheme.typography.labelSmall, color = BrandTeal)
                                }
                            }
                            TextButton(onClick = {
                                bills.removeAt(index)
                                saveBillsToPrefs(context, bills)
                            }) {
                                Text("Sil", style = MaterialTheme.typography.labelSmall, color = BrandCoral)
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            quickTags.forEach { (label, cat) ->
                FilterChip(
                    selected = false,
                    onClick = {
                        expenseTitle = label
                        selectedCategory = cat
                    },
                    label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(containerColor = Color.White)
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = expenseTitle,
                onValueChange = { expenseTitle = it },
                label = { Text("Bugün ne aldın?") },
                modifier = Modifier.weight(1.5f),
                singleLine = true
            )
            OutlinedTextField(
                value = expenseAmount,
                onValueChange = { expenseAmount = it },
                label = { Text("Tutar (TL)") },
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            categories.forEach { cat ->
                val active = selectedCategory == cat
                FilterChip(
                    selected = active,
                    onClick = { selectedCategory = cat },
                    label = { Text(cat, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = categoryColor(cat).copy(alpha = 0.18f),
                        selectedLabelColor = categoryColor(cat)
                    )
                )
            }
        }

        Button(
            onClick = {
                val amount = expenseAmount.replace(",", ".").toDoubleOrNull()
                if (expenseTitle.isNotBlank() && amount != null && amount > 0) {
                    expenses.add(
                        0,
                        Expense(
                            title = expenseTitle.trim(),
                            category = selectedCategory,
                            amount = amount
                        )
                    )
                    saveExpensesToPrefs(context, expenses)
                    expenseTitle = ""
                    expenseAmount = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = BrandTeal)
        ) {
            Text("Günlük Harcama Ekle", fontWeight = FontWeight.Bold)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(expenses, key = { it.id }) { item ->
                val catColor = categoryColor(item.category)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(catColor)
                            )
                            Column {
                                Text(item.title, fontWeight = FontWeight.SemiBold)
                                Text(
                                    item.category,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = catColor
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "-%.2f TL".format(item.amount),
                                fontWeight = FontWeight.Bold,
                                color = BrandCoral
                            )
                            TextButton(onClick = {
                                expenses.remove(item)
                                saveExpensesToPrefs(context, expenses)
                            }) {
                                Text("Sil", color = Color(0xFF64748B))
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBudgetDialog) {
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("Aylık Bütçeyi Gir") },
            text = {
                OutlinedTextField(
                    value = budgetInput,
                    onValueChange = { budgetInput = it },
                    label = { Text("Toplam Harçlık (TL)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    val parsed = budgetInput.replace(",", ".").toDoubleOrNull()
                    if (parsed != null && parsed > 0.0) {
                        totalBudget = parsed
                        saveBudgetToPrefs(context, parsed)
                        showBudgetDialog = false
                    }
                }) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }

    if (showAddBillDialog) {
        AlertDialog(
            onDismissRequest = { showAddBillDialog = false },
            title = { Text("Düzenli Harcama Ekle") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = billTitle,
                        onValueChange = { billTitle = it },
                        label = { Text("Harcama Adı") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = billAmount,
                        onValueChange = { billAmount = it },
                        label = { Text("Tutar (TL)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = billDay,
                        onValueChange = { billDay = it },
                        label = { Text("Ayın Günü (1-28)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amount = billAmount.replace(",", ".").toDoubleOrNull()
                    val day = billDay.toIntOrNull()?.coerceIn(1, 28)
                    if (billTitle.isNotBlank() && amount != null && amount > 0 && day != null) {
                        bills.add(
                            RecurringBill(
                                title = billTitle.trim(),
                                amount = amount,
                                dayOfMonth = day
                            )
                        )
                        saveBillsToPrefs(context, bills)
                        billTitle = ""
                        billAmount = ""
                        billDay = "10"
                        showAddBillDialog = false
                    }
                }) {
                    Text("Kaydet")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddBillDialog = false }) {
                    Text("İptal")
                }
            }
        )
    }
}
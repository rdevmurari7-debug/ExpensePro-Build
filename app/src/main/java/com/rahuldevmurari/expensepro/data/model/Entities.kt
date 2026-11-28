package com.rahuldevmurari.expensepro.data.model

data class TransactionEntity(
    val id: String,
    val amount: Double,
    val type: String, // "Expense", "Income", "Transfer"
    val category: String,
    val note: String = "",
    val account: String = "Cash", // "Cash", "Bank", "Credit Card"
    val date: String, // "yyyy-MM-dd"
    val scope: String = "personal", // "personal", "shared", "family"
    val tags: String = "",
    val location: String = "",
    val remarks: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class BudgetEntity(
    val id: String,
    val category: String,
    val limit: Double,
    val budgetMonth: String // "yyyy-MM"
)

data class SubscriptionEntity(
    val id: String,
    val name: String,
    val amount: Double,
    val cycleMonths: Int = 1,
    val cycleLabel: String = "Monthly",
    val startDate: String,
    val endDate: String,
    val reminder: Boolean = true,
    val scope: String = "personal"
)

data class LoanEntity(
    val id: String,
    val name: String,
    val type: String,
    val amount: Double,
    val emi: Double,
    val tenureMonths: Int = 12,
    val startDate: String
)

data class UpcomingEntity(
    val id: String,
    val desc: String,
    val amount: Double,
    val dueDate: String,
    val status: String = "Pending" // "Pending", "In Progress", "Expected", "Paid"
)

data class FamilyMember(
    val id: String,
    val name: String,
    val relation: String,
    val phone: String = ""
)

data class AppNotification(
    val id: String,
    val title: String,
    val message: String,
    val type: String, // "sync", "upcoming", "budget", "subscription", "loan"
    val actionScreen: String? = null
)

data class UdhaarPaymentRecord(
    val amount: Double,
    val date: String,
    val note: String = ""
)

data class UdhaarEntry(
    val id: String,
    val personName: String,
    val phone: String = "",
    val amount: Double,
    val type: String, // "GAVE" (You Gave / Paisa Lena Hai), "GOT" (You Got / Paisa Dena Hai)
    val note: String = "",
    val date: String,
    val isSettled: Boolean = false,
    val paidAmount: Double = 0.0,
    val remainingAmount: Double = if (isSettled) 0.0 else (amount - paidAmount).coerceAtLeast(0.0),
    val paymentHistory: List<UdhaarPaymentRecord> = emptyList()
)

data class SavingsGoal(
    val id: String,
    val title: String,
    val emoji: String = "🎯",
    val targetAmount: Double,
    val savedAmount: Double = 0.0,
    val deadline: String = "",
    val colorHex: Long = 0xFF2563EB,
    val planFrequency: String = "",
    val planInstallmentAmount: Double = 0.0
)

data class MonthComparisonPoint(
    val monthLabel: String,
    val yearMonth: String,
    val income: Double,
    val expense: Double
)

data class CategoryComparisonDiff(
    val category: String,
    val currentMonthAmount: Double,
    val previousMonthAmount: Double,
    val diffAmount: Double // positive = spent more, negative = spent less
)

data class QuickTemplate(
    val id: String,
    val title: String,
    val amount: Double,
    val category: String = "📌 Misc / Other",
    val accountType: String = "Cash",
    val icon: String = "☕"
)

data class RecurringEntry(
    val id: String,
    val title: String,
    val amount: Double,
    val type: String = "Expense", // "Expense" (Debit) or "Income" (Credit)
    val category: String = "🏡 Rent & Maint.",
    val account: String = "Bank",
    val dayOfMonth: Int = 1, // 1..28
    val lastPostedMonth: String = "", // "yyyy-MM"
    val isActive: Boolean = true
)

data class FuelLog(
    val id: String,
    val vehicleName: String,
    val odometerKm: Double,
    val fuelQuantity: Double,
    val unit: String = "L", // "L" or "kg"
    val amount: Double,
    val date: String, // "yyyy-MM-dd"
    val transactionId: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

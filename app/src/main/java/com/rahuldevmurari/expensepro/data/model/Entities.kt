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
    val timestamp: Long = System.currentTimeMillis(),
    val receiptLocalFileName: String = "",
    val receiptCloudUrl: String = ""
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
    val scope: String = "personal",
    val brandId: String = "",
    val brandDomain: String = "",
    val category: String = "",
    val planName: String = "",
    val customDays: Int = 0,
    val paymentAccount: String = "Bank",
    val notes: String = "",
    val customLogoLocalPath: String = "",
    val customLogoCloudUrl: String = "",
    val lastPaidDate: String = ""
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
    val timestamp: Long = System.currentTimeMillis(),
    val fuelType: String = "Petrol", // "Petrol", "Diesel", "CNG"
    val previousOdometerKm: Double = 0.0
)

data class WarrantyItem(
    val id: String,
    val productName: String,
    val category: String = "Electronics", // Electronics, Appliance, Vehicle Part, Furniture, Other
    val brandOrStore: String = "",
    val purchaseDate: String, // "yyyy-MM-dd"
    val purchasePrice: Double = 0.0,
    val warrantyDuration: String = "1Y", // 6M, 1Y, 2Y, 3Y, 5Y, CUSTOM
    val expiryDate: String, // "yyyy-MM-dd"
    val serialNumber: String = "",
    val notes: String = "",
    val localImageFileName: String = "", // stored in context.filesDir/warranty_bills/<fileName>
    val timestamp: Long = System.currentTimeMillis(),
    val cloudUrl: String = ""
)

data class InvestmentItem(
    val id: String,
    val name: String,
    val type: String = "SIP / Mutual Fund", // SIP / Mutual Fund, FD, RD, LIC / Insurance, PPF
    val principalAmount: Double, // Principal (FD/One-time) or Installment amount
    val frequency: String = "Monthly", // One-time, Monthly, Quarterly, Half-Yearly, Yearly
    val startDate: String, // "yyyy-MM-dd"
    val nextDueDate: String = "", // "yyyy-MM-dd"
    val maturityDate: String, // "yyyy-MM-dd"
    val expectedReturnPercent: Double = 10.0,
    val policyOrFolioNo: String = "",
    val manualCurrentValue: Double? = null,
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class CreditCardBill(
    val id: String,
    val cardName: String,
    val last4Digits: String = "",
    val statementDate: String = "", // "yyyy-MM-dd"
    val dueDate: String, // "yyyy-MM-dd"
    val billAmount: Double = 0.0,
    val minimumDue: Double = 0.0,
    val notes: String = "",
    val lastPaidDate: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class VehicleDocument(
    val id: String,
    val title: String, // e.g., Swift Dzire / Activa 6G / Rahul DL
    val docType: String = "Insurance", // Insurance, PUC, Service Due, RC, Driving License
    val vehicleOrDocNumber: String = "",
    val expiryDate: String, // "yyyy-MM-dd"
    val providerOrGarage: String = "",
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val localFileName: String = "",
    val mimeType: String = "",
    val cloudUrl: String = ""
)

data class BillSplitParticipant(
    val name: String,
    val phone: String = "",
    val shareAmount: Double = 0.0
)

data class BillSplitEntity(
    val id: String,
    val title: String,
    val totalAmount: Double,
    val paidBy: String = "Me",
    val splitMode: String = "EQUAL", // "EQUAL" or "CUSTOM"
    val participants: List<BillSplitParticipant> = emptyList(),
    val date: String = "",
    val addedToUdhaar: Boolean = false,
    val timestamp: Long = System.currentTimeMillis()
)

data class FamilyGroupMember(
    val uid: String = "",
    val name: String = "",
    val email: String = "",
    val role: String = "Member", // "Owner" or "Member" / "Partner"
    val joinedAt: Long = System.currentTimeMillis()
)

data class FamilyGroup(
    val groupId: String = "",
    val name: String = "My Family",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerEmail: String = "",
    val memberUids: List<String> = emptyList(),
    val members: List<FamilyGroupMember> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

data class FamilyInvite(
    val inviteId: String,
    val groupId: String,
    val groupName: String = "My Family",
    val fromUid: String,
    val fromName: String,
    val fromEmail: String = "",
    val toEmail: String = "",
    val inviteCode: String = "",
    val status: String = "PENDING", // "PENDING", "ACCEPTED", "DECLINED", "CANCELLED"
    val relation: String = "Partner",
    val createdAt: Long = System.currentTimeMillis()
) {
    // Backward-compatible aliases
    val id: String get() = inviteId
    val familyCode: String get() = groupId
    val senderUid: String get() = fromUid
    val senderName: String get() = fromName
    val senderEmail: String get() = fromEmail
    val recipientEmail: String get() = toEmail
    val timestamp: Long get() = createdAt
}

data class PaymentRequest(
    val id: String,
    val userId: String,
    val userEmail: String,
    val userName: String,
    val requestedPlan: String = AdminConfig.PLAN_GOLD,
    val billingCycle: String = "YEARLY", // "MONTHLY" or "YEARLY"
    val amount: Double = 0.0,
    val utrOrRef: String = "",
    val status: String = "PENDING", // "PENDING", "APPROVED", "REJECTED"
    val adminNote: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class PaymentRecord(
    val paymentId: String,
    val userId: String,
    val userEmail: String = "",
    val userName: String = "",
    val planId: String = AdminConfig.PLAN_GOLD,
    val planName: String = "Gold",
    val billingCycle: String = "YEARLY", // "MONTHLY", "YEARLY", "CUSTOM", "LIFETIME"
    val validityDays: Int = 365, // -1 = Lifetime
    val amount: Double = 0.0,
    val paymentDate: Long = System.currentTimeMillis(),
    val paymentMode: String = "UPI", // "UPI", "Cash", "Bank"
    val utrOrRef: String = "",
    val status: String = "PENDING", // "PENDING", "VERIFIED", "REJECTED"
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)


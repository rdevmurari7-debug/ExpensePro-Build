package com.rahuldevmurari.expensepro.data.model

data class CategorySplit(
    val category: String,
    val amount: Double,
    val note: String = ""
)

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
    val receiptCloudUrl: String = "",
    val tripId: String? = null,
    val categorySplits: List<CategorySplit>? = null,
    val isInternalTransfer: Boolean = false,
    val isFamilyShared: Boolean = scope.equals("family", ignoreCase = true) || scope.equals("shared", ignoreCase = true),
    val paidByMember: String = "",
    val splitBetweenMembers: List<String>? = null,
    val splitMode: String = "EQUAL", // "EQUAL" or "EXACT"
    val exactMemberShares: Map<String, Double>? = null,
    val subcategory: String? = null,
    val isReconciled: Boolean = false,
    val deletedAt: Long? = null
) {
    val hasCategorySplits: Boolean
        get() = !categorySplits.isNullOrEmpty()

    val isTransferEntry: Boolean
        get() = type.equals("Transfer", ignoreCase = true) || isInternalTransfer

    val canonicalScope: String
        get() = when {
            scope.equals("business", ignoreCase = true) -> "business"
            scope.equals("family", ignoreCase = true) || scope.equals("shared", ignoreCase = true) || isFamilyShared -> "family"
            else -> "personal"
        }

    val isFamilyScope: Boolean
        get() = canonicalScope == "family"
}

data class BudgetEntity(
    val id: String,
    val category: String,
    val limit: Double,
    val budgetMonth: String, // "yyyy-MM"
    val rolloverEnabled: Boolean = false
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
    val lastPaidDate: String = "",
    val deletedAt: Long? = null
)

data class LoanHistoryEntry(
    val id: String = "",
    val date: String = "", // "yyyy-MM-dd"
    val type: String = "EMI", // "EMI" or "PREPAY"
    val amount: Double = 0.0,
    val principalPortion: Double = 0.0,
    val interestPortion: Double = 0.0,
    val mode: String = "", // "Reduce Tenure" or "Reduce EMI" (for PREPAY)
    val note: String = "",
    val account: String = "Bank",
    val txId: String = ""
)

data class LoanRateChangeEntry(
    val id: String = "",
    val effectiveDate: String = "", // "yyyy-MM-dd"
    val oldRate: Double = 0.0,
    val newRate: Double = 0.0,
    val note: String = ""
)

data class LoanEntity(
    val id: String,
    val name: String,
    val type: String,
    val amount: Double,
    val emi: Double,
    val tenureMonths: Int = 12,
    val startDate: String,
    val bankName: String = "",
    val loanAccountNumber: String = "",
    val remainingPrincipal: Double = amount,
    val interestRatePercent: Double = 0.0,
    val paidEmis: Int = 0,
    val emiDueDay: Int = 1,
    val nextDueDate: String = "",
    val paymentAccount: String = "Bank",
    val reminderEnabled: Boolean = true,
    val autoAdvanceMonthly: Boolean = true,
    val notes: String = "",
    val history: List<LoanHistoryEntry> = emptyList(),
    val rateHistory: List<LoanRateChangeEntry> = emptyList(),
    val manualClosed: Boolean = false,
    val nocLocalFileName: String = "",
    val nocMimeType: String = "",
    val nocCloudUrl: String = "",
    val deletedAt: Long? = null
) {
    val effectiveNextDueDate: String
        get() = nextDueDate.ifBlank { startDate }
    val effectiveRemainingPrincipal: Double
        get() = remainingPrincipal.coerceAtLeast(0.0)
    val remainingTenureMonths: Int
        get() = (tenureMonths - paidEmis).coerceAtLeast(0)
    val isClosed: Boolean
        get() = manualClosed ||
            (tenureMonths > 0 && paidEmis >= tenureMonths && effectiveRemainingPrincipal <= 1.0) ||
            (effectiveRemainingPrincipal <= 0.01 && paidEmis > 0)
}

data class UpcomingEntity(
    val id: String,
    val desc: String,
    val amount: Double,
    val dueDate: String,
    val status: String = "Pending", // "Pending", "In Progress", "Expected", "Paid"
    val category: String = "Bill",
    val account: String = "Bank",
    val frequency: String = "One-Time", // "One-Time", "Monthly", "Yearly"
    val direction: String = "Payable", // "Payable" or "Incoming"
    val notes: String = "",
    val reminderEnabled: Boolean = true,
    val deletedAt: Long? = null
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
    val isActive: Boolean = true,
    val isPaused: Boolean = false,
    val skippedMonths: List<String> = emptyList(), // e.g. ["2026-12"]
    val endDate: String = "", // optional "yyyy-MM-dd"
    val maxOccurrences: Int = 0, // 0 = unlimited
    val occurrencesPosted: Int = 0,
    val isVariableAmount: Boolean = false,
    val nextRunDate: String = "" // optional explicit "yyyy-MM-dd"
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
    val previousOdometerKm: Double = 0.0,
    val isFullTank: Boolean = true,
    val notes: String = ""
)

data class VehicleMaintenanceLog(
    val id: String,
    val vehicleName: String,
    val date: String, // "yyyy-MM-dd"
    val type: String = "Service", // "Service", "Repair", "Tyre", "Battery", "Wash/Accessories"
    val cost: Double = 0.0,
    val odometerKm: Double = 0.0,
    val garage: String = "",
    val notes: String = "",
    val localFileName: String = "",
    val mimeType: String = "image/jpeg",
    val cloudUrl: String = "",
    val linkedTxId: String = "",
    val timestamp: Long = System.currentTimeMillis()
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
    val cloudUrl: String = "",
    val deletedAt: Long? = null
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
    val timestamp: Long = System.currentTimeMillis(),
    val status: String = "Active", // "Active" or "Matured"
    val totalInvested: Double = 0.0,
    val maturityAutoCredit: Boolean = false,
    val targetAccount: String = "Bank",
    val maturedDate: String = "",
    val maturityTxId: String = "",
    val nomineeName: String = "",
    val nomineeRelation: String = "",
    val nomineePhone: String = "",
    val localFileName: String = "",
    val mimeType: String = "image/jpeg",
    val cloudUrl: String = "",
    val deletedAt: Long? = null
)

data class RewardPointEntry(
    val id: String,
    val date: String, // "yyyy-MM-dd"
    val type: String = "EARNED", // "EARNED" or "REDEEMED"
    val points: Double = 0.0,
    val note: String = ""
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
    val timestamp: Long = System.currentTimeMillis(),
    val creditLimit: Double? = null,
    val unbilledSpend: Double? = null,
    val annualFeeAmount: Double = 0.0,
    val feeWaiverTarget: Double = 0.0,
    val waiverYearStart: String = "", // "yyyy-MM-dd"
    val manualYearSpendOffset: Double = 0.0,
    val rewardPointsBalance: Double = 0.0,
    val rewardPointsExpiryDate: String = "", // "yyyy-MM-dd"
    val rewardLog: List<RewardPointEntry> = emptyList(),
    val remainingBalance: Double = 0.0,
    val partialPaidAmount: Double = 0.0,
    val deletedAt: Long? = null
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
    val cloudUrl: String = "",
    val deletedAt: Long? = null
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
    val createdAt: Long = System.currentTimeMillis(),
    val editDeletePolicy: String = "ALL_MEMBERS", // "CREATOR_ONLY" or "ALL_MEMBERS"
    val lastSettledMonth: String = "",
    val lastSettledNote: String = ""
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

data class TripWalletEntity(
    val id: String,
    val title: String,
    val startDate: String = "", // "yyyy-MM-dd"
    val endDate: String = "", // "yyyy-MM-dd"
    val budget: Double = 0.0,
    val peopleCount: Int = 1,
    val notes: String = "",
    val status: String = "Active", // "Active" or "Completed"
    val timestamp: Long = System.currentTimeMillis(),
    val members: List<String> = emptyList(),
    val deletedAt: Long? = null
)

data class ShoppingListItem(
    val id: String,
    val name: String,
    val qty: Double = 1.0,
    val unit: String = "pcs", // "kg", "g", "L", "ml", "pkt", "pcs"
    val estimatedRate: Double = 0.0,
    val isChecked: Boolean = false
) {
    val lineTotal: Double get() = qty * estimatedRate
}

data class ShoppingListEntity(
    val id: String,
    val title: String,
    val monthTag: String = "", // e.g., "2026-12"
    val items: List<ShoppingListItem> = emptyList(),
    val status: String = "Active", // "Active" or "Completed"
    val finalBillAmount: Double = 0.0,
    val expenseTransactionId: String = "",
    val receiptLocalFileName: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    val estimatedTotal: Double get() = items.sumOf { it.lineTotal }
    val checkedTotal: Double get() = items.filter { it.isChecked }.sumOf { it.lineTotal }
    val checkedCount: Int get() = items.count { it.isChecked }
}

data class TariffSlab(
    val uptoUnits: Double? = null, // null = unlimited / remaining units
    val ratePerUnit: Double = 0.0
)

data class UtilityMeterReading(
    val id: String,
    val meterName: String,
    val meterType: String = "Electricity", // "Electricity", "Water", "Gas", "Solar"
    val readingDate: String, // "yyyy-MM-dd"
    val previousReading: Double = 0.0,
    val currentReading: Double = 0.0,
    val unitRate: Double = 0.0,
    val fixedCharge: Double = 0.0,
    val actualBillAmount: Double = 0.0,
    val unitsConsumed: Double = (currentReading - previousReading).coerceAtLeast(0.0),
    // Solar / Net Meter specific fields
    val solarPrevImportReading: Double = 0.0,
    val solarImportReading: Double = 0.0,
    val solarPrevExportReading: Double = 0.0,
    val solarExportReading: Double = 0.0,
    val solarTotalGeneration: Double = 0.0,
    val solarExportCreditRate: Double = 0.0,
    val carryForwardCreditUnits: Double = 0.0,
    val useSlabTariff: Boolean = false,
    val tariffSlabs: List<TariffSlab> = emptyList(),
    val dutyTaxPercent: Double = 0.0,
    val reminderEnabled: Boolean = false,
    val reminderDayOfMonth: Int = 1,
    val notes: String = "",
    val localImageFileName: String = "",
    val cloudUrl: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
) {
    val isSolar: Boolean get() = meterType.equals("Solar", ignoreCase = true)
    val solarImportUnits: Double get() = (solarImportReading - solarPrevImportReading).coerceAtLeast(0.0)
    val solarExportUnits: Double get() = (solarExportReading - solarPrevExportReading).coerceAtLeast(0.0)
    val solarNetUnits: Double get() = solarImportUnits - solarExportUnits
    val solarNetBillableUnits: Double get() = if (isSolar) (solarNetUnits - carryForwardCreditUnits).coerceAtLeast(0.0) else unitsConsumed

    val estimatedBillAmount: Double
        get() {
            val billableUnits = if (isSolar) solarNetBillableUnits else unitsConsumed
            val energyCharge = if (useSlabTariff && tariffSlabs.isNotEmpty() && billableUnits > 0.0) {
                computeSlabEnergyCharge(billableUnits, tariffSlabs, unitRate)
            } else {
                billableUnits * unitRate
            }
            val subTotal = energyCharge + fixedCharge
            val duty = if (dutyTaxPercent > 0.0) subTotal * (dutyTaxPercent / 100.0) else 0.0
            return subTotal + duty
        }

    val solarCarryForwardCredit: Double
        get() = if (isSolar && (solarNetUnits - carryForwardCreditUnits) < 0.0) {
            val creditUnits = -(solarNetUnits - carryForwardCreditUnits)
            val creditRate = if (solarExportCreditRate > 0.0) solarExportCreditRate else unitRate
            creditUnits * creditRate
        } else 0.0

    val effectiveCostPerUnit: Double
        get() {
            val basis = if (actualBillAmount > 0.0) actualBillAmount else estimatedBillAmount
            val units = if (isSolar) solarImportUnits else unitsConsumed
            return if (units > 0.0) basis / units else 0.0
        }

    companion object {
        fun computeSlabEnergyCharge(units: Double, slabs: List<TariffSlab>, fallbackRate: Double): Double {
            if (units <= 0.0) return 0.0
            if (slabs.isEmpty()) return units * fallbackRate
            val sortedFinite = slabs.filter { it.uptoUnits != null && it.uptoUnits > 0.0 }.sortedBy { it.uptoUnits }
            val openEnded = slabs.firstOrNull { it.uptoUnits == null }
            var prevBound = 0.0
            var remaining = units
            var total = 0.0
            for (slab in sortedFinite) {
                if (remaining <= 0.0) break
                val bound = slab.uptoUnits ?: continue
                val slabCapacity = (bound - prevBound).coerceAtLeast(0.0)
                val usedInSlab = remaining.coerceAtMost(slabCapacity)
                total += usedInSlab * slab.ratePerUnit.coerceAtLeast(0.0)
                remaining -= usedInSlab
                prevBound = bound
            }
            if (remaining > 0.0) {
                val tailRate = (openEnded?.ratePerUnit ?: sortedFinite.lastOrNull()?.ratePerUnit ?: fallbackRate).coerceAtLeast(0.0)
                total += remaining * tailRate
            }
            return total
        }
    }
}
data class RefundWatchlistItem(
    val id: String,
    val title: String,
    val platformOrMerchant: String = "",
    val refundType: String = "Order Return", // "Order Return", "Ticket Cancel", "Security Deposit", "Other Refund"
    val amount: Double = 0.0,
    val initiatedDate: String = "", // "yyyy-MM-dd"
    val expectedRefundDate: String = "", // "yyyy-MM-dd"
    val orderOrRefNo: String = "",
    val targetAccount: String = "Bank",
    val status: String = "Pending", // "Pending", "Received", "Disputed / Rejected"
    val receivedAmount: Double = 0.0,
    val receivedDate: String = "",
    val linkedTransactionId: String = "",
    val notes: String = "",
    val localImageFileName: String = "",
    val cloudUrl: String = "",
    val reminderEnabled: Boolean = true,
    val timestamp: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

data class ByajPayment(
    val paymentId: String,
    val date: String, // "yyyy-MM-dd"
    val totalAmount: Double = 0.0,
    val interestPortion: Double = 0.0,
    val principalPortion: Double = 0.0,
    val allocationMode: String = "Interest First", // "Interest First", "Principal Only", "Custom Split"
    val note: String = "",
    val accountId: String = "Cash"
)

data class ByajEntry(
    val id: String,
    val personName: String,
    val phone: String = "",
    val direction: String = "GIVEN", // "GIVEN" (Lena Hai) or "TAKEN" (Dena Hai)
    val principalAmount: Double = 0.0,
    val interestType: String = "Simple", // "Simple" or "Compound"
    val compoundingFrequency: String = "Yearly", // "Monthly", "Quarterly", "Half-Yearly", "Yearly"
    val rate: Double = 0.0,
    val rateBasis: String = "Per Month", // "Per Month" or "Per Annum"
    val startDate: String = "", // "yyyy-MM-dd"
    val dueDate: String = "", // optional review/due date "yyyy-MM-dd"
    val notes: String = "",
    val payments: List<ByajPayment> = emptyList(),
    val reminderEnabled: Boolean = false,
    val timestamp: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

data class SinkingFundItem(
    val id: String,
    val title: String,
    val category: String = "Other", // e.g., School Fees, Festival, Insurance, Tax, Maintenance, Travel, Other
    val targetAmount: Double = 0.0,
    val frequency: String = "Yearly", // "Yearly", "Half-Yearly", "Quarterly"
    val nextDueDate: String = "", // "yyyy-MM-dd"
    val alreadySaved: Double = 0.0,
    val linkedGoalId: String = "",
    val notes: String = "",
    val sourceKey: String = "", // deduplication key for 1-tap import (e.g., "sub:<id>", "inv:<id>", "veh:<id>")
    val timestamp: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

data class MedicalBillItem(
    val id: String,
    val memberName: String,
    val billType: String = "Doctor / OPD", // "Doctor / OPD", "Pharmacy / Medicine", "Lab / Scan", "Hospitalization", "Dental / Eye"
    val clinicOrHospital: String = "",
    val visitDate: String = "", // "yyyy-MM-dd"
    val totalAmount: Double = 0.0,
    val paymentAccount: String = "Bank",
    val notes: String = "",
    val localFileName: String = "",
    val mimeType: String = "image/jpeg",
    val cloudUrl: String = "",
    val hasInsuranceClaim: Boolean = false,
    val insurerName: String = "",
    val policyRefNo: String = "", // non-sensitive policy reference only (no Aadhaar/govt ID)
    val claimId: String = "",
    val claimStatus: String = "Draft", // "Draft", "Submitted", "In Review", "Query Raised", "Settled", "Rejected"
    val claimedAmount: Double = 0.0,
    val settledAmount: Double = 0.0,
    val settlementDate: String = "", // "yyyy-MM-dd"
    val followUpDate: String = "", // "yyyy-MM-dd"
    val reminderEnabled: Boolean = false,
    val linkedTransactionId: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val deletedAt: Long? = null
)

// ============================================================================
// v4.4 PART C: CUSTOM CATEGORIES, AUTO-RULES, CASH TALLY & ADMIN PUSH TEST
// ============================================================================

data class CustomCategoryEntity(
    val id: String,
    val name: String,
    val type: String = "Expense", // "Expense" or "Income"
    val emoji: String = "🏷️",
    val colorHex: Long = 0xFF2563EB,
    val orderIndex: Int = 0,
    val subcategories: List<String> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class CategoryRuleEntity(
    val id: String,
    val keyword: String,
    val category: String,
    val subcategory: String = "",
    val scope: String = "", // "", "personal", "family", "business"
    val account: String = "", // "", "Cash", "Bank", "Credit Card"
    val isActive: Boolean = true,
    val timestamp: Long = System.currentTimeMillis()
)

data class CashTallySnapshot(
    val id: String,
    val date: String, // "yyyy-MM-dd"
    val counts: Map<String, Int> = emptyMap(), // "500" -> 4, "200" -> 3, etc.
    val looseCoins: Double = 0.0,
    val countedTotal: Double = 0.0,
    val appCashBalance: Double = 0.0,
    val difference: Double = 0.0, // countedTotal - appCashBalance
    val notes: String = "",
    val timestamp: Long = System.currentTimeMillis()
)

data class TrashEntryItem(
    val id: String,
    val moduleKey: String,
    val moduleLabel: String,
    val title: String,
    val subtitle: String,
    val amount: Double? = null,
    val deletedAt: Long,
    val storageFileName: String = "",
    val storageModule: String = ""
) {
    fun daysRemaining(nowMs: Long = System.currentTimeMillis()): Int {
        val elapsedDays = ((nowMs - deletedAt).coerceAtLeast(0L) / (24L * 60L * 60L * 1000L)).toInt()
        return (30 - elapsedDays).coerceAtLeast(0)
    }
}

data class AdminPushTestRequest(
    val id: String,
    val targetUid: String,
    val targetEmail: String = "",
    val status: String = "PENDING", // "PENDING", "SENT", "FAILED", "NO_TOKEN"
    val requestedBy: String = "",
    val errorMessage: String = "",
    val timestamp: Long = System.currentTimeMillis()
)



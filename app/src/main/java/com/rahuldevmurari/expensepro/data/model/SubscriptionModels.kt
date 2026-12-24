package com.rahuldevmurari.expensepro.data.model

object AdminConfig {
    const val ADMIN_EMAIL = "rdevmurari7@gmail.com"
    const val PLAN_FREE = "FREE"
    const val PLAN_SILVER = "SILVER"
    const val PLAN_GOLD = "GOLD"

    fun isAdminEmail(email: String?): Boolean {
        return !email.isNullOrBlank() && email.trim().equals(ADMIN_EMAIL, ignoreCase = true)
    }
}

object FeatureKeys {
    const val FAMILY_SYNC = "familySync"
    const val GULLAK = "gullak"
    const val UDHAAR = "udhaar"
    const val BILL_SPLIT = "billSplit"
    const val UNLIMITED_ACCOUNTS = "unlimitedAccounts"
    const val EXPORT_REPORTS = "exportReports"
    const val SMART_FOLDER = "smartFolder"
    const val INVESTMENTS = "investments"
    const val WARRANTY_VAULT = "warrantyVault"
    const val CREDIT_CARD_BILLS = "creditCardBills"
    const val VEHICLE_DOCS = "vehicleDocs"
    const val CA_TAX_REPORT = "caTaxReport"
    const val BILL_OCR = "billOcr"
    const val BANK_STATEMENT_IMPORT = "bankStatementImport"
    const val DUPLICATE_ALERT = "duplicateAlert"
    const val HOME_WIDGET = "homeWidget"
    const val BRAND_LOGO_CATALOG = "brandLogoCatalog"
    const val GLOBAL_SEARCH = "globalSearch"
    const val TRIP_WALLET = "tripWallet"
    const val SHOPPING_CHECKLIST = "shoppingChecklist"
    const val UTILITY_METER_TRACKER = "utilityMeterTracker"
    const val CASHFLOW_FORECAST = "cashflowForecast"
    const val LOAN_PREPAYMENT_CALC = "loanPrepaymentCalc"
    const val REFUND_WATCHLIST = "refundWatchlist"
    const val BYAJ_LEDGER = "byajLedger"
    const val MULTI_CATEGORY_SPLIT = "multiCategorySplit"
    const val CREDIT_CARD_OPTIMIZER = "creditCardOptimizer"
    const val SINKING_FUND_PLANNER = "sinkingFundPlanner"
    const val MEDICAL_BILLS_CLAIMS = "medicalBillsClaims"
    const val TRUE_NET_WORTH = "trueNetWorth"
    const val BUSINESS_SCOPE = "businessScope"
    const val LOAN_ADVANCED_TOOLS = "loanAdvancedTools"
    const val FAMILY_SETTLEMENT = "familySettlement"
    const val TRIP_GROUP_SPLIT = "tripGroupSplit"
    const val INVESTMENT_ANALYTICS = "investmentAnalytics"
    const val CREDIT_CARD_REWARDS = "creditCardRewards"
    const val SOLAR_SLAB_OCR = "solarSlabOcr"
    const val ENCRYPTED_USER_BACKUP = "encryptedUserBackup"
    const val AUTO_CATEGORY_RULES = "autoCategoryRules"
    const val CASH_NOTE_COUNTER = "cashNoteCounter"
    const val BANK_RECONCILIATION = "bankReconciliation"
    const val RECYCLE_BIN_TRASH = "recycleBinTrash"
    const val CUSTOM_CATEGORIES = "customCategories"

    /**
     * Newly introduced v4.2 / v4.3 / v4.4 keys default to enabled when absent from older
     * Firestore `app_config/plans` documents so existing users are never locked out.
     */
    val DEFAULT_ENABLED_WHEN_MISSING = setOf(
        BILL_OCR,
        BANK_STATEMENT_IMPORT,
        DUPLICATE_ALERT,
        HOME_WIDGET,
        BRAND_LOGO_CATALOG,
        GLOBAL_SEARCH,
        TRIP_WALLET,
        SHOPPING_CHECKLIST,
        UTILITY_METER_TRACKER,
        CASHFLOW_FORECAST,
        LOAN_PREPAYMENT_CALC,
        REFUND_WATCHLIST,
        BYAJ_LEDGER,
        MULTI_CATEGORY_SPLIT,
        CREDIT_CARD_OPTIMIZER,
        SINKING_FUND_PLANNER,
        MEDICAL_BILLS_CLAIMS,
        TRUE_NET_WORTH,
        BUSINESS_SCOPE,
        LOAN_ADVANCED_TOOLS,
        FAMILY_SETTLEMENT,
        TRIP_GROUP_SPLIT,
        INVESTMENT_ANALYTICS,
        CREDIT_CARD_REWARDS,
        SOLAR_SLAB_OCR,
        ENCRYPTED_USER_BACKUP,
        AUTO_CATEGORY_RULES,
        CASH_NOTE_COUNTER,
        BANK_RECONCILIATION,
        RECYCLE_BIN_TRASH,
        CUSTOM_CATEGORIES
    )

    val ALL_ORDERED = listOf(
        FAMILY_SYNC,
        GULLAK,
        UDHAAR,
        BILL_SPLIT,
        UNLIMITED_ACCOUNTS,
        EXPORT_REPORTS,
        SMART_FOLDER,
        INVESTMENTS,
        WARRANTY_VAULT,
        CREDIT_CARD_BILLS,
        VEHICLE_DOCS,
        CA_TAX_REPORT,
        BILL_OCR,
        BANK_STATEMENT_IMPORT,
        DUPLICATE_ALERT,
        HOME_WIDGET,
        BRAND_LOGO_CATALOG,
        GLOBAL_SEARCH,
        TRIP_WALLET,
        SHOPPING_CHECKLIST,
        UTILITY_METER_TRACKER,
        CASHFLOW_FORECAST,
        LOAN_PREPAYMENT_CALC,
        REFUND_WATCHLIST,
        BYAJ_LEDGER,
        MULTI_CATEGORY_SPLIT,
        CREDIT_CARD_OPTIMIZER,
        SINKING_FUND_PLANNER,
        MEDICAL_BILLS_CLAIMS,
        TRUE_NET_WORTH,
        BUSINESS_SCOPE,
        LOAN_ADVANCED_TOOLS,
        FAMILY_SETTLEMENT,
        TRIP_GROUP_SPLIT,
        INVESTMENT_ANALYTICS,
        CREDIT_CARD_REWARDS,
        SOLAR_SLAB_OCR,
        ENCRYPTED_USER_BACKUP,
        AUTO_CATEGORY_RULES,
        CASH_NOTE_COUNTER,
        BANK_RECONCILIATION,
        RECYCLE_BIN_TRASH,
        CUSTOM_CATEGORIES
    )

    fun displayLabel(key: String): String = when (key) {
        FAMILY_SYNC -> "Family & Partner Live Sync"
        GULLAK -> "Savings Gullak & Target Plan"
        UDHAAR -> "Udhaar Ledger & WhatsApp UPI"
        BILL_SPLIT -> "Bill Split Calculator"
        UNLIMITED_ACCOUNTS -> "Unlimited Accounts & Wallets"
        EXPORT_REPORTS -> "PDF Passbook & Excel Export"
        SMART_FOLDER -> "Smart Folder Hub"
        INVESTMENTS -> "Investments (SIP/FD/RD/LIC/PPF)"
        WARRANTY_VAULT -> "Bill & Warranty Vault"
        CREDIT_CARD_BILLS -> "Credit Card Bill Tracker"
        VEHICLE_DOCS -> "Vehicle Docs OCR & Mileage"
        CA_TAX_REPORT -> "CA / Tax Financial Year Report"
        BILL_OCR -> "Bill / Receipt OCR Scanner"
        BANK_STATEMENT_IMPORT -> "Bank Statement PDF / CSV Import"
        DUPLICATE_ALERT -> "Duplicate Entry Alert"
        HOME_WIDGET -> "Privacy-Safe Home Widget"
        BRAND_LOGO_CATALOG -> "Subscription Brand Logo Catalog"
        GLOBAL_SEARCH -> "Global Quick Search"
        TRIP_WALLET -> "Trip / Event Wallet"
        SHOPPING_CHECKLIST -> "Monthly Kirana / Shopping Checklist"
        UTILITY_METER_TRACKER -> "Utility & Solar Meter Tracker"
        CASHFLOW_FORECAST -> "30/60-Day Cashflow Forecast"
        LOAN_PREPAYMENT_CALC -> "Loan Prepayment Calculator"
        REFUND_WATCHLIST -> "Return, Refund & Deposit Watchlist"
        BYAJ_LEDGER -> "Byaj / Interest Ledger"
        MULTI_CATEGORY_SPLIT -> "Multi-Category Bill Split"
        CREDIT_CARD_OPTIMIZER -> "Credit Card Utilization & Best Card Advisor"
        SINKING_FUND_PLANNER -> "Sinking Fund Planner"
        MEDICAL_BILLS_CLAIMS -> "Family Medical Bills & Health Claims"
        TRUE_NET_WORTH -> "True Net Worth Overview"
        BUSINESS_SCOPE -> "Business Scope Separation"
        LOAN_ADVANCED_TOOLS -> "Loan Advanced Tools & History"
        FAMILY_SETTLEMENT -> "Family Monthly Settlement"
        TRIP_GROUP_SPLIT -> "Trip Group Split Settlement"
        INVESTMENT_ANALYTICS -> "Investment Gain/Loss & Maturity"
        CREDIT_CARD_REWARDS -> "Credit Card Fee Waiver & Rewards"
        SOLAR_SLAB_OCR -> "Solar Carry-Forward, Slabs & Meter OCR"
        ENCRYPTED_USER_BACKUP -> "Encrypted Local Backup (.epbak) & ZIP"
        AUTO_CATEGORY_RULES -> "Auto-Category Keyword Rules"
        CASH_NOTE_COUNTER -> "Cash Note Counter (Galla Tally)"
        BANK_RECONCILIATION -> "Bank Statement Reconciliation Tick"
        RECYCLE_BIN_TRASH -> "Recycle Bin / Trash (30-Day)"
        CUSTOM_CATEGORIES -> "Custom Categories & Subcategories"
        else -> key
    }
}

data class PlanTierConfig(
    val name: String,
    val monthlyPrice: Double,
    val yearlyPrice: Double,
    val tagline: String
)

/**
 * Dynamic Custom Plan created/edited/reordered/deleted by Admin in `app_config/plans`.
 */
data class CustomPlan(
    val planId: String,
    val name: String,
    val tagline: String = "",
    val monthlyPrice: Double = 0.0,
    val yearlyPrice: Double = 0.0,
    val maxAccounts: Int = -1, // -1 = Unlimited
    val isDefaultFree: Boolean = false,
    val isActive: Boolean = true,
    val orderIndex: Int = 0,
    val features: Map<String, Boolean> = emptyMap()
) {
    fun hasFeature(featureKey: String): Boolean {
        return features[featureKey] ?: (featureKey in FeatureKeys.DEFAULT_ENABLED_WHEN_MISSING)
    }
}

data class AppSubscriptionConfig(
    val plans: List<CustomPlan> = defaultCustomPlans(),
    val free: PlanTierConfig = PlanTierConfig(
        name = "Free",
        monthlyPrice = 0.0,
        yearlyPrice = 0.0,
        tagline = "Essential daily expense & budget tracking"
    ),
    val silver: PlanTierConfig = PlanTierConfig(
        name = "Silver",
        monthlyPrice = 49.0,
        yearlyPrice = 499.0,
        tagline = "Family Sync, Udhaar, Gullak, Bill Split & Exports"
    ),
    val gold: PlanTierConfig = PlanTierConfig(
        name = "Gold",
        monthlyPrice = 99.0,
        yearlyPrice = 899.0,
        tagline = "Everything unlocked + Smart Folder & CA Tax Report"
    ),
    val freeMaxAccounts: Int = 2,
    val featureMatrix: Map<String, List<String>> = defaultFeatureMatrix(),
    val adminUpiId: String = "rdevmurari7@okaxis",
    val adminWhatsAppNumber: String = "",
    val adminQrCloudUrl: String = ""
) {
    fun orderedPlans(): List<CustomPlan> = plans.sortedBy { it.orderIndex }

    fun activePlans(): List<CustomPlan> = orderedPlans().filter { it.isActive }

    fun defaultFreePlan(): CustomPlan {
        return plans.firstOrNull { it.isDefaultFree }
            ?: plans.firstOrNull { it.planId.equals(AdminConfig.PLAN_FREE, ignoreCase = true) }
            ?: defaultCustomPlans().first()
    }

    fun findPlan(planId: String?): CustomPlan? {
        if (planId.isNullOrBlank()) return null
        return plans.firstOrNull { it.planId.equals(planId.trim(), ignoreCase = true) }
    }

    fun tierConfig(planCode: String): PlanTierConfig {
        val custom = findPlan(planCode)
        if (custom != null) {
            return PlanTierConfig(
                name = custom.name,
                monthlyPrice = custom.monthlyPrice,
                yearlyPrice = custom.yearlyPrice,
                tagline = custom.tagline
            )
        }
        return when (planCode.uppercase()) {
            AdminConfig.PLAN_GOLD -> gold
            AdminConfig.PLAN_SILVER -> silver
            else -> free
        }
    }

    fun allowedPlansFor(featureKey: String): List<String> {
        val fromCustom = plans.filter { it.isActive && it.hasFeature(featureKey) }.map { it.planId }
        if (fromCustom.isNotEmpty()) return fromCustom
        return featureMatrix[featureKey] ?: listOf(
            AdminConfig.PLAN_FREE,
            AdminConfig.PLAN_SILVER,
            AdminConfig.PLAN_GOLD
        )
    }

    companion object {
        fun defaultCustomPlans(): List<CustomPlan> = listOf(
            CustomPlan(
                planId = AdminConfig.PLAN_FREE,
                name = "Free",
                tagline = "Essential daily expense & budget tracking",
                monthlyPrice = 0.0,
                yearlyPrice = 0.0,
                maxAccounts = 2,
                isDefaultFree = true,
                isActive = true,
                orderIndex = 0,
                features = linkedMapOf(
                    FeatureKeys.FAMILY_SYNC to false,
                    FeatureKeys.GULLAK to true,
                    FeatureKeys.UDHAAR to true,
                    FeatureKeys.BILL_SPLIT to true,
                    FeatureKeys.UNLIMITED_ACCOUNTS to false,
                    FeatureKeys.EXPORT_REPORTS to false,
                    FeatureKeys.SMART_FOLDER to true,
                    FeatureKeys.INVESTMENTS to false,
                    FeatureKeys.WARRANTY_VAULT to false,
                    FeatureKeys.CREDIT_CARD_BILLS to false,
                    FeatureKeys.VEHICLE_DOCS to false,
                    FeatureKeys.CA_TAX_REPORT to false,
                    FeatureKeys.BILL_OCR to true,
                    FeatureKeys.BANK_STATEMENT_IMPORT to true,
                    FeatureKeys.DUPLICATE_ALERT to true,
                    FeatureKeys.HOME_WIDGET to true,
                    FeatureKeys.BRAND_LOGO_CATALOG to true,
                    FeatureKeys.GLOBAL_SEARCH to true,
                    FeatureKeys.TRIP_WALLET to true,
                    FeatureKeys.SHOPPING_CHECKLIST to true,
                    FeatureKeys.UTILITY_METER_TRACKER to true,
                    FeatureKeys.CASHFLOW_FORECAST to true,
                    FeatureKeys.LOAN_PREPAYMENT_CALC to true,
                    FeatureKeys.REFUND_WATCHLIST to true,
                    FeatureKeys.BYAJ_LEDGER to true,
                    FeatureKeys.MULTI_CATEGORY_SPLIT to true,
                    FeatureKeys.CREDIT_CARD_OPTIMIZER to true,
                    FeatureKeys.SINKING_FUND_PLANNER to true,
                    FeatureKeys.MEDICAL_BILLS_CLAIMS to true
                )
            ),
            CustomPlan(
                planId = AdminConfig.PLAN_SILVER,
                name = "Silver",
                tagline = "Family Sync, Udhaar, Gullak, Bill Split & Exports",
                monthlyPrice = 49.0,
                yearlyPrice = 499.0,
                maxAccounts = -1,
                isDefaultFree = false,
                isActive = true,
                orderIndex = 1,
                features = linkedMapOf(
                    FeatureKeys.FAMILY_SYNC to true,
                    FeatureKeys.GULLAK to true,
                    FeatureKeys.UDHAAR to true,
                    FeatureKeys.BILL_SPLIT to true,
                    FeatureKeys.UNLIMITED_ACCOUNTS to true,
                    FeatureKeys.EXPORT_REPORTS to true,
                    FeatureKeys.SMART_FOLDER to true,
                    FeatureKeys.INVESTMENTS to false,
                    FeatureKeys.WARRANTY_VAULT to false,
                    FeatureKeys.CREDIT_CARD_BILLS to false,
                    FeatureKeys.VEHICLE_DOCS to false,
                    FeatureKeys.CA_TAX_REPORT to false,
                    FeatureKeys.BILL_OCR to true,
                    FeatureKeys.BANK_STATEMENT_IMPORT to true,
                    FeatureKeys.DUPLICATE_ALERT to true,
                    FeatureKeys.HOME_WIDGET to true,
                    FeatureKeys.BRAND_LOGO_CATALOG to true,
                    FeatureKeys.GLOBAL_SEARCH to true,
                    FeatureKeys.TRIP_WALLET to true,
                    FeatureKeys.SHOPPING_CHECKLIST to true,
                    FeatureKeys.UTILITY_METER_TRACKER to true,
                    FeatureKeys.CASHFLOW_FORECAST to true,
                    FeatureKeys.LOAN_PREPAYMENT_CALC to true,
                    FeatureKeys.REFUND_WATCHLIST to true,
                    FeatureKeys.BYAJ_LEDGER to true,
                    FeatureKeys.MULTI_CATEGORY_SPLIT to true,
                    FeatureKeys.CREDIT_CARD_OPTIMIZER to true,
                    FeatureKeys.SINKING_FUND_PLANNER to true,
                    FeatureKeys.MEDICAL_BILLS_CLAIMS to true
                )
            ),
            CustomPlan(
                planId = AdminConfig.PLAN_GOLD,
                name = "Gold",
                tagline = "Everything unlocked + Smart Folder & CA Tax Report",
                monthlyPrice = 99.0,
                yearlyPrice = 899.0,
                maxAccounts = -1,
                isDefaultFree = false,
                isActive = true,
                orderIndex = 2,
                features = FeatureKeys.ALL_ORDERED.associateWith { true }
            )
        )

        fun defaultFeatureMatrix(): Map<String, List<String>> = linkedMapOf(
            FeatureKeys.FAMILY_SYNC to listOf(AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.GULLAK to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.UDHAAR to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.BILL_SPLIT to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.UNLIMITED_ACCOUNTS to listOf(AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.EXPORT_REPORTS to listOf(AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.SMART_FOLDER to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.INVESTMENTS to listOf(AdminConfig.PLAN_GOLD),
            FeatureKeys.WARRANTY_VAULT to listOf(AdminConfig.PLAN_GOLD),
            FeatureKeys.CREDIT_CARD_BILLS to listOf(AdminConfig.PLAN_GOLD),
            FeatureKeys.VEHICLE_DOCS to listOf(AdminConfig.PLAN_GOLD),
            FeatureKeys.CA_TAX_REPORT to listOf(AdminConfig.PLAN_GOLD),
            FeatureKeys.BILL_OCR to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.BANK_STATEMENT_IMPORT to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.DUPLICATE_ALERT to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.HOME_WIDGET to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.BRAND_LOGO_CATALOG to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.GLOBAL_SEARCH to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.TRIP_WALLET to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.SHOPPING_CHECKLIST to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.UTILITY_METER_TRACKER to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.CASHFLOW_FORECAST to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.LOAN_PREPAYMENT_CALC to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.REFUND_WATCHLIST to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.BYAJ_LEDGER to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.MULTI_CATEGORY_SPLIT to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.CREDIT_CARD_OPTIMIZER to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.SINKING_FUND_PLANNER to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD),
            FeatureKeys.MEDICAL_BILLS_CLAIMS to listOf(AdminConfig.PLAN_FREE, AdminConfig.PLAN_SILVER, AdminConfig.PLAN_GOLD)
        )

        fun deriveMatrixFromPlans(plans: List<CustomPlan>): Map<String, List<String>> {
            return FeatureKeys.ALL_ORDERED.associateWith { fk ->
                plans.filter { it.isActive && it.hasFeature(fk) }.map { it.planId }
            }
        }
    }
}

data class UserSubscriptionProfile(
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val planId: String = AdminConfig.PLAN_FREE,
    val planName: String = "Free",
    val expiryTimestamp: Long? = null, // null = Lifetime when paid
    val featureOverrides: Map<String, Boolean> = emptyMap(),
    val lastPaymentDate: Long? = null,
    val lastPaymentAmount: Double = 0.0,
    val updatedAtMs: Long = 0L,
    val appVersion: String = "",
    val appVersionCode: Int = 0,
    val lastActiveAt: Long = 0L,
    val platform: String = "android"
) {
    // Backward-compatible alias
    val plan: String get() = planId

    fun isAdmin(): Boolean = AdminConfig.isAdminEmail(email)

    fun isDefaultFreePlan(config: AppSubscriptionConfig? = null): Boolean {
        val freeId = config?.defaultFreePlan()?.planId ?: AdminConfig.PLAN_FREE
        return planId.isBlank() ||
            planId.equals(AdminConfig.PLAN_FREE, ignoreCase = true) ||
            planId.equals(freeId, ignoreCase = true)
    }

    fun isExpired(nowMs: Long = System.currentTimeMillis(), config: AppSubscriptionConfig? = null): Boolean {
        if (isAdmin()) return false
        if (isDefaultFreePlan(config)) return false
        val exp = expiryTimestamp ?: return false
        return exp < nowMs
    }

    fun isExpiringSoon(nowMs: Long = System.currentTimeMillis(), withinDays: Int = 7, config: AppSubscriptionConfig? = null): Boolean {
        if (isAdmin() || isDefaultFreePlan(config)) return false
        val exp = expiryTimestamp ?: return false
        if (exp < nowMs) return false
        return (exp - nowMs) <= withinDays.toLong() * 24L * 60L * 60L * 1000L
    }

    fun effectivePlan(nowMs: Long = System.currentTimeMillis(), config: AppSubscriptionConfig? = null): String {
        if (isAdmin()) return AdminConfig.PLAN_GOLD
        val freeId = config?.defaultFreePlan()?.planId ?: AdminConfig.PLAN_FREE
        val normalized = planId.trim().ifBlank { freeId }
        if (isDefaultFreePlan(config)) return freeId
        return if (isExpired(nowMs, config)) freeId else normalized
    }

    fun effectivePlanName(nowMs: Long = System.currentTimeMillis(), config: AppSubscriptionConfig? = null): String {
        if (isAdmin()) return "Admin"
        val effId = effectivePlan(nowMs, config)
        return config?.findPlan(effId)?.name
            ?: if (effId.equals(planId, ignoreCase = true) && planName.isNotBlank()) planName else effId
    }

    fun isFeatureAllowed(
        featureKey: String,
        config: AppSubscriptionConfig,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (isAdmin()) return true
        featureOverrides[featureKey]?.let { return it }
        val activePlanId = effectivePlan(nowMs, config)
        val matchedPlan = config.findPlan(activePlanId)
        if (matchedPlan != null) {
            return matchedPlan.hasFeature(featureKey)
        }
        return config.allowedPlansFor(featureKey).any { it.equals(activePlanId, ignoreCase = true) }
    }
}

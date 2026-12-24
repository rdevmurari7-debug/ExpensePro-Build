package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.net.Uri
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.data.model.BillSplitEntity
import com.rahuldevmurari.expensepro.data.model.BillSplitParticipant
import com.rahuldevmurari.expensepro.data.model.BudgetEntity
import com.rahuldevmurari.expensepro.data.model.ByajEntry
import com.rahuldevmurari.expensepro.data.model.ByajPayment
import com.rahuldevmurari.expensepro.data.model.CashTallySnapshot
import com.rahuldevmurari.expensepro.data.model.CategoryRuleEntity
import com.rahuldevmurari.expensepro.data.model.CategorySplit
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.CustomCategoryEntity
import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.data.model.MedicalBillItem
import com.rahuldevmurari.expensepro.data.model.QuickTemplate
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.data.model.RefundWatchlistItem
import com.rahuldevmurari.expensepro.data.model.SavingsGoal
import com.rahuldevmurari.expensepro.data.model.ShoppingListEntity
import com.rahuldevmurari.expensepro.data.model.ShoppingListItem
import com.rahuldevmurari.expensepro.data.model.SinkingFundItem
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.data.model.TripWalletEntity
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.data.model.UdhaarPaymentRecord
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
import com.rahuldevmurari.expensepro.data.model.UtilityMeterReading
import com.rahuldevmurari.expensepro.data.model.VehicleDocument
import com.rahuldevmurari.expensepro.data.model.WarrantyItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupDataBundle(
    val exportedAt: String = "",
    val appVersion: String = BuildConfig.VERSION_NAME,
    val transactions: List<TransactionEntity> = emptyList(),
    val udhaarEntries: List<UdhaarEntry> = emptyList(),
    val quickTemplates: List<QuickTemplate> = emptyList(),
    val savingsGoals: List<SavingsGoal> = emptyList(),
    val fuelLogs: List<FuelLog> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val subscriptions: List<SubscriptionEntity> = emptyList(),
    val loans: List<LoanEntity> = emptyList(),
    val upcomingPayments: List<UpcomingEntity> = emptyList(),
    val recurringEntries: List<RecurringEntry> = emptyList(),
    val warrantyItems: List<WarrantyItem> = emptyList(),
    val investments: List<InvestmentItem> = emptyList(),
    val creditCardBills: List<CreditCardBill> = emptyList(),
    val vehicleDocs: List<VehicleDocument> = emptyList(),
    val billSplits: List<BillSplitEntity> = emptyList(),
    val tripWallets: List<TripWalletEntity> = emptyList(),
    val shoppingLists: List<ShoppingListEntity> = emptyList(),
    val utilityMeters: List<UtilityMeterReading> = emptyList(),
    val refundWatchlist: List<RefundWatchlistItem> = emptyList(),
    val byajEntries: List<ByajEntry> = emptyList(),
    val sinkingFunds: List<SinkingFundItem> = emptyList(),
    val medicalBills: List<MedicalBillItem> = emptyList(),
    val customCategories: List<CustomCategoryEntity> = emptyList(),
    val categoryRules: List<CategoryRuleEntity> = emptyList(),
    val cashTallies: List<CashTallySnapshot> = emptyList()
) {
    val totalItemCount: Int
        get() = transactions.size + udhaarEntries.size + quickTemplates.size +
                savingsGoals.size + fuelLogs.size + budgets.size +
                subscriptions.size + loans.size + upcomingPayments.size + recurringEntries.size +
                warrantyItems.size + investments.size + creditCardBills.size + vehicleDocs.size +
                billSplits.size + tripWallets.size + shoppingLists.size + utilityMeters.size +
                refundWatchlist.size + byajEntries.size + sinkingFunds.size + medicalBills.size +
                customCategories.size + categoryRules.size + cashTallies.size
}

object BackupRestoreManager {

    suspend fun exportBackupToJson(
        context: Context,
        bundle: BackupDataBundle
    ): Result<SavedExportResult> = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
            val fileName = "ExpensePro_Backup_$timestamp.json"
            val jsonText = serializeBundleToJsonString(bundle)
            val cacheFile = File(context.cacheDir, fileName)
            cacheFile.writeText(jsonText, Charsets.UTF_8)
            val saved = ExportStorageHelper.saveToDedicatedFolder(
                context = context,
                sourceFile = cacheFile,
                fileName = fileName,
                mimeType = "application/json"
            )
            Result.success(saved)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun serializeBundleToJsonString(bundle: BackupDataBundle): String {
            val root = JSONObject().apply {
                put("app", "ExpensePro")
                put("schemaVersion", 2)
                put("appVersion", BuildConfig.VERSION_NAME)
                put("exportedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))

                put("transactions", JSONArray().apply {
                    bundle.transactions.forEach { tx ->
                        put(JSONObject().apply {
                            put("id", tx.id)
                            put("amount", tx.amount)
                            put("type", tx.type)
                            put("category", tx.category)
                            put("note", tx.note)
                            put("account", tx.account)
                            put("date", tx.date)
                            put("scope", tx.scope)
                            put("tags", tx.tags)
                            put("location", tx.location)
                            put("remarks", tx.remarks)
                            put("timestamp", tx.timestamp)
                            put("isReconciled", tx.isReconciled)
                            if (!tx.subcategory.isNullOrBlank()) {
                                put("subcategory", tx.subcategory)
                            }
                            if (tx.deletedAt != null) {
                                put("deletedAt", tx.deletedAt)
                            }
                            if (!tx.tripId.isNullOrBlank()) {
                                put("tripId", tx.tripId)
                            }
                            if (!tx.categorySplits.isNullOrEmpty()) {
                                put("categorySplits", JSONArray().apply {
                                    tx.categorySplits.forEach { sp ->
                                        put(JSONObject().apply {
                                            put("category", sp.category)
                                            put("amount", sp.amount)
                                        })
                                    }
                                })
                            }
                        })
                    }
                })

                put("udhaar_entries", JSONArray().apply {
                    bundle.udhaarEntries.forEach { u ->
                        put(JSONObject().apply {
                            put("id", u.id)
                            put("personName", u.personName)
                            put("phone", u.phone)
                            put("amount", u.amount)
                            put("type", u.type)
                            put("note", u.note)
                            put("date", u.date)
                            put("isSettled", u.isSettled)
                            put("paidAmount", u.paidAmount)
                            put("remainingAmount", u.remainingAmount)
                            put("paymentHistory", JSONArray().apply {
                                u.paymentHistory.forEach { rec ->
                                    put(JSONObject().apply {
                                        put("amount", rec.amount)
                                        put("date", rec.date)
                                        put("note", rec.note)
                                    })
                                }
                            })
                        })
                    }
                })

                put("quick_templates", JSONArray().apply {
                    bundle.quickTemplates.forEach { qt ->
                        put(JSONObject().apply {
                            put("id", qt.id)
                            put("title", qt.title)
                            put("amount", qt.amount)
                            put("category", qt.category)
                            put("accountType", qt.accountType)
                            put("icon", qt.icon)
                        })
                    }
                })

                put("savings_goals", JSONArray().apply {
                    bundle.savingsGoals.forEach { g ->
                        put(JSONObject().apply {
                            put("id", g.id)
                            put("title", g.title)
                            put("emoji", g.emoji)
                            put("targetAmount", g.targetAmount)
                            put("savedAmount", g.savedAmount)
                            put("deadline", g.deadline)
                            put("colorHex", g.colorHex)
                        })
                    }
                })

                put("fuel_logs", JSONArray().apply {
                    bundle.fuelLogs.forEach { f ->
                        put(JSONObject().apply {
                            put("id", f.id)
                            put("vehicleName", f.vehicleName)
                            put("fuelType", f.fuelType)
                            put("previousOdometerKm", f.previousOdometerKm)
                            put("odometerKm", f.odometerKm)
                            put("fuelQuantity", f.fuelQuantity)
                            put("unit", f.unit)
                            put("amount", f.amount)
                            put("date", f.date)
                            put("transactionId", f.transactionId)
                            put("timestamp", f.timestamp)
                        })
                    }
                })

                put("budgets", JSONArray().apply {
                    bundle.budgets.forEach { b ->
                        put(JSONObject().apply {
                            put("id", b.id)
                            put("category", b.category)
                            put("limit", b.limit)
                            put("budgetMonth", b.budgetMonth)
                        })
                    }
                })

                put("subscriptions", JSONArray().apply {
                    bundle.subscriptions.forEach { s ->
                        put(JSONObject().apply {
                            put("id", s.id)
                            put("name", s.name)
                            put("amount", s.amount)
                            put("cycleMonths", s.cycleMonths)
                            put("cycleLabel", s.cycleLabel)
                            put("startDate", s.startDate)
                            put("endDate", s.endDate)
                        })
                    }
                })

                put("loans", JSONArray().apply {
                    bundle.loans.forEach { l ->
                        put(JSONObject().apply {
                            put("id", l.id)
                            put("name", l.name)
                            put("type", l.type)
                            put("amount", l.amount)
                            put("emi", l.emi)
                            put("tenureMonths", l.tenureMonths)
                            put("startDate", l.startDate)
                            put("bankName", l.bankName)
                            put("loanAccountNumber", l.loanAccountNumber)
                            put("remainingPrincipal", l.remainingPrincipal)
                            put("interestRatePercent", l.interestRatePercent)
                            put("paidEmis", l.paidEmis)
                            put("emiDueDay", l.emiDueDay)
                            put("nextDueDate", l.nextDueDate)
                            put("paymentAccount", l.paymentAccount)
                            put("reminderEnabled", l.reminderEnabled)
                            put("autoAdvanceMonthly", l.autoAdvanceMonthly)
                            put("notes", l.notes)
                        })
                    }
                })

                put("upcoming_payments", JSONArray().apply {
                    bundle.upcomingPayments.forEach { up ->
                        put(JSONObject().apply {
                            put("id", up.id)
                            put("desc", up.desc)
                            put("amount", up.amount)
                            put("dueDate", up.dueDate)
                            put("status", up.status)
                            put("category", up.category)
                            put("account", up.account)
                            put("frequency", up.frequency)
                            put("direction", up.direction)
                            put("notes", up.notes)
                            put("reminderEnabled", up.reminderEnabled)
                        })
                    }
                })

                put("recurring_entries", JSONArray().apply {
                    bundle.recurringEntries.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id)
                            put("title", r.title)
                            put("amount", r.amount)
                            put("type", r.type)
                            put("category", r.category)
                            put("account", r.account)
                            put("dayOfMonth", r.dayOfMonth)
                            put("lastPostedMonth", r.lastPostedMonth)
                            put("isActive", r.isActive)
                        })
                    }
                })

                put("warranty_vault", JSONArray().apply {
                    bundle.warrantyItems.forEach { w ->
                        put(JSONObject().apply {
                            put("id", w.id)
                            put("productName", w.productName)
                            put("category", w.category)
                            put("brandOrStore", w.brandOrStore)
                            put("purchaseDate", w.purchaseDate)
                            put("purchasePrice", w.purchasePrice)
                            put("warrantyDuration", w.warrantyDuration)
                            put("expiryDate", w.expiryDate)
                            put("serialNumber", w.serialNumber)
                            put("notes", w.notes)
                            put("localImageFileName", w.localImageFileName)
                            put("cloudUrl", w.cloudUrl)
                            put("timestamp", w.timestamp)
                        })
                    }
                })

                put("investments", JSONArray().apply {
                    bundle.investments.forEach { inv ->
                        put(JSONObject().apply {
                            put("id", inv.id)
                            put("name", inv.name)
                            put("type", inv.type)
                            put("principalAmount", inv.principalAmount)
                            put("frequency", inv.frequency)
                            put("startDate", inv.startDate)
                            put("nextDueDate", inv.nextDueDate)
                            put("maturityDate", inv.maturityDate)
                            put("expectedReturnPercent", inv.expectedReturnPercent)
                            put("policyOrFolioNo", inv.policyOrFolioNo)
                            if (inv.manualCurrentValue != null) {
                                put("manualCurrentValue", inv.manualCurrentValue)
                            }
                            put("notes", inv.notes)
                            put("timestamp", inv.timestamp)
                        })
                    }
                })

                put("credit_card_bills", JSONArray().apply {
                    bundle.creditCardBills.forEach { cc ->
                        put(JSONObject().apply {
                            put("id", cc.id)
                            put("cardName", cc.cardName)
                            put("last4Digits", cc.last4Digits)
                            put("statementDate", cc.statementDate)
                            put("dueDate", cc.dueDate)
                            put("billAmount", cc.billAmount)
                            put("minimumDue", cc.minimumDue)
                            put("notes", cc.notes)
                            put("lastPaidDate", cc.lastPaidDate)
                            put("timestamp", cc.timestamp)
                            if (cc.creditLimit != null) {
                                put("creditLimit", cc.creditLimit)
                            }
                            if (cc.unbilledSpend != null) {
                                put("unbilledSpend", cc.unbilledSpend)
                            }
                        })
                    }
                })

                put("vehicle_docs", JSONArray().apply {
                    bundle.vehicleDocs.forEach { v ->
                        put(JSONObject().apply {
                            put("id", v.id)
                            put("title", v.title)
                            put("docType", v.docType)
                            put("vehicleOrDocNumber", v.vehicleOrDocNumber)
                            put("expiryDate", v.expiryDate)
                            put("providerOrGarage", v.providerOrGarage)
                            put("notes", v.notes)
                            put("localFileName", v.localFileName)
                            put("mimeType", v.mimeType)
                            put("cloudUrl", v.cloudUrl)
                            put("timestamp", v.timestamp)
                        })
                    }
                })

                put("bill_splits", JSONArray().apply {
                    bundle.billSplits.forEach { sp ->
                        put(JSONObject().apply {
                            put("id", sp.id)
                            put("title", sp.title)
                            put("totalAmount", sp.totalAmount)
                            put("paidBy", sp.paidBy)
                            put("splitMode", sp.splitMode)
                            put("date", sp.date)
                            put("addedToUdhaar", sp.addedToUdhaar)
                            put("timestamp", sp.timestamp)
                            put("participants", JSONArray().apply {
                                sp.participants.forEach { p ->
                                    put(JSONObject().apply {
                                        put("name", p.name)
                                        put("phone", p.phone)
                                        put("shareAmount", p.shareAmount)
                                    })
                                }
                            })
                        })
                    }
                })

                put("trip_wallets", JSONArray().apply {
                    bundle.tripWallets.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("title", t.title)
                            put("startDate", t.startDate)
                            put("endDate", t.endDate)
                            put("budget", t.budget)
                            put("peopleCount", t.peopleCount)
                            put("notes", t.notes)
                            put("status", t.status)
                            put("timestamp", t.timestamp)
                        })
                    }
                })

                put("shopping_lists", JSONArray().apply {
                    bundle.shoppingLists.forEach { sl ->
                        put(JSONObject().apply {
                            put("id", sl.id)
                            put("title", sl.title)
                            put("monthTag", sl.monthTag)
                            put("status", sl.status)
                            put("finalBillAmount", sl.finalBillAmount)
                            put("expenseTransactionId", sl.expenseTransactionId)
                            put("receiptLocalFileName", sl.receiptLocalFileName)
                            put("timestamp", sl.timestamp)
                            put("items", JSONArray().apply {
                                sl.items.forEach { item ->
                                    put(JSONObject().apply {
                                        put("id", item.id)
                                        put("name", item.name)
                                        put("qty", item.qty)
                                        put("unit", item.unit)
                                        put("estimatedRate", item.estimatedRate)
                                        put("isChecked", item.isChecked)
                                    })
                                }
                            })
                        })
                    }
                })

                put("utility_meters", JSONArray().apply {
                    bundle.utilityMeters.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("meterName", m.meterName)
                            put("meterType", m.meterType)
                            put("readingDate", m.readingDate)
                            put("previousReading", m.previousReading)
                            put("currentReading", m.currentReading)
                            put("unitRate", m.unitRate)
                            put("fixedCharge", m.fixedCharge)
                            put("actualBillAmount", m.actualBillAmount)
                            put("unitsConsumed", m.unitsConsumed)
                            put("solarPrevImportReading", m.solarPrevImportReading)
                            put("solarImportReading", m.solarImportReading)
                            put("solarPrevExportReading", m.solarPrevExportReading)
                            put("solarExportReading", m.solarExportReading)
                            put("solarTotalGeneration", m.solarTotalGeneration)
                            put("solarExportCreditRate", m.solarExportCreditRate)
                            put("reminderEnabled", m.reminderEnabled)
                            put("reminderDayOfMonth", m.reminderDayOfMonth)
                            put("notes", m.notes)
                            put("localImageFileName", m.localImageFileName)
                            put("cloudUrl", m.cloudUrl)
                            put("timestamp", m.timestamp)
                        })
                    }
                })

                put("refund_watchlist", JSONArray().apply {
                    bundle.refundWatchlist.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id)
                            put("title", r.title)
                            put("platformOrMerchant", r.platformOrMerchant)
                            put("refundType", r.refundType)
                            put("amount", r.amount)
                            put("initiatedDate", r.initiatedDate)
                            put("expectedRefundDate", r.expectedRefundDate)
                            put("orderOrRefNo", r.orderOrRefNo)
                            put("targetAccount", r.targetAccount)
                            put("status", r.status)
                            put("receivedAmount", r.receivedAmount)
                            put("receivedDate", r.receivedDate)
                            put("linkedTransactionId", r.linkedTransactionId)
                            put("notes", r.notes)
                            put("localImageFileName", r.localImageFileName)
                            put("cloudUrl", r.cloudUrl)
                            put("reminderEnabled", r.reminderEnabled)
                            put("timestamp", r.timestamp)
                        })
                    }
                })

                put("byaj_ledger", JSONArray().apply {
                    bundle.byajEntries.forEach { b ->
                        put(JSONObject().apply {
                            put("id", b.id)
                            put("personName", b.personName)
                            put("phone", b.phone)
                            put("direction", b.direction)
                            put("principalAmount", b.principalAmount)
                            put("interestType", b.interestType)
                            put("compoundingFrequency", b.compoundingFrequency)
                            put("rate", b.rate)
                            put("rateBasis", b.rateBasis)
                            put("startDate", b.startDate)
                            put("dueDate", b.dueDate)
                            put("notes", b.notes)
                            put("reminderEnabled", b.reminderEnabled)
                            put("timestamp", b.timestamp)
                            put("payments", JSONArray().apply {
                                b.payments.forEach { p ->
                                    put(JSONObject().apply {
                                        put("paymentId", p.paymentId)
                                        put("date", p.date)
                                        put("totalAmount", p.totalAmount)
                                        put("interestPortion", p.interestPortion)
                                        put("principalPortion", p.principalPortion)
                                        put("allocationMode", p.allocationMode)
                                        put("note", p.note)
                                        put("accountId", p.accountId)
                                    })
                                }
                            })
                        })
                    }
                })

                put("sinking_funds", JSONArray().apply {
                    bundle.sinkingFunds.forEach { sf ->
                        put(JSONObject().apply {
                            put("id", sf.id)
                            put("title", sf.title)
                            put("category", sf.category)
                            put("targetAmount", sf.targetAmount)
                            put("frequency", sf.frequency)
                            put("nextDueDate", sf.nextDueDate)
                            put("alreadySaved", sf.alreadySaved)
                            put("linkedGoalId", sf.linkedGoalId)
                            put("notes", sf.notes)
                            put("sourceKey", sf.sourceKey)
                            put("timestamp", sf.timestamp)
                        })
                    }
                })

                put("medical_bills", JSONArray().apply {
                    bundle.medicalBills.forEach { m ->
                        put(JSONObject().apply {
                            put("id", m.id)
                            put("memberName", m.memberName)
                            put("billType", m.billType)
                            put("clinicOrHospital", m.clinicOrHospital)
                            put("visitDate", m.visitDate)
                            put("totalAmount", m.totalAmount)
                            put("paymentAccount", m.paymentAccount)
                            put("notes", m.notes)
                            put("localFileName", m.localFileName)
                            put("mimeType", m.mimeType)
                            put("cloudUrl", m.cloudUrl)
                            put("hasInsuranceClaim", m.hasInsuranceClaim)
                            put("insurerName", m.insurerName)
                            put("policyRefNo", m.policyRefNo)
                            put("claimId", m.claimId)
                            put("claimStatus", m.claimStatus)
                            put("claimedAmount", m.claimedAmount)
                            put("settledAmount", m.settledAmount)
                            put("settlementDate", m.settlementDate)
                            put("followUpDate", m.followUpDate)
                            put("reminderEnabled", m.reminderEnabled)
                            put("linkedTransactionId", m.linkedTransactionId)
                            put("timestamp", m.timestamp)
                        })
                    }
                })

                put("custom_categories", JSONArray().apply {
                    bundle.customCategories.forEach { c ->
                        put(JSONObject().apply {
                            put("id", c.id)
                            put("name", c.name)
                            put("type", c.type)
                            put("emoji", c.emoji)
                            put("colorHex", c.colorHex)
                            put("orderIndex", c.orderIndex)
                            put("subcategories", JSONArray(c.subcategories))
                            put("timestamp", c.timestamp)
                        })
                    }
                })

                put("category_rules", JSONArray().apply {
                    bundle.categoryRules.forEach { r ->
                        put(JSONObject().apply {
                            put("id", r.id)
                            put("keyword", r.keyword)
                            put("category", r.category)
                            put("subcategory", r.subcategory)
                            put("scope", r.scope)
                            put("account", r.account)
                            put("isActive", r.isActive)
                            put("timestamp", r.timestamp)
                        })
                    }
                })

                put("cash_tallies", JSONArray().apply {
                    bundle.cashTallies.forEach { t ->
                        put(JSONObject().apply {
                            put("id", t.id)
                            put("date", t.date)
                            put("counts", JSONObject().apply {
                                t.counts.forEach { (k, v) -> put(k, v) }
                            })
                            put("looseCoins", t.looseCoins)
                            put("countedTotal", t.countedTotal)
                            put("appCashBalance", t.appCashBalance)
                            put("difference", t.difference)
                            put("notes", t.notes)
                            put("timestamp", t.timestamp)
                        })
                    }
                })
            }
            return root.toString(2)
    }

    suspend fun parseBackupFromUri(
        context: Context,
        uri: Uri
    ): Result<BackupDataBundle> = withContext(Dispatchers.IO) {
        try {
            val rawText = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file"))
            parseBundleFromJsonString(rawText)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun parseBundleFromJsonString(rawText: String): Result<BackupDataBundle> {
        return try {
            if (rawText.isBlank()) {
                return Result.failure(IllegalArgumentException("Backup file is empty"))
            }

            val root = JSONObject(rawText)
            val txList = parseTransactions(root.optJSONArray("transactions"))
            val udhaarList = parseUdhaar(root.optJSONArray("udhaar_entries"))
            val templateList = parseTemplates(root.optJSONArray("quick_templates"))
            val goalList = parseGoals(root.optJSONArray("savings_goals"))
            val fuelList = parseFuelLogs(root.optJSONArray("fuel_logs"))
            val budgetList = parseBudgets(root.optJSONArray("budgets"))
            val subList = parseSubscriptions(root.optJSONArray("subscriptions"))
            val loanList = parseLoans(root.optJSONArray("loans"))
            val upcomingList = parseUpcoming(root.optJSONArray("upcoming_payments"))
            val recurringList = parseRecurring(root.optJSONArray("recurring_entries"))
            val warrantyList = parseWarranties(
                root.optJSONArray("warranty_vault") ?: root.optJSONArray("warranty_items")
            )
            val investmentList = parseInvestments(root.optJSONArray("investments"))
            val creditCardList = parseCreditCardBills(root.optJSONArray("credit_card_bills"))
            val vehicleDocList = parseVehicleDocs(root.optJSONArray("vehicle_docs"))
            val billSplitList = parseBillSplits(root.optJSONArray("bill_splits"))
            val tripWalletList = parseTripWallets(root.optJSONArray("trip_wallets"))
            val shoppingListList = parseShoppingLists(root.optJSONArray("shopping_lists"))
            val utilityMeterList = parseUtilityMeters(root.optJSONArray("utility_meters"))
            val refundList = parseRefundWatchlist(root.optJSONArray("refund_watchlist"))
            val byajList = parseByajEntries(root.optJSONArray("byaj_ledger"))
            val sinkingList = parseSinkingFunds(root.optJSONArray("sinking_funds"))
            val medicalList = parseMedicalBills(root.optJSONArray("medical_bills"))
            val customCatList = parseCustomCategories(root.optJSONArray("custom_categories"))
            val ruleList = parseCategoryRules(root.optJSONArray("category_rules"))
            val tallyList = parseCashTallies(root.optJSONArray("cash_tallies"))

            val bundle = BackupDataBundle(
                exportedAt = root.optString("exportedAt", ""),
                appVersion = root.optString("appVersion", ""),
                transactions = txList,
                udhaarEntries = udhaarList,
                quickTemplates = templateList,
                savingsGoals = goalList,
                fuelLogs = fuelList,
                budgets = budgetList,
                subscriptions = subList,
                loans = loanList,
                upcomingPayments = upcomingList,
                recurringEntries = recurringList,
                warrantyItems = warrantyList,
                investments = investmentList,
                creditCardBills = creditCardList,
                vehicleDocs = vehicleDocList,
                billSplits = billSplitList,
                tripWallets = tripWalletList,
                shoppingLists = shoppingListList,
                utilityMeters = utilityMeterList,
                refundWatchlist = refundList,
                byajEntries = byajList,
                sinkingFunds = sinkingList,
                medicalBills = medicalList,
                customCategories = customCatList,
                categoryRules = ruleList,
                cashTallies = tallyList
            )

            if (bundle.totalItemCount == 0 && !root.has("transactions") && !root.has("udhaar_entries")) {
                return Result.failure(IllegalArgumentException("Not a valid ExpensePro backup file"))
            }

            Result.success(bundle)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseTransactions(arr: JSONArray?): List<TransactionEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, TransactionEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "tx_imp_${System.currentTimeMillis()}_$i" }
            val splitsArr = o.optJSONArray("categorySplits")
            val parsedSplits = if (splitsArr != null && splitsArr.length() > 0) {
                buildList {
                    for (j in 0 until splitsArr.length()) {
                        val sObj = splitsArr.optJSONObject(j) ?: continue
                        val sCat = sObj.optString("category", "").trim()
                        val sAmt = sObj.optDouble("amount", 0.0)
                        if (sCat.isNotBlank() && sAmt > 0.0) {
                            add(CategorySplit(category = sCat, amount = sAmt))
                        }
                    }
                }.takeIf { it.isNotEmpty() }
            } else null
            val tripId = o.optString("tripId", "").trim().takeIf { it.isNotBlank() }
            val entity = TransactionEntity(
                id = id,
                amount = o.optDouble("amount", 0.0).coerceAtLeast(0.0),
                type = o.optString("type", "Expense").ifBlank { "Expense" },
                category = o.optString("category", "📌 Misc / Other").ifBlank { "📌 Misc / Other" },
                note = o.optString("note", ""),
                account = o.optString("account", "Cash").ifBlank { "Cash" },
                date = o.optString("date", ""),
                scope = o.optString("scope", "personal").ifBlank { "personal" },
                tags = o.optString("tags", ""),
                location = o.optString("location", ""),
                remarks = o.optString("remarks", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                tripId = tripId,
                categorySplits = parsedSplits,
                subcategory = o.optString("subcategory", "").trim().takeIf { it.isNotBlank() },
                isReconciled = o.optBoolean("isReconciled", false),
                deletedAt = if (o.has("deletedAt") && !o.isNull("deletedAt")) o.optLong("deletedAt") else null
            )
            seen[id] = entity
        }
        return seen.values.toList()
    }

    private fun parseUdhaar(arr: JSONArray?): List<UdhaarEntry> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, UdhaarEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "ud_imp_${System.currentTimeMillis()}_$i" }
            val amount = o.optDouble("amount", 0.0).coerceAtLeast(0.0)
            val isSettled = o.optBoolean("isSettled", false)
            val paid = o.optDouble("paidAmount", if (isSettled) amount else 0.0).coerceAtLeast(0.0)
            val remaining = if (isSettled) 0.0 else o.optDouble("remainingAmount", (amount - paid).coerceAtLeast(0.0)).coerceAtLeast(0.0)
            val historyArr = o.optJSONArray("paymentHistory")
            val history = mutableListOf<UdhaarPaymentRecord>()
            if (historyArr != null) {
                for (j in 0 until historyArr.length()) {
                    val h = historyArr.optJSONObject(j) ?: continue
                    history.add(
                        UdhaarPaymentRecord(
                            amount = h.optDouble("amount", 0.0),
                            date = h.optString("date", ""),
                            note = h.optString("note", "")
                        )
                    )
                }
            }
            val personName = o.optString("personName", "").trim()
            if (personName.isBlank()) continue
            seen[id] = UdhaarEntry(
                id = id,
                personName = personName,
                phone = o.optString("phone", ""),
                amount = amount,
                type = if (o.optString("type", "GAVE") == "GOT") "GOT" else "GAVE",
                note = o.optString("note", ""),
                date = o.optString("date", ""),
                isSettled = isSettled,
                paidAmount = paid,
                remainingAmount = remaining,
                paymentHistory = history
            )
        }
        return seen.values.toList()
    }

    private fun parseTemplates(arr: JSONArray?): List<QuickTemplate> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, QuickTemplate>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "qt_imp_${System.currentTimeMillis()}_$i" }
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            seen[id] = QuickTemplate(
                id = id,
                title = title,
                amount = o.optDouble("amount", 0.0).coerceAtLeast(0.0),
                category = o.optString("category", "📌 Misc / Other"),
                accountType = o.optString("accountType", "Cash"),
                icon = o.optString("icon", "☕")
            )
        }
        return seen.values.toList()
    }

    private fun parseGoals(arr: JSONArray?): List<SavingsGoal> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, SavingsGoal>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "gl_imp_${System.currentTimeMillis()}_$i" }
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            seen[id] = SavingsGoal(
                id = id,
                title = title,
                emoji = o.optString("emoji", "🎯"),
                targetAmount = o.optDouble("targetAmount", 1000.0).coerceAtLeast(1.0),
                savedAmount = o.optDouble("savedAmount", 0.0).coerceAtLeast(0.0),
                deadline = o.optString("deadline", ""),
                colorHex = o.optLong("colorHex", 0xFF2563EB)
            )
        }
        return seen.values.toList()
    }

    private fun parseFuelLogs(arr: JSONArray?): List<FuelLog> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, FuelLog>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "fuel_imp_${System.currentTimeMillis()}_$i" }
            val vehicle = o.optString("vehicleName", "").trim()
            if (vehicle.isBlank()) continue
            seen[id] = FuelLog(
                id = id,
                vehicleName = vehicle,
                odometerKm = o.optDouble("odometerKm", 0.0).coerceAtLeast(0.0),
                fuelQuantity = o.optDouble("fuelQuantity", 1.0).coerceAtLeast(0.01),
                unit = if (o.optString("unit", "L").equals("kg", ignoreCase = true)) "kg" else "L",
                amount = o.optDouble("amount", 0.0).coerceAtLeast(0.0),
                date = o.optString("date", ""),
                transactionId = o.optString("transactionId", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                fuelType = o.optString("fuelType", "Petrol").ifBlank { "Petrol" },
                previousOdometerKm = o.optDouble("previousOdometerKm", 0.0).coerceAtLeast(0.0)
            )
        }
        return seen.values.toList()
    }

    private fun parseBudgets(arr: JSONArray?): List<BudgetEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, BudgetEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "bg_imp_${System.currentTimeMillis()}_$i" }
            seen[id] = BudgetEntity(
                id = id,
                category = o.optString("category", ""),
                limit = o.optDouble("limit", 0.0).coerceAtLeast(0.0),
                budgetMonth = o.optString("budgetMonth", "")
            )
        }
        return seen.values.toList()
    }

    private fun parseSubscriptions(arr: JSONArray?): List<SubscriptionEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, SubscriptionEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "sub_imp_${System.currentTimeMillis()}_$i" }
            seen[id] = SubscriptionEntity(
                id = id,
                name = o.optString("name", ""),
                amount = o.optDouble("amount", 0.0),
                cycleMonths = o.optInt("cycleMonths", 1),
                cycleLabel = o.optString("cycleLabel", "Monthly"),
                startDate = o.optString("startDate", ""),
                endDate = o.optString("endDate", ""),
                reminder = o.optBoolean("reminder", true),
                brandId = o.optString("brandId", ""),
                brandDomain = o.optString("brandDomain", ""),
                category = o.optString("category", ""),
                planName = o.optString("planName", ""),
                customDays = o.optInt("customDays", 0),
                paymentAccount = o.optString("paymentAccount", "Bank").ifBlank { "Bank" },
                notes = o.optString("notes", ""),
                customLogoLocalPath = o.optString("customLogoLocalPath", ""),
                customLogoCloudUrl = o.optString("customLogoCloudUrl", ""),
                lastPaidDate = o.optString("lastPaidDate", "")
            )
        }
        return seen.values.toList()
    }

    private fun parseLoans(arr: JSONArray?): List<LoanEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, LoanEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "ln_imp_${System.currentTimeMillis()}_$i" }
            val totalAmt = o.optDouble("amount", 0.0)
            val startStr = o.optString("startDate", "")
            val nextStr = o.optString("nextDueDate", "").ifBlank { startStr }
            seen[id] = LoanEntity(
                id = id,
                name = o.optString("name", ""),
                type = o.optString("type", "Personal Loan"),
                amount = totalAmt,
                emi = o.optDouble("emi", 0.0),
                tenureMonths = o.optInt("tenureMonths", 12),
                startDate = startStr,
                bankName = o.optString("bankName", ""),
                loanAccountNumber = o.optString("loanAccountNumber", ""),
                remainingPrincipal = if (o.has("remainingPrincipal")) o.optDouble("remainingPrincipal", totalAmt) else totalAmt,
                interestRatePercent = o.optDouble("interestRatePercent", 0.0),
                paidEmis = o.optInt("paidEmis", 0),
                emiDueDay = o.optInt("emiDueDay", 1).coerceIn(1, 31),
                nextDueDate = nextStr,
                paymentAccount = o.optString("paymentAccount", "Bank").ifBlank { "Bank" },
                reminderEnabled = if (o.has("reminderEnabled")) o.optBoolean("reminderEnabled", true) else true,
                autoAdvanceMonthly = if (o.has("autoAdvanceMonthly")) o.optBoolean("autoAdvanceMonthly", true) else true,
                notes = o.optString("notes", "")
            )
        }
        return seen.values.toList()
    }

    private fun parseUpcoming(arr: JSONArray?): List<UpcomingEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, UpcomingEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "up_imp_${System.currentTimeMillis()}_$i" }
            val rawStatus = o.optString("status", "Pending")
            seen[id] = UpcomingEntity(
                id = id,
                desc = o.optString("desc", ""),
                amount = o.optDouble("amount", 0.0),
                dueDate = o.optString("dueDate", ""),
                status = rawStatus,
                category = o.optString("category", "Bill").ifBlank { "Bill" },
                account = o.optString("account", "Bank").ifBlank { "Bank" },
                frequency = o.optString("frequency", "One-Time").ifBlank { "One-Time" },
                direction = o.optString("direction", "").ifBlank {
                    if (rawStatus.equals("Expected", ignoreCase = true)) "Incoming" else "Payable"
                },
                notes = o.optString("notes", ""),
                reminderEnabled = if (o.has("reminderEnabled")) o.optBoolean("reminderEnabled", true) else true
            )
        }
        return seen.values.toList()
    }

    private fun parseRecurring(arr: JSONArray?): List<RecurringEntry> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, RecurringEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "rec_imp_${System.currentTimeMillis()}_$i" }
            seen[id] = RecurringEntry(
                id = id,
                title = o.optString("title", ""),
                amount = o.optDouble("amount", 0.0),
                type = o.optString("type", "Expense"),
                category = o.optString("category", "🏡 Rent & Maint."),
                account = o.optString("account", "Bank"),
                dayOfMonth = o.optInt("dayOfMonth", 1),
                lastPostedMonth = o.optString("lastPostedMonth", ""),
                isActive = o.optBoolean("isActive", true)
            )
        }
        return seen.values.toList()
    }

    private fun parseWarranties(arr: JSONArray?): List<WarrantyItem> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, WarrantyItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "war_imp_${System.currentTimeMillis()}_$i" }
            val productName = o.optString("productName", "").trim()
            val expiryDate = o.optString("expiryDate", "").trim()
            if (productName.isBlank() || expiryDate.isBlank()) continue
            seen[id] = WarrantyItem(
                id = id,
                productName = productName,
                category = o.optString("category", WarrantyVaultHelper.CATEGORY_ELECTRONICS),
                brandOrStore = o.optString("brandOrStore", ""),
                purchaseDate = o.optString("purchaseDate", expiryDate),
                purchasePrice = o.optDouble("purchasePrice", 0.0).coerceAtLeast(0.0),
                warrantyDuration = o.optString("warrantyDuration", WarrantyVaultHelper.DURATION_1Y),
                expiryDate = expiryDate,
                serialNumber = o.optString("serialNumber", ""),
                notes = o.optString("notes", ""),
                localImageFileName = o.optString("localImageFileName", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                cloudUrl = o.optString("cloudUrl", "")
            )
        }
        return seen.values.toList()
    }

    private fun parseInvestments(arr: JSONArray?): List<InvestmentItem> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, InvestmentItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "inv_imp_${System.currentTimeMillis()}_$i" }
            val name = o.optString("name", "").trim()
            if (name.isBlank()) continue
            val manualVal = if (o.has("manualCurrentValue") && !o.isNull("manualCurrentValue")) {
                o.optDouble("manualCurrentValue", 0.0).takeIf { it > 0.0 }
            } else null
            seen[id] = InvestmentItem(
                id = id,
                name = name,
                type = o.optString("type", SmartFoldersHelper.INV_TYPE_SIP),
                principalAmount = o.optDouble("principalAmount", 0.0).coerceAtLeast(0.0),
                frequency = o.optString("frequency", SmartFoldersHelper.FREQ_MONTHLY),
                startDate = o.optString("startDate", WarrantyVaultHelper.todayIsoDate()),
                nextDueDate = o.optString("nextDueDate", ""),
                maturityDate = o.optString("maturityDate", WarrantyVaultHelper.todayIsoDate()),
                expectedReturnPercent = o.optDouble("expectedReturnPercent", 10.0).coerceIn(0.0, 100.0),
                policyOrFolioNo = o.optString("policyOrFolioNo", ""),
                manualCurrentValue = manualVal,
                notes = o.optString("notes", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseCreditCardBills(arr: JSONArray?): List<CreditCardBill> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, CreditCardBill>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "cc_imp_${System.currentTimeMillis()}_$i" }
            val cardName = o.optString("cardName", "").trim()
            val dueDate = o.optString("dueDate", "").trim()
            if (cardName.isBlank() || dueDate.isBlank()) continue
            seen[id] = CreditCardBill(
                id = id,
                cardName = cardName,
                last4Digits = o.optString("last4Digits", ""),
                statementDate = o.optString("statementDate", ""),
                dueDate = dueDate,
                billAmount = o.optDouble("billAmount", 0.0).coerceAtLeast(0.0),
                minimumDue = o.optDouble("minimumDue", 0.0).coerceAtLeast(0.0),
                notes = o.optString("notes", ""),
                lastPaidDate = o.optString("lastPaidDate", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                creditLimit = if (o.has("creditLimit") && !o.isNull("creditLimit")) o.optDouble("creditLimit", 0.0).takeIf { it > 0.0 } else null,
                unbilledSpend = if (o.has("unbilledSpend") && !o.isNull("unbilledSpend")) o.optDouble("unbilledSpend", 0.0).takeIf { it >= 0.0 } else null
            )
        }
        return seen.values.toList()
    }

    private fun parseVehicleDocs(arr: JSONArray?): List<VehicleDocument> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, VehicleDocument>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "vdoc_imp_${System.currentTimeMillis()}_$i" }
            val title = o.optString("title", "").trim()
            val expiryDate = o.optString("expiryDate", "").trim()
            if (title.isBlank() || expiryDate.isBlank()) continue
            seen[id] = VehicleDocument(
                id = id,
                title = title,
                docType = o.optString("docType", SmartFoldersHelper.DOC_TYPE_INSURANCE),
                vehicleOrDocNumber = o.optString("vehicleOrDocNumber", ""),
                expiryDate = expiryDate,
                providerOrGarage = o.optString("providerOrGarage", ""),
                notes = o.optString("notes", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis()),
                localFileName = o.optString("localFileName", ""),
                mimeType = o.optString("mimeType", ""),
                cloudUrl = o.optString("cloudUrl", "")
            )
        }
        return seen.values.toList()
    }

    private fun parseBillSplits(arr: JSONArray?): List<BillSplitEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, BillSplitEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "split_imp_${System.currentTimeMillis()}_$i" }
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            val partsArr = o.optJSONArray("participants")
            val parts = mutableListOf<BillSplitParticipant>()
            if (partsArr != null) {
                for (j in 0 until partsArr.length()) {
                    val p = partsArr.optJSONObject(j) ?: continue
                    val pName = p.optString("name", "").trim()
                    if (pName.isNotBlank()) {
                        parts.add(
                            BillSplitParticipant(
                                name = pName,
                                phone = p.optString("phone", ""),
                                shareAmount = p.optDouble("shareAmount", 0.0).coerceAtLeast(0.0)
                            )
                        )
                    }
                }
            }
            seen[id] = BillSplitEntity(
                id = id,
                title = title,
                totalAmount = o.optDouble("totalAmount", 0.0).coerceAtLeast(0.0),
                paidBy = o.optString("paidBy", "Me"),
                splitMode = o.optString("splitMode", "EQUAL"),
                participants = parts,
                date = o.optString("date", ""),
                addedToUdhaar = o.optBoolean("addedToUdhaar", false),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseTripWallets(arr: JSONArray?): List<TripWalletEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, TripWalletEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "trip_imp_${System.currentTimeMillis()}_$i" }
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            seen[id] = TripWalletEntity(
                id = id,
                title = title,
                startDate = o.optString("startDate", ""),
                endDate = o.optString("endDate", ""),
                budget = o.optDouble("budget", 0.0).coerceAtLeast(0.0),
                peopleCount = o.optInt("peopleCount", 1).coerceAtLeast(1),
                notes = o.optString("notes", ""),
                status = o.optString("status", "Active").ifBlank { "Active" },
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseShoppingLists(arr: JSONArray?): List<ShoppingListEntity> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, ShoppingListEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "shop_imp_${System.currentTimeMillis()}_$i" }
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            val itemsArr = o.optJSONArray("items")
            val parsedItems = mutableListOf<ShoppingListItem>()
            if (itemsArr != null) {
                for (j in 0 until itemsArr.length()) {
                    val itObj = itemsArr.optJSONObject(j) ?: continue
                    val name = itObj.optString("name", "").trim()
                    if (name.isBlank()) continue
                    parsedItems.add(
                        ShoppingListItem(
                            id = itObj.optString("id", "item_${i}_$j"),
                            name = name,
                            qty = itObj.optDouble("qty", 1.0).coerceAtLeast(0.0),
                            unit = itObj.optString("unit", "pcs").ifBlank { "pcs" },
                            estimatedRate = itObj.optDouble("estimatedRate", 0.0).coerceAtLeast(0.0),
                            isChecked = itObj.optBoolean("isChecked", false)
                        )
                    )
                }
            }
            seen[id] = ShoppingListEntity(
                id = id,
                title = title,
                monthTag = o.optString("monthTag", ""),
                items = parsedItems,
                status = o.optString("status", "Active").ifBlank { "Active" },
                finalBillAmount = o.optDouble("finalBillAmount", 0.0).coerceAtLeast(0.0),
                expenseTransactionId = o.optString("expenseTransactionId", ""),
                receiptLocalFileName = o.optString("receiptLocalFileName", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseUtilityMeters(arr: JSONArray?): List<UtilityMeterReading> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, UtilityMeterReading>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "meter_imp_${System.currentTimeMillis()}_$i" }
            val meterName = o.optString("meterName", "").trim()
            val readingDate = o.optString("readingDate", "").trim()
            if (meterName.isBlank() || readingDate.isBlank()) continue
            val prev = o.optDouble("previousReading", 0.0).coerceAtLeast(0.0)
            val curr = o.optDouble("currentReading", 0.0).coerceAtLeast(0.0)
            seen[id] = UtilityMeterReading(
                id = id,
                meterName = meterName,
                meterType = o.optString("meterType", "Electricity").ifBlank { "Electricity" },
                readingDate = readingDate,
                previousReading = prev,
                currentReading = curr,
                unitRate = o.optDouble("unitRate", 0.0).coerceAtLeast(0.0),
                fixedCharge = o.optDouble("fixedCharge", 0.0).coerceAtLeast(0.0),
                actualBillAmount = o.optDouble("actualBillAmount", 0.0).coerceAtLeast(0.0),
                unitsConsumed = o.optDouble("unitsConsumed", (curr - prev).coerceAtLeast(0.0)).coerceAtLeast(0.0),
                solarPrevImportReading = o.optDouble("solarPrevImportReading", 0.0).coerceAtLeast(0.0),
                solarImportReading = o.optDouble("solarImportReading", 0.0).coerceAtLeast(0.0),
                solarPrevExportReading = o.optDouble("solarPrevExportReading", 0.0).coerceAtLeast(0.0),
                solarExportReading = o.optDouble("solarExportReading", 0.0).coerceAtLeast(0.0),
                solarTotalGeneration = o.optDouble("solarTotalGeneration", 0.0).coerceAtLeast(0.0),
                solarExportCreditRate = o.optDouble("solarExportCreditRate", 0.0).coerceAtLeast(0.0),
                reminderEnabled = o.optBoolean("reminderEnabled", false),
                reminderDayOfMonth = o.optInt("reminderDayOfMonth", 1).coerceIn(1, 28),
                notes = o.optString("notes", ""),
                localImageFileName = o.optString("localImageFileName", ""),
                cloudUrl = o.optString("cloudUrl", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseRefundWatchlist(arr: JSONArray?): List<RefundWatchlistItem> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, RefundWatchlistItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "ref_imp_${System.currentTimeMillis()}_$i" }
            val title = o.optString("title", "").trim()
            if (title.isBlank()) continue
            seen[id] = RefundWatchlistItem(
                id = id,
                title = title,
                platformOrMerchant = o.optString("platformOrMerchant", ""),
                refundType = o.optString("refundType", "Order Return").ifBlank { "Order Return" },
                amount = o.optDouble("amount", 0.0).coerceAtLeast(0.0),
                initiatedDate = o.optString("initiatedDate", ""),
                expectedRefundDate = o.optString("expectedRefundDate", ""),
                orderOrRefNo = o.optString("orderOrRefNo", ""),
                targetAccount = o.optString("targetAccount", "Bank").ifBlank { "Bank" },
                status = o.optString("status", "Pending").ifBlank { "Pending" },
                receivedAmount = o.optDouble("receivedAmount", 0.0).coerceAtLeast(0.0),
                receivedDate = o.optString("receivedDate", ""),
                linkedTransactionId = o.optString("linkedTransactionId", ""),
                notes = o.optString("notes", ""),
                localImageFileName = o.optString("localImageFileName", ""),
                cloudUrl = o.optString("cloudUrl", ""),
                reminderEnabled = o.optBoolean("reminderEnabled", true),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseByajEntries(arr: JSONArray?): List<ByajEntry> {
        if (arr == null) return emptyList()
        val seen = LinkedHashMap<String, ByajEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id", "").trim().ifBlank { "byaj_imp_${System.currentTimeMillis()}_$i" }
            val personName = o.optString("personName", "").trim()
            if (personName.isBlank()) continue
            val paymentsArr = o.optJSONArray("payments")
            val payments = mutableListOf<ByajPayment>()
            if (paymentsArr != null) {
                for (j in 0 until paymentsArr.length()) {
                    val p = paymentsArr.optJSONObject(j) ?: continue
                    payments.add(
                        ByajPayment(
                            paymentId = p.optString("paymentId", "bp_${i}_$j"),
                            date = p.optString("date", ""),
                            totalAmount = p.optDouble("totalAmount", 0.0).coerceAtLeast(0.0),
                            interestPortion = p.optDouble("interestPortion", 0.0).coerceAtLeast(0.0),
                            principalPortion = p.optDouble("principalPortion", 0.0).coerceAtLeast(0.0),
                            allocationMode = p.optString("allocationMode", "Interest First").ifBlank { "Interest First" },
                            note = p.optString("note", ""),
                            accountId = p.optString("accountId", "Cash").ifBlank { "Cash" }
                        )
                    )
                }
            }
            seen[id] = ByajEntry(
                id = id,
                personName = personName,
                phone = o.optString("phone", ""),
                direction = o.optString("direction", "GIVEN").ifBlank { "GIVEN" },
                principalAmount = o.optDouble("principalAmount", 0.0).coerceAtLeast(0.0),
                interestType = o.optString("interestType", "Simple").ifBlank { "Simple" },
                compoundingFrequency = o.optString("compoundingFrequency", "Yearly").ifBlank { "Yearly" },
                rate = o.optDouble("rate", 0.0).coerceAtLeast(0.0),
                rateBasis = o.optString("rateBasis", "Per Month").ifBlank { "Per Month" },
                startDate = o.optString("startDate", ""),
                dueDate = o.optString("dueDate", ""),
                notes = o.optString("notes", ""),
                payments = payments,
                reminderEnabled = o.optBoolean("reminderEnabled", false),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseSinkingFunds(arr: JSONArray?): List<SinkingFundItem> {
        if (arr == null) return emptyList()
        val seen = linkedMapOf<String, SinkingFundItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim().ifBlank { continue }
            val title = o.optString("title").trim().ifBlank { continue }
            seen[id] = SinkingFundItem(
                id = id,
                title = title,
                category = o.optString("category", "Other").ifBlank { "Other" },
                targetAmount = o.optDouble("targetAmount", 0.0).coerceAtLeast(0.0),
                frequency = o.optString("frequency", "Yearly").ifBlank { "Yearly" },
                nextDueDate = o.optString("nextDueDate", ""),
                alreadySaved = o.optDouble("alreadySaved", 0.0).coerceAtLeast(0.0),
                linkedGoalId = o.optString("linkedGoalId", ""),
                notes = o.optString("notes", ""),
                sourceKey = o.optString("sourceKey", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseMedicalBills(arr: JSONArray?): List<MedicalBillItem> {
        if (arr == null) return emptyList()
        val seen = linkedMapOf<String, MedicalBillItem>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim().ifBlank { continue }
            val memberName = o.optString("memberName").trim().ifBlank { continue }
            seen[id] = MedicalBillItem(
                id = id,
                memberName = memberName,
                billType = o.optString("billType", "Doctor / OPD").ifBlank { "Doctor / OPD" },
                clinicOrHospital = o.optString("clinicOrHospital", ""),
                visitDate = o.optString("visitDate", ""),
                totalAmount = o.optDouble("totalAmount", 0.0).coerceAtLeast(0.0),
                paymentAccount = o.optString("paymentAccount", "Bank").ifBlank { "Bank" },
                notes = o.optString("notes", ""),
                localFileName = o.optString("localFileName", ""),
                mimeType = o.optString("mimeType", "image/jpeg").ifBlank { "image/jpeg" },
                cloudUrl = o.optString("cloudUrl", ""),
                hasInsuranceClaim = o.optBoolean("hasInsuranceClaim", false),
                insurerName = o.optString("insurerName", ""),
                policyRefNo = o.optString("policyRefNo", ""),
                claimId = o.optString("claimId", ""),
                claimStatus = o.optString("claimStatus", "Draft").ifBlank { "Draft" },
                claimedAmount = o.optDouble("claimedAmount", 0.0).coerceAtLeast(0.0),
                settledAmount = o.optDouble("settledAmount", 0.0).coerceAtLeast(0.0),
                settlementDate = o.optString("settlementDate", ""),
                followUpDate = o.optString("followUpDate", ""),
                reminderEnabled = o.optBoolean("reminderEnabled", false),
                linkedTransactionId = o.optString("linkedTransactionId", ""),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseCustomCategories(arr: JSONArray?): List<CustomCategoryEntity> {
        if (arr == null) return emptyList()
        val seen = linkedMapOf<String, CustomCategoryEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim().ifBlank { continue }
            val name = o.optString("name").trim().ifBlank { continue }
            val subsArr = o.optJSONArray("subcategories")
            val subs = buildList {
                if (subsArr != null) {
                    for (j in 0 until subsArr.length()) {
                        val s = subsArr.optString(j).trim()
                        if (s.isNotBlank()) add(s)
                    }
                }
            }
            seen[id] = CustomCategoryEntity(
                id = id,
                name = name,
                type = o.optString("type", "Expense").ifBlank { "Expense" },
                emoji = o.optString("emoji", "🏷️").ifBlank { "🏷️" },
                colorHex = o.optLong("colorHex", 0xFF2563EB),
                orderIndex = o.optInt("orderIndex", o.optInt("sortOrder", i)),
                subcategories = subs,
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseCategoryRules(arr: JSONArray?): List<CategoryRuleEntity> {
        if (arr == null) return emptyList()
        val seen = linkedMapOf<String, CategoryRuleEntity>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim().ifBlank { continue }
            val keyword = o.optString("keyword").trim().ifBlank { continue }
            val category = o.optString("category").trim().ifBlank { continue }
            seen[id] = CategoryRuleEntity(
                id = id,
                keyword = keyword,
                category = category,
                subcategory = o.optString("subcategory", ""),
                scope = o.optString("scope", ""),
                account = o.optString("account", ""),
                isActive = o.optBoolean("isActive", true),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }

    private fun parseCashTallies(arr: JSONArray?): List<CashTallySnapshot> {
        if (arr == null) return emptyList()
        val seen = linkedMapOf<String, CashTallySnapshot>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val id = o.optString("id").trim().ifBlank { continue }
            val countsObj = o.optJSONObject("counts") ?: o.optJSONObject("denominations")
            val counts = linkedMapOf<String, Int>()
            if (countsObj != null) {
                val keys = countsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    counts[k] = countsObj.optInt(k, 0)
                }
            }
            seen[id] = CashTallySnapshot(
                id = id,
                date = o.optString("date", ""),
                counts = counts,
                looseCoins = o.optDouble("looseCoins", 0.0),
                countedTotal = o.optDouble("countedTotal", o.optDouble("totalCounted", 0.0)),
                appCashBalance = o.optDouble("appCashBalance", o.optDouble("appBalance", 0.0)),
                difference = o.optDouble("difference", 0.0),
                notes = o.optString("notes", o.optString("note", "")),
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
            )
        }
        return seen.values.toList()
    }
}

package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.net.Uri
import com.rahuldevmurari.expensepro.BuildConfig
import com.rahuldevmurari.expensepro.data.model.BillSplitEntity
import com.rahuldevmurari.expensepro.data.model.BillSplitParticipant
import com.rahuldevmurari.expensepro.data.model.BudgetEntity
import com.rahuldevmurari.expensepro.data.model.CreditCardBill
import com.rahuldevmurari.expensepro.data.model.FuelLog
import com.rahuldevmurari.expensepro.data.model.InvestmentItem
import com.rahuldevmurari.expensepro.data.model.LoanEntity
import com.rahuldevmurari.expensepro.data.model.QuickTemplate
import com.rahuldevmurari.expensepro.data.model.RecurringEntry
import com.rahuldevmurari.expensepro.data.model.SavingsGoal
import com.rahuldevmurari.expensepro.data.model.SubscriptionEntity
import com.rahuldevmurari.expensepro.data.model.TransactionEntity
import com.rahuldevmurari.expensepro.data.model.UdhaarEntry
import com.rahuldevmurari.expensepro.data.model.UdhaarPaymentRecord
import com.rahuldevmurari.expensepro.data.model.UpcomingEntity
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
    val billSplits: List<BillSplitEntity> = emptyList()
) {
    val totalItemCount: Int
        get() = transactions.size + udhaarEntries.size + quickTemplates.size +
                savingsGoals.size + fuelLogs.size + budgets.size +
                subscriptions.size + loans.size + upcomingPayments.size + recurringEntries.size +
                warrantyItems.size + investments.size + creditCardBills.size + vehicleDocs.size +
                billSplits.size
}

object BackupRestoreManager {

    suspend fun exportBackupToJson(
        context: Context,
        bundle: BackupDataBundle
    ): Result<SavedExportResult> = withContext(Dispatchers.IO) {
        try {
            val timestamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
            val fileName = "ExpensePro_Backup_$timestamp.json"
            val root = JSONObject().apply {
                put("app", "ExpensePro")
                put("schemaVersion", 1)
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
            }

            val cacheFile = File(context.cacheDir, fileName)
            cacheFile.writeText(root.toString(2), Charsets.UTF_8)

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

    suspend fun parseBackupFromUri(
        context: Context,
        uri: Uri
    ): Result<BackupDataBundle> = withContext(Dispatchers.IO) {
        try {
            val rawText = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                it.readText()
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file"))

            if (rawText.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Backup file is empty"))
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
                billSplits = billSplitList
            )

            if (bundle.totalItemCount == 0 && !root.has("transactions") && !root.has("udhaar_entries")) {
                return@withContext Result.failure(IllegalArgumentException("Not a valid ExpensePro JSON backup file"))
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
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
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
            seen[id] = LoanEntity(
                id = id,
                name = o.optString("name", ""),
                type = o.optString("type", "Personal Loan"),
                amount = o.optDouble("amount", 0.0),
                emi = o.optDouble("emi", 0.0),
                tenureMonths = o.optInt("tenureMonths", 12),
                startDate = o.optString("startDate", "")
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
            seen[id] = UpcomingEntity(
                id = id,
                desc = o.optString("desc", ""),
                amount = o.optDouble("amount", 0.0),
                dueDate = o.optString("dueDate", ""),
                status = o.optString("status", "Pending")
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
                timestamp = o.optLong("timestamp", System.currentTimeMillis())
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
}

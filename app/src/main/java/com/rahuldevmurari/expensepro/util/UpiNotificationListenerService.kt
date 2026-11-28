package com.rahuldevmurari.expensepro.util

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import java.util.Locale

/**
 * Passive NotificationListenerService that detects outgoing UPI/bank debit notifications
 * from popular Indian UPI apps and bank apps/SMS and queues them into [PendingUpiStore].
 *
 * Strictly reminder-only: NEVER writes to Firestore or the main expense ledger automatically.
 */
class UpiNotificationListenerService : NotificationListenerService() {

    companion object {
        private const val TAG = "UpiNotifListener"

        private val KNOWN_UPI_PACKAGES = mapOf(
            "com.phonepe.app" to "PhonePe",
            "com.phonepe.app.business" to "PhonePe",
            "com.google.android.apps.nbu.paisa.user" to "Google Pay",
            "net.one97.paytm" to "Paytm",
            "in.org.npci.upiapp" to "BHIM",
            "in.amazon.mShop.android.shopping" to "Amazon Pay",
            "com.dreamplug.androidapp" to "CRED",
            "com.naviapp" to "Navi",
            "money.super.payments" to "Super.money"
        )

        private val KNOWN_BANK_AND_SMS_PACKAGES = mapOf(
            // Major Indian Banks
            "com.sbi.lotusintouch" to "SBI",
            "com.sbi.SBIFreedomPlus" to "SBI",
            "com.snapwork.hdfc" to "HDFC Bank",
            "com.hdfcbank.payzapp" to "HDFC PayZapp",
            "com.csam.icici.bank.imobile" to "ICICI Bank",
            "com.axis.mobile" to "Axis Bank",
            "com.msf.kbank.mobile" to "Kotak Bank",
            "com.kotak.bank.mobile" to "Kotak Bank",
            "com.bankofbaroda.mconnect" to "Bank of Baroda",
            "com.Version1" to "PNB",
            "com.canarabank.mobility" to "Canara Bank",
            "com.idfcfirstbank.optimus" to "IDFC FIRST",
            "com.fss.indus" to "IndusInd Bank",
            "in.co.yesbank" to "YES Bank",
            "com.infrasofttech.indianbank" to "Indian Bank",
            "com.fedmobile" to "Federal Bank",
            "com.unionbank.ecommerce.mobile.android" to "Union Bank",
            "com.rblbank.mobank" to "RBL Bank",
            "com.ausmallfinancebank.amb" to "AU Bank",
            // SMS / Messaging apps (for bank debit SMS notifications)
            "com.google.android.apps.messaging" to "Bank SMS",
            "com.samsung.android.messaging" to "Bank SMS",
            "com.android.mms" to "Bank SMS",
            "com.truecaller" to "Bank SMS",
            "com.microsoft.android.smsorganizer" to "Bank SMS",
            "com.oneplus.mms" to "Bank SMS",
            "com.miui.mms" to "Bank SMS"
        )

        private val IGNORE_KEYWORDS = listOf(
            "otp", "one time password", "one-time password", "verification code",
            "do not share", "login code", "mpin", "cvv", "secret code",
            "cashback", "scratch card", "voucher", "promo", "offer", "discount",
            "pre-approved", "apply now", "win ₹", "win rs", "reward",
            "has requested", "requested ₹", "requested rs", "collect request",
            "payment request", "wants ₹", "wants rs", "mandate", "autopay",
            "bill generated", "statement generated", "due on", "emi due",
            "failed", "declined", "unsuccessful", "rejected", "reversed",
            "expired", "cancelled", "canceled", "pending approval"
        )

        private val CREDIT_KEYWORDS = listOf(
            "received", "credited", "deposited", "money received", "paid you",
            "sent you", "has sent you", "added to your", "refunded",
            "received from", "credited to", "credited with", "incoming"
        )

        private val DEBIT_KEYWORDS = listOf(
            "paid", "debited", "sent", "transferred", "spent",
            "payment of", "payment successful", "paid to", "sent to",
            "withdrawn", "purchase of", "debited from", "debited by",
            "debited for", "upi txn", "upi payment", "dr from"
        )

        private val AMOUNT_REGEX = Regex(
            """(?i)(?:₹|rs\.?|inr)\s*([0-9][0-9,]*(?:\.[0-9]{1,2})?)"""
        )

        private val PAYEE_PATTERNS = listOf(
            Regex("""(?i)\b(?:paid|sent|transferred)\s+(?:₹|rs\.?|inr)?\s*[0-9,]+(?:\.[0-9]{1,2})?\s+to\s+([A-Za-z0-9@._&'\-\s]{2,45})"""),
            Regex("""(?i)\b(?:paid|sent)\s+to\s+([A-Za-z0-9@._&'\-\s]{2,45})"""),
            Regex("""(?i)\bto\s+(?:vpa\s+)?([A-Za-z0-9@._&'\-\s]{2,45})"""),
            Regex("""(?i)\bat\s+([A-Za-z0-9@._&'\-\s]{2,45})"""),
            Regex("""(?i)\btrf\s+to\s+([A-Za-z0-9@._&'\-\s]{2,45})"""),
            Regex("""(?i)\binfo[:\-\s]+upi/[a-z0-9]+/([A-Za-z0-9@._&'\-\s]{2,45})""")
        )
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        try {
            val pkg = sbn.packageName ?: return
            if (pkg == applicationContext.packageName) return

            val notification = sbn.notification ?: return
            if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return

            val sourceApp = resolveSourceApp(pkg) ?: return
            val extras = notification.extras ?: return

            val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
            val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
            val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()

            val body = if (bigText.length >= text.length) bigText else text
            val fullText = listOf(title, body, subText).filter { it.isNotBlank() }.joinToString(" ").trim()
            if (fullText.isBlank()) return

            val lower = fullText.lowercase(Locale.US)

            // 1. Strictly ignore OTPs, promos, failures, requests
            if (IGNORE_KEYWORDS.any { lower.contains(it) }) return

            // 2. For SMS / generic banking notifications, require clear bank/UPI debit context
            val isSmsApp = sourceApp == "Bank SMS"
            if (isSmsApp) {
                val hasBankContext = lower.contains("upi") ||
                    lower.contains("a/c") ||
                    lower.contains("acct") ||
                    lower.contains("account") ||
                    lower.contains("debited") ||
                    lower.contains("bank") ||
                    lower.contains("vpa")
                if (!hasBankContext) return
            }

            // 3. Strictly ignore credit / money received notifications
            val hasCredit = CREDIT_KEYWORDS.any { lower.contains(it) }
            val hasDebit = DEBIT_KEYWORDS.any { lower.contains(it) }
            if (!hasDebit) return
            if (hasCredit && !lower.contains("debited") && !lower.contains("paid to") && !lower.contains("sent to")) {
                return
            }

            // 4. Extract amount
            val amount = extractAmount(fullText) ?: return
            if (amount <= 0.0 || amount > 10_000_000.0) return

            // 5. Extract payee / merchant
            val payee = extractPayee(title, body, sourceApp)
            val timestamp = if (sbn.postTime > 0L) sbn.postTime else System.currentTimeMillis()

            // 6. Save ONLY to local Pending UPI queue (NEVER auto-save to Firestore/ledger)
            val added = PendingUpiStore.addIfNotDuplicate(
                context = applicationContext,
                amount = amount,
                payee = payee,
                sourceApp = sourceApp,
                timestamp = timestamp,
                rawSnippet = body.ifBlank { title }
            )

            // 7. Schedule +3h, +6h, +12h, +24h reminder-only notifications
            if (added != null) {
                ExpenseWorkScheduler.scheduleUpiReminders(applicationContext, added.id)
                Log.d(TAG, "Queued pending UPI reminder: id=${added.id}, amount=$amount, app=$sourceApp")
            }
        } catch (t: Throwable) {
            StartupSafety.recordException(TAG, "Error parsing UPI notification", t)
        }
    }

    private fun resolveSourceApp(pkg: String): String? {
        KNOWN_UPI_PACKAGES[pkg]?.let { return it }
        KNOWN_BANK_AND_SMS_PACKAGES[pkg]?.let { return it }
        val lowerPkg = pkg.lowercase(Locale.US)
        if (lowerPkg.contains("bank") || lowerPkg.contains("upi") || lowerPkg.contains("paisa")) {
            return "Bank / UPI"
        }
        return null
    }

    private fun extractAmount(text: String): Double? {
        val match = AMOUNT_REGEX.find(text) ?: return null
        val rawNum = match.groupValues.getOrNull(1)?.replace(",", "") ?: return null
        return rawNum.toDoubleOrNull()
    }

    private fun extractPayee(title: String, body: String, sourceApp: String): String {
        val combined = "$title $body"
        for (pattern in PAYEE_PATTERNS) {
            val m = pattern.find(combined) ?: continue
            val rawCandidate = m.groupValues.getOrNull(1)?.trim().orEmpty()
            val cleaned = cleanPayeeCandidate(rawCandidate)
            if (cleaned.isNotBlank()) return cleaned
        }

        // Fallback to notification title if it looks like a merchant/person name
        val cleanTitle = cleanPayeeCandidate(title)
        val genericTitles = setOf(
            sourceApp.lowercase(Locale.US),
            "payment successful",
            "money sent",
            "upi payment",
            "transaction alert",
            "debit alert",
            "bank alert"
        )
        if (cleanTitle.isNotBlank() &&
            !genericTitles.contains(cleanTitle.lowercase(Locale.US)) &&
            !cleanTitle.contains("₹") &&
            !cleanTitle.lowercase(Locale.US).startsWith("paid ") &&
            !cleanTitle.lowercase(Locale.US).startsWith("sent ")
        ) {
            return cleanTitle
        }

        return sourceApp
    }

    private fun cleanPayeeCandidate(raw: String): String {
        if (raw.isBlank()) return ""
        val stopWords = listOf(
            " on ", " via ", " from ", " using ", " ref ", " utR ", " utr ",
            " avbl ", " bal ", " balance ", " if not ", " call ", " sms ",
            " successfully", " completed", " for ", " with ", ".", ",", "\n", "|", "(", ";"
        )
        var result = raw.trim()
        for (stop in stopWords) {
            val idx = result.indexOf(stop, ignoreCase = true)
            if (idx > 0) {
                result = result.substring(0, idx)
            }
        }
        result = result.trim().trimEnd('-', ':', '.', ',')
        if (result.length < 2) return ""
        val lower = result.lowercase(Locale.US)
        if (lower == "your" || lower == "account" || lower == "a/c" || lower == "upi" || lower == "bank") {
            return ""
        }
        return result.take(40)
    }
}

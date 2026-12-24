package com.rahuldevmurari.expensepro.util

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Local encrypted backup & restore manager for all ExpensePro users (`.epbak`).
 *
 * File format (binary):
 * - 8 bytes magic header: "EPBAK001"
 * - 4 bytes big-endian PBKDF2 iteration count (120,000)
 * - 16 bytes random salt
 * - 12 bytes random GCM IV
 * - remaining bytes: AES-256-GCM ciphertext + 128-bit auth tag (UTF-8 JSON payload)
 */
object EncryptedBackupManager {
    private val MAGIC = "EPBAK001".toByteArray(Charsets.US_ASCII)
    private const val ITERATIONS = 120_000
    private const val SALT_LEN = 16
    private const val IV_LEN = 12
    private const val KEY_LEN_BITS = 256
    private const val GCM_TAG_BITS = 128
    const val MIN_PASSPHRASE_LENGTH = 6

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, KEY_LEN_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val keyBytes = factory.generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }

    fun encryptBytes(plainTextUtf8: ByteArray, passphrase: String): ByteArray {
        val random = SecureRandom()
        val salt = ByteArray(SALT_LEN).also { random.nextBytes(it) }
        val iv = ByteArray(IV_LEN).also { random.nextBytes(it) }
        val key = deriveKey(passphrase, salt, ITERATIONS)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainTextUtf8)

        val out = ByteBuffer.allocate(MAGIC.size + 4 + SALT_LEN + IV_LEN + cipherBytes.size)
        out.put(MAGIC)
        out.putInt(ITERATIONS)
        out.put(salt)
        out.put(iv)
        out.put(cipherBytes)
        return out.array()
    }

    fun decryptBytes(encrypted: ByteArray, passphrase: String): ByteArray {
        val headerSize = MAGIC.size + 4 + SALT_LEN + IV_LEN
        require(encrypted.size > headerSize + 16) {
            "This file is corrupted or not a valid ExpensePro encrypted backup (.epbak)."
        }
        val buf = ByteBuffer.wrap(encrypted)
        val magicRead = ByteArray(MAGIC.size).also { buf.get(it) }
        require(magicRead.contentEquals(MAGIC)) {
            "Unrecognized backup file format. Please choose an ExpensePro .epbak file."
        }
        val iterations = buf.int.coerceIn(10_000, 1_000_000)
        val salt = ByteArray(SALT_LEN).also { buf.get(it) }
        val iv = ByteArray(IV_LEN).also { buf.get(it) }
        val cipherBytes = ByteArray(buf.remaining()).also { buf.get(it) }

        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return try {
            cipher.doFinal(cipherBytes)
        } catch (_: AEADBadTagException) {
            throw SecurityException("Wrong password or damaged backup file. Please check your passphrase and try again.")
        }
    }

    suspend fun writeEncryptedBackupToUri(
        context: Context,
        uri: Uri,
        bundle: BackupDataBundle,
        passphrase: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            if (passphrase.length < MIN_PASSPHRASE_LENGTH) {
                return@withContext Result.failure(
                    IllegalArgumentException("Password must be at least $MIN_PASSPHRASE_LENGTH characters.")
                )
            }
            val json = BackupRestoreManager.serializeBundleToJsonString(bundle)
            val encrypted = encryptBytes(json.toByteArray(Charsets.UTF_8), passphrase)
            val os = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open destination file."))
            os.use { it.write(encrypted) }
            Result.success(bundle.totalItemCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun readEncryptedBackupFromUri(
        context: Context,
        uri: Uri,
        passphrase: String
    ): Result<BackupDataBundle> = withContext(Dispatchers.IO) {
        try {
            if (passphrase.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Please enter your backup password."))
            }
            val encrypted = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: return@withContext Result.failure(IllegalStateException("Unable to read selected file."))
            val plain = decryptBytes(encrypted, passphrase)
            val json = String(plain, Charsets.UTF_8)
            BackupRestoreManager.parseBundleFromJsonString(json)
        } catch (e: SecurityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Generates a `.zip` archive containing clean CSV files for every major ExpensePro dataset
     * and writes it either to a SAF destination URI or returns the saved file info.
     */
    suspend fun exportFullDataZipCsvToUri(
        context: Context,
        uri: Uri,
        bundle: BackupDataBundle
    ): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val zipBytes = buildCsvZipBytes(bundle)
            val os = context.contentResolver.openOutputStream(uri)
                ?: return@withContext Result.failure(IllegalStateException("Unable to open destination file."))
            os.use { it.write(zipBytes) }
            Result.success(bundle.totalItemCount)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportFullDataZipCsv(
        context: Context,
        bundle: BackupDataBundle
    ): Result<SavedExportResult> = withContext(Dispatchers.IO) {
        try {
            val ts = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
            val fileName = "ExpensePro_FullData_$ts.zip"
            val cacheFile = File(context.cacheDir, fileName)
            cacheFile.writeBytes(buildCsvZipBytes(bundle))
            val saved = ExportStorageHelper.saveToDedicatedFolder(
                context = context,
                sourceFile = cacheFile,
                fileName = fileName,
                mimeType = "application/zip"
            )
            Result.success(saved)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun csvCell(v: Any?): String {
        val s = (v?.toString() ?: "").replace("\"", "\"\"")
        return "\"$s\""
    }

    private fun buildCsvZipBytes(bundle: BackupDataBundle): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zip ->
            fun addCsv(name: String, header: List<String>, rows: List<List<Any?>>) {
                val sb = StringBuilder()
                sb.append(header.joinToString(",") { csvCell(it) }).append('\n')
                rows.forEach { row ->
                    sb.append(row.joinToString(",") { csvCell(it) }).append('\n')
                }
                zip.putNextEntry(ZipEntry(name))
                zip.write(sb.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            addCsv(
                "transactions.csv",
                listOf("id", "date", "type", "amount", "category", "subcategory", "account", "scope", "note", "tags", "reconciled", "tripId"),
                bundle.transactions.sortedBy { it.date }.map {
                    listOf(it.id, it.date, it.type, it.amount, it.category, it.subcategory.orEmpty(), it.account, it.scope, it.note, it.tags, it.isReconciled, it.tripId.orEmpty())
                }
            )
            addCsv(
                "loans.csv",
                listOf("id", "name", "type", "totalAmount", "remainingPrincipal", "monthlyEmi", "interestRate", "tenureMonths", "paidEmis", "nextDueDate", "bankName"),
                bundle.loans.map {
                    listOf(it.id, it.name, it.type, it.amount, it.remainingPrincipal, it.emi, it.interestRatePercent, it.tenureMonths, it.paidEmis, it.effectiveNextDueDate, it.bankName)
                }
            )
            addCsv(
                "subscriptions.csv",
                listOf("id", "name", "amount", "cycle", "startDate", "endDate", "account", "category", "notes"),
                bundle.subscriptions.map {
                    listOf(it.id, it.name, it.amount, it.cycleLabel, it.startDate, it.endDate, it.paymentAccount, it.category, it.notes)
                }
            )
            addCsv(
                "investments.csv",
                listOf("id", "name", "type", "principal", "totalInvested", "currentValue", "expectedReturnPct", "startDate", "maturityDate", "status", "nomineeName"),
                bundle.investments.map {
                    listOf(it.id, it.name, it.type, it.principalAmount, it.totalInvested, it.manualCurrentValue ?: "", it.expectedReturnPercent, it.startDate, it.maturityDate, it.status, it.nomineeName)
                }
            )
            addCsv(
                "credit_card_bills.csv",
                listOf("id", "cardName", "last4", "billAmount", "minimumDue", "dueDate", "creditLimit", "rewardPoints"),
                bundle.creditCardBills.map {
                    listOf(it.id, it.cardName, it.last4Digits, it.billAmount, it.minimumDue, it.dueDate, it.creditLimit ?: "", it.rewardPointsBalance)
                }
            )
            addCsv(
                "budgets.csv",
                listOf("id", "month", "category", "limit", "rolloverEnabled"),
                bundle.budgets.map { listOf(it.id, it.budgetMonth, it.category, it.limit, it.rolloverEnabled) }
            )
            addCsv(
                "upcoming_bills.csv",
                listOf("id", "description", "direction", "amount", "dueDate", "status", "category", "account"),
                bundle.upcomingPayments.map { listOf(it.id, it.desc, it.direction, it.amount, it.dueDate, it.status, it.category, it.account) }
            )
            addCsv(
                "udhaar.csv",
                listOf("id", "personName", "phone", "type", "amount", "paidAmount", "remainingAmount", "date", "isSettled", "note"),
                bundle.udhaarEntries.map { listOf(it.id, it.personName, it.phone, it.type, it.amount, it.paidAmount, it.remainingAmount, it.date, it.isSettled, it.note) }
            )
            addCsv(
                "savings_goals.csv",
                listOf("id", "title", "targetAmount", "savedAmount", "deadline"),
                bundle.savingsGoals.map { listOf(it.id, it.title, it.targetAmount, it.savedAmount, it.deadline) }
            )
            addCsv(
                "sinking_funds.csv",
                listOf("id", "title", "category", "targetAmount", "alreadySaved", "frequency", "nextDueDate"),
                bundle.sinkingFunds.map { listOf(it.id, it.title, it.category, it.targetAmount, it.alreadySaved, it.frequency, it.nextDueDate) }
            )
            addCsv(
                "medical_bills.csv",
                listOf("id", "memberName", "billType", "clinic", "visitDate", "totalAmount", "claimStatus", "claimedAmount", "settledAmount"),
                bundle.medicalBills.map { listOf(it.id, it.memberName, it.billType, it.clinicOrHospital, it.visitDate, it.totalAmount, it.claimStatus, it.claimedAmount, it.settledAmount) }
            )
            addCsv(
                "custom_categories.csv",
                listOf("id", "type", "name", "emoji", "subcategories"),
                bundle.customCategories.map { listOf(it.id, it.type, it.name, it.emoji, it.subcategories.joinToString("; ")) }
            )
            addCsv(
                "category_rules.csv",
                listOf("id", "keyword", "category", "subcategory", "scope", "account", "isActive"),
                bundle.categoryRules.map { listOf(it.id, it.keyword, it.category, it.subcategory, it.scope, it.account, it.isActive) }
            )
        }
        return baos.toByteArray()
    }
}

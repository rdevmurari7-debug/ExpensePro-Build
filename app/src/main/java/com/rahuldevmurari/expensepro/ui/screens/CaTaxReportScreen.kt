package com.rahuldevmurari.expensepro.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rahuldevmurari.expensepro.R
import com.rahuldevmurari.expensepro.ui.components.formatInr
import com.rahuldevmurari.expensepro.ui.viewmodel.ExpenseViewModel
import com.rahuldevmurari.expensepro.util.CaTaxReportExporter
import com.rahuldevmurari.expensepro.util.SavedExportResult

@Composable
fun CaTaxReportScreen(viewModel: ExpenseViewModel) {
    val context = LocalContext.current
    val transactions by viewModel.transactions.collectAsState()
    val investments by viewModel.investments.collectAsState()
    val medicalBills by viewModel.medicalBills.collectAsState()
    val userName by viewModel.userName.collectAsState()

    val financialYears = remember { CaTaxReportExporter.availableFinancialYears() }
    var selectedStartYear by remember { mutableIntStateOf(CaTaxReportExporter.currentFinancialYearStart()) }
    var lastExported by remember { mutableStateOf<Pair<SavedExportResult, String>?>(null) }

    BackHandler { viewModel.navigateTo("smart_folder") }

    val summary = remember(selectedStartYear, transactions, investments, medicalBills) {
        CaTaxReportExporter.computeSummary(
            startYear = selectedStartYear,
            transactions = transactions,
            investments = investments,
            medicalBills = medicalBills
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("ca_tax_report_screen"),
        contentPadding = PaddingValues(bottom = 32.dp)
    ) {
        item(key = "ca_header") {
            SubScreenHeader(
                title = stringResource(R.string.ca_report_title),
                subtitle = stringResource(R.string.ca_report_subtitle),
                onBack = { viewModel.navigateTo("smart_folder") }
            )
        }

        // Financial Year Selector Chips
        item(key = "ca_fy_chips") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                financialYears.forEach { (label, startYear) ->
                    val selected = startYear == selectedStartYear
                    FilterChip(
                        selected = selected,
                        onClick = { selectedStartYear = startYear },
                        label = { Text(label, fontWeight = FontWeight.Bold) },
                        modifier = Modifier.testTag("ca_fy_chip_$startYear")
                    )
                }
            }
        }

        // Export Action Bar
        item(key = "ca_export_bar") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, Color(0xFF2563EB).copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "${summary.fyLabel} (${summary.startDateIso} to ${summary.endDateIso})",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val res = CaTaxReportExporter.exportCaPdfReport(context, userName, summary)
                                res.onSuccess { saved ->
                                    lastExported = saved to "application/pdf"
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ca_report_exported_toast, saved.fullDisplayPath),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "PDF Error: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ca_export_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.ca_report_export_pdf), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                val res = CaTaxReportExporter.exportCaExcelReport(context, userName, summary)
                                res.onSuccess { saved ->
                                    lastExported = saved to "text/csv"
                                    Toast.makeText(
                                        context,
                                        context.getString(R.string.ca_report_exported_toast, saved.fullDisplayPath),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "CSV Error: ${err.message}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF10B981)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ca_export_excel_btn")
                        ) {
                            Icon(Icons.Default.TableChart, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.ca_report_export_excel), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val ready = lastExported
                            if (ready != null && ready.first.shareableFile.exists()) {
                                CaTaxReportExporter.shareExportedFile(
                                    context,
                                    ready.first.shareableFile,
                                    ready.second,
                                    "Share ${summary.fyLabel} CA Report"
                                )
                            } else {
                                val res = CaTaxReportExporter.exportCaPdfReport(context, userName, summary)
                                res.onSuccess { saved ->
                                    lastExported = saved to "application/pdf"
                                    CaTaxReportExporter.shareExportedFile(
                                        context,
                                        saved.shareableFile,
                                        "application/pdf",
                                        "Share ${summary.fyLabel} CA PDF"
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ca_share_report_btn")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.ca_report_share_btn), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                }
            }
        }

        // KPI Grid
        item(key = "ca_kpis") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CaKpiCard(
                        label = stringResource(R.string.ca_kpi_income),
                        value = formatInr(summary.totalIncome),
                        accent = Color(0xFF10B981),
                        modifier = Modifier.weight(1f)
                    )
                    CaKpiCard(
                        label = stringResource(R.string.ca_kpi_expense),
                        value = formatInr(summary.totalExpense),
                        accent = Color(0xFFEF4444),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CaKpiCard(
                        label = stringResource(R.string.ca_kpi_net_savings),
                        value = formatInr(summary.netSavings),
                        accent = if (summary.netSavings >= 0) Color(0xFF2563EB) else Color(0xFFEF4444),
                        modifier = Modifier.weight(1f)
                    )
                    CaKpiCard(
                        label = stringResource(R.string.ca_kpi_tax_inv),
                        value = formatInr(summary.totalTaxInvestments),
                        accent = Color(0xFF8B5CF6),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Tax & Investment Buckets Section
        item(key = "ca_tax_buckets") {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ca_tax_buckets_title),
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    summary.taxInvestmentBuckets.forEach { bucket ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = bucket.label,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${bucket.count} items",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = formatInr(bucket.totalAmount),
                                color = Color(0xFF8B5CF6),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.ca_kpi_tax_inv),
                            color = MaterialTheme.colorScheme.onSurface,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = formatInr(summary.totalTaxInvestments),
                            color = Color(0xFF8B5CF6),
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }

        // Category-wise Annual Breakdown Header
        item(key = "ca_cat_header") {
            Text(
                text = stringResource(R.string.ca_cat_breakdown_title, summary.categoryRows.size),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
            )
        }

        if (summary.medicalSummary.count > 0) {
            item(key = "ca_medical_ref") {
                val ms = summary.medicalSummary
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Color(0xFFBE123C).copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .testTag("ca_medical_reference_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.MedicalServices, contentDescription = null, tint = Color(0xFFBE123C), modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.ca_medical_title),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = stringResource(R.string.ca_medical_count, ms.count, summary.fyLabel),
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.medical_summary_spend), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatInr(ms.totalSpend), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.medical_summary_settled), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatInr(ms.totalSettled), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(stringResource(R.string.medical_summary_oop), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(formatInr(ms.netOutOfPocket), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFFBE123C))
                            }
                        }
                        if (ms.totalPending > 0.0) {
                            Text(
                                text = "${stringResource(R.string.medical_summary_pending)}: ${formatInr(ms.totalPending)}",
                                fontSize = 11.sp,
                                color = Color(0xFFB45309),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = stringResource(R.string.ca_medical_disclaimer),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (summary.categoryRows.isEmpty()) {
            item(key = "ca_cat_empty") {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.ca_no_entries_fy, summary.fyLabel),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        } else {
            items(summary.categoryRows, key = { it.category }) { row ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(
                                text = row.category,
                                color = MaterialTheme.colorScheme.onSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${row.entryCount} entries",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 11.sp
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (row.expenseTotal > 0) {
                                Text(
                                    text = "- ${formatInr(row.expenseTotal)}",
                                    color = Color(0xFFEF4444),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (row.incomeTotal > 0) {
                                Text(
                                    text = "+ ${formatInr(row.incomeTotal)}",
                                    color = Color(0xFF10B981),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CaKpiCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .width(24.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(accent)
            )
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = value,
                color = accent,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

package com.luisnquin.outlay

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.YearMonth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Breakdown(month: YearMonth, charges: List<Charge>, ended: List<Expense>, onClose: () -> Unit) {
    val grey = MaterialTheme.colorScheme.onSurfaceVariant
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = SheetShape, containerColor = MaterialTheme.colorScheme.surface) {
        Text(
            month.atDay(1).text("LLLL yyyy").replaceFirstChar(Char::uppercase),
            Modifier.padding(horizontal = 20.dp).semantics { heading() }, fontSize = 22.sp, fontWeight = FontWeight.Bold,
        )
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            charges.sum().entries.sortedByDescending { it.value.amount }.forEach { (currency, total) ->
                val methods = charges.filter { it.expense.currency == currency }.groupBy { it.method }.entries
                methods.sortedWith(compareBy({ it.key == null }, { -it.value.sum().getValue(currency).amount })).forEach { (method, paid) ->
                    Row(Modifier.padding(top = 20.dp, bottom = 4.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                        if (method != null) Tile(method, method, 28.dp)
                        Text(method ?: stringResource(R.string.no_method), Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        Text(money(paid.sum().getValue(currency), currency), style = Figures, fontWeight = FontWeight.SemiBold)
                    }
                    paid.sortedByDescending { it.cost.amount }.forEach { charge ->
                        Row(Modifier.padding(start = 38.dp, top = 6.dp, bottom = 6.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(charge.expense.name, fontSize = 15.sp, lineHeight = 20.sp)
                                Text(listOfNotNull(charge.date.text("d MMM"), charge.state()).joinToString(" · "), color = grey, fontSize = 13.sp, lineHeight = 17.sp)
                            }
                            Text(plain(charge.cost, currency), style = Figures, fontSize = 15.sp, lineHeight = 20.sp)
                        }
                    }
                }
                HorizontalDivider(Modifier.padding(top = 10.dp), 1.5.dp, MaterialTheme.colorScheme.onSurface)
                Row(Modifier.padding(top = 10.dp, bottom = 12.dp).semantics(mergeDescendants = true) {}, Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.total, currency), Modifier.weight(1f).alignByBaseline(), fontWeight = FontWeight.SemiBold)
                    Text(money(total, currency), Modifier.alignByBaseline(), style = Figures, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                }
            }
            val left = ended.filter { gone -> charges.none { it.expense.id == gone.id } }
            if (left.isNotEmpty()) Text(stringResource(R.string.not_counted, left.joinToString { it.name }), Modifier.padding(top = 8.dp), color = grey, fontSize = 13.sp, lineHeight = 18.sp)
        }
    }
}

private val Figures @Composable get() = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")

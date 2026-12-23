package com.luisnquin.outlay

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Settings(onClose: () -> Unit) {
    ModalBottomSheet(onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), shape = SheetShape, containerColor = MaterialTheme.colorScheme.surface) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            Text(stringResource(R.string.settings), Modifier.semantics { heading() }, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            if (Build.VERSION.SDK_INT >= 33) Languages()
            Title(R.string.your_data)
            Text(stringResource(R.string.data_stays), fontSize = 15.sp, lineHeight = 22.sp)
            Text(stringResource(R.string.data_lost), Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 15.sp, lineHeight = 22.sp)
        }
    }
}

@Composable
private fun Title(text: Int) = Text(stringResource(text), Modifier.padding(top = 24.dp, bottom = 8.dp).semantics { heading() }, fontWeight = FontWeight.SemiBold)

@RequiresApi(33)
@Composable
private fun Languages() {
    val locales = LocalContext.current.getSystemService(LocaleManager::class.java)
    val chosen = locales.applicationLocales.takeUnless { it.isEmpty }?.get(0)?.language
    Title(R.string.language)
    Segmented(listOf(null, "en", "es"), chosen, { if (it == null) stringResource(R.string.phone_language) else Locale.forLanguageTag(it).run { getDisplayLanguage(this) }.replaceFirstChar(Char::uppercase) }, Modifier.fillMaxWidth()) {
        // The region decides how amounts and dates are written, so it stays the phone's.
        val region = locales.systemLocales[0].country
        locales.applicationLocales = if (it == null) LocaleList.getEmptyLocaleList() else LocaleList(Locale.Builder().setLanguage(it).setRegion(region).build())
    }
}

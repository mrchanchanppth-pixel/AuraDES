package com.aurades.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aurades.app.data.AppLanguage
import com.aurades.app.ui.components.IosCheckmarkOptionRow
import com.aurades.app.ui.components.IosGroupedCard
import com.aurades.app.ui.components.IosHairlineDivider
import com.aurades.app.ui.components.IosNavigationBar
import com.aurades.app.ui.components.IosSectionFooter
import com.aurades.app.ui.components.IosSectionHeader
import com.aurades.app.ui.i18n.LocalAppStrings
import com.aurades.app.ui.theme.IosColors

/**
 * Dedicated full-screen iOS push sub-page for English / ភាសាខ្មែរ (Khmer) selection.
 */
@Composable
fun LanguageScreen(
    selectedLanguage: AppLanguage,
    onSelectLanguage: (AppLanguage) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(IosColors.PureBlack)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        IosNavigationBar(
            title = strings.languageLabel,
            backLabel = strings.appSettingsTitle,
            onBack = onBack,
            showBottomDivider = true
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Spacer(modifier = Modifier.height(22.dp))

            IosSectionHeader(text = strings.languageHeader)
            IosGroupedCard(cornerRadius = 16.dp) {
                IosCheckmarkOptionRow(
                    title = strings.languageEnglish,
                    subtitle = strings.languageEnglishSubtitle,
                    selected = selectedLanguage == AppLanguage.ENGLISH,
                    onClick = { onSelectLanguage(AppLanguage.ENGLISH) }
                )

                IosHairlineDivider(startIndent = 16.dp)

                IosCheckmarkOptionRow(
                    title = strings.languageKhmer,
                    subtitle = strings.languageKhmerSubtitle,
                    selected = selectedLanguage == AppLanguage.KHMER,
                    onClick = { onSelectLanguage(AppLanguage.KHMER) }
                )
            }

            IosSectionFooter(text = strings.languageFooterDesc)
        }
    }
}

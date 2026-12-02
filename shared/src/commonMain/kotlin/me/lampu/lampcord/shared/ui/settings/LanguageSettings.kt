package me.lampu.lampcord.shared.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import me.lampu.lampcord.shared.generated.resources.Res
import me.lampu.lampcord.shared.generated.resources.language
import me.lampu.lampcord.shared.generated.resources.language_select
import me.lampu.lampcord.shared.generated.resources.lampcord_language_system
import me.lampu.lampcord.shared.generated.resources.lampcord_language_system_description
import me.lampu.lampcord.shared.i18n.LANGUAGE_SYSTEM
import me.lampu.lampcord.shared.i18n.SUPPORTED_LANGUAGES
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.ui.components.settings.Material3SettingsGroup
import me.lampu.lampcord.shared.ui.components.settings.SettingsSubScreen
import me.lampu.lampcord.shared.ui.components.settings.radioSettingsItem
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@Composable
fun LanguageSettings(
    onBack: () -> Unit,
    settingsStore: SettingsStore = koinInject(),
) {
    SettingsSubScreen(
        title = stringResource(Res.string.language),
        onNavigateBack = onBack,
    ) {
        LanguageSettingsContent(settingsStore = settingsStore)
    }
}

@Composable
fun LanguageSettingsContent(settingsStore: SettingsStore = koinInject()) {
    val selected = settingsStore.language

    Column(modifier = Modifier.fillMaxWidth()) {
        Material3SettingsGroup(
            title = stringResource(Res.string.language_select),
            items = buildList {
                add(
                    radioSettingsItem(
                        title = stringResource(Res.string.lampcord_language_system),
                        description = stringResource(Res.string.lampcord_language_system_description),
                        value = LANGUAGE_SYSTEM,
                        selectedValue = selected,
                        onSelect = { settingsStore.language = it },
                    )
                )
                SUPPORTED_LANGUAGES.forEach { language ->
                    add(
                        radioSettingsItem(
                            title = language.nativeName,
                            description = language.englishName,
                            value = language.languageTag,
                            selectedValue = selected,
                            onSelect = { settingsStore.language = it },
                        )
                    )
                }
            }
        )
    }
}



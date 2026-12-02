package com.dualphone.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import com.dualphone.app.core.common.AppLanguage
import com.dualphone.app.core.common.ThemeMode
import com.dualphone.app.core.prefs.LocaleApplier
import com.dualphone.app.core.prefs.NightModeApplier
import com.dualphone.app.core.prefs.PreferencesRepository
import com.dualphone.app.feature.phone.ShellViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TestWatcher
import org.junit.runner.Description

@OptIn(ExperimentalCoroutinesApi::class)
class PreferencesAndShellTest {
    @get:Rule val mainRule = MainDispatcherRule()

    @Test fun repositoryRoundTripKeepsThemeAndLanguageSeparate() = runTest {
        val repo = repo()
        repo.setTheme(ThemeMode.LIGHT)
        repo.setLanguage(AppLanguage.AR)
        repo.setBlockUnknown(true)
        repo.setOnboardingDone(true)
        val value = repo.preferences.first()
        assertEquals(ThemeMode.LIGHT, value.themeMode)
        assertEquals(AppLanguage.AR, value.language)
        assertEquals(true, value.blockUnknown)
        assertEquals(true, value.onboardingDone)
        repo.setTheme(ThemeMode.DARK)
        val again = repo.preferences.first()
        assertEquals(ThemeMode.DARK, again.themeMode)
        assertEquals(AppLanguage.AR, again.language)
    }

    @Test fun shellAppliesThemeWithoutTouchingLanguage() = runTest {
        val repo = repo()
        val night = FakeNight()
        val locale = FakeLocale()
        val vm = ShellViewModel(repo, night, locale, android.content.ContextWrapper(null))
        vm.setTheme(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, awaitPreferences(repo) { it.themeMode == ThemeMode.DARK }.themeMode)
        advanceUntilIdle()
        assertEquals(AppLanguage.SYSTEM, repo.preferences.first().language)
        assertEquals(ThemeMode.DARK, night.last)
        assertNull(locale.last)
        vm.setLanguage(AppLanguage.FR)
        assertEquals(AppLanguage.FR, awaitPreferences(repo) { it.language == AppLanguage.FR }.language)
        advanceUntilIdle()
        assertEquals(AppLanguage.FR, locale.last)
        assertFalse(repo.preferences.first().onboardingDone)
        vm.finishOnboarding()
        assertEquals(true, awaitPreferences(repo) { it.onboardingDone }.onboardingDone)
        advanceUntilIdle()
    }

    private fun repo(): PreferencesRepository {
        return PreferencesRepository(InMemoryPreferencesDataStore())
    }

    private suspend fun awaitPreferences(
        repo: PreferencesRepository,
        predicate: (com.dualphone.app.core.common.UserPreferences) -> Boolean,
    ) = withTimeout(5_000) {
        repo.preferences.first(predicate)
    }

    private class InMemoryPreferencesDataStore : DataStore<Preferences> {
        private val values = MutableStateFlow(emptyPreferences())
        private val mutex = Mutex()
        override val data: Flow<Preferences> = values

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
            mutex.withLock {
                transform(values.value).also { values.value = it }
            }
    }

    private class FakeNight : NightModeApplier {
        var last: ThemeMode? = null
        override fun apply(mode: ThemeMode) { last = mode }
    }

    private class FakeLocale : LocaleApplier {
        var last: AppLanguage? = null
        override fun apply(language: AppLanguage) { last = language }
    }
}

class MainDispatcherRule : TestWatcher() {
    private val dispatcher = StandardTestDispatcher()
    override fun starting(description: Description) = Dispatchers.setMain(dispatcher)
    override fun finished(description: Description) = Dispatchers.resetMain()
}

package com.velo.app

import com.velo.core.common.testing.MainDispatcherRule
import com.velo.core.model.ThemePreference
import com.velo.domain.repository.fake.FakeUserPreferencesRepository
import com.velo.domain.usecase.ObserveUserPreferencesUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MainActivityViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    @Test
    fun `theme preference is exposed once loaded`() = runTest {
        val repo = FakeUserPreferencesRepository()
        val vm = MainActivityViewModel(ObserveUserPreferencesUseCase(repo))
        assertEquals(MainActivityUiState.Ready(ThemePreference.SYSTEM), vm.uiState.first { it is MainActivityUiState.Ready })
        repo.setTheme(ThemePreference.DARK)
        assertEquals(MainActivityUiState.Ready(ThemePreference.DARK), vm.uiState.first { it == MainActivityUiState.Ready(ThemePreference.DARK) })
    }
}

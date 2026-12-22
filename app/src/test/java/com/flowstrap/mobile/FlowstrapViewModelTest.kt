package com.flowstrap.mobile

import com.flowstrap.mobile.data.mock.MockFlowstrapBridge
import com.flowstrap.mobile.domain.model.EnginePreset
import com.flowstrap.mobile.domain.model.FlagCategory
import com.flowstrap.mobile.domain.model.GraphicsApi
import com.flowstrap.mobile.domain.model.LightingTechnology
import com.flowstrap.mobile.domain.model.MsaaLevel
import com.flowstrap.mobile.domain.model.PrivilegeMode
import com.flowstrap.mobile.domain.model.TextureQuality
import com.flowstrap.mobile.ui.FlowstrapViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class FlowstrapViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(): FlowstrapViewModel =
        FlowstrapViewModel(bridge = MockFlowstrapBridge(initialOnboardingCompleted = true))

    @Test
    fun `applyEnginePreset updates engineDraft with expected competitive settings`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.applyEnginePreset(EnginePreset.COMPETITIVE)

        val engine = vm.uiState.value.engineDraft
        assertEquals(EnginePreset.COMPETITIVE, engine.activePreset)
        assertEquals(120, engine.fpsCap)
        assertTrue(engine.unlockAndroid60HzCap)
        assertEquals(GraphicsApi.VULKAN, engine.graphicsApi)
        assertEquals(LightingTechnology.VOXEL, engine.lightingTechnology)
        assertEquals(TextureQuality.LOW, engine.textureQuality)
        assertEquals(MsaaLevel.OFF, engine.msaa)
        assertTrue(engine.simplifyGrass)
        assertTrue(engine.greySky)
        assertTrue(engine.disableShadows)

        // Engine changes immediately populate corresponding FastFlags in the active profile
        val flagMap = vm.uiState.value.activeFlags.associate { it.key to it.value }
        assertEquals("120", flagMap["DFIntTaskSchedulerTargetFps"])
        assertEquals("false", flagMap["FFlagEnableAndroidVsync"])
        assertEquals("true", flagMap["FFlagDebugGraphicsPreferVulkan"])
        assertEquals("true", flagMap["FFlagDebugSkyGray"])
        assertEquals("1", flagMap["FIntDebugForceMSAASamples"])

        // Removing a flag from FastFlags immediately reflects back on Engine toggles
        vm.removeFlag("FFlagDebugSkyGray")
        assertFalse(vm.uiState.value.engineDraft.greySky)
    }

    @Test
    fun `upsertFlag adds updates and removeFlag deletes flag in active profile`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        val testKey = "FFlagFlowstrapUnitTestFlag"
        vm.upsertFlag(testKey, "True", FlagCategory.CUSTOM)

        val inserted = vm.uiState.value.activeFlags.firstOrNull { it.key == testKey }
        assertNotNull(inserted)
        assertEquals("True", inserted?.value)

        vm.upsertFlag(testKey, "False", FlagCategory.RENDER)
        val updated = vm.uiState.value.activeFlags.firstOrNull { it.key == testKey }
        assertEquals("False", updated?.value)
        assertEquals(FlagCategory.RENDER, updated?.category)

        vm.removeFlag(testKey)
        val removed = vm.uiState.value.activeFlags.firstOrNull { it.key == testKey }
        assertNull(removed)
    }

    @Test
    fun `hasUnsavedChanges tracks draft mutations and clears on save or reset`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.hasUnsavedChanges)

        // Mutate and reset
        vm.applyEnginePreset(EnginePreset.HIGH_VISUAL)
        assertTrue(vm.uiState.value.hasUnsavedChanges)

        vm.resetUnsavedChanges()
        assertFalse(vm.uiState.value.hasUnsavedChanges)
        assertEquals(vm.uiState.value.savedEngine, vm.uiState.value.engineDraft)

        // Mutate and save (including adding a new allowlisted flag)
        vm.applyEnginePreset(EnginePreset.BATTERY)
        vm.upsertFlag("DFIntTaskSchedulerTargetFps", "90", FlagCategory.RENDER)
        vm.upsertFlag("FFlagDebugSkyGray", "true", FlagCategory.RENDER)
        assertTrue(vm.uiState.value.hasUnsavedChanges)

        vm.saveAllChanges()
        advanceUntilIdle()

        assertFalse(vm.uiState.value.hasUnsavedChanges)
        assertEquals(EnginePreset.BATTERY, vm.uiState.value.savedEngine.activePreset)
        assertEquals(
            "90",
            vm.uiState.value.activeFlags.firstOrNull { it.key == "DFIntTaskSchedulerTargetFps" }?.value
        )
        assertEquals(
            "Allowlist 允许项",
            vm.uiState.value.activeFlags.firstOrNull { it.key == "FFlagDebugSkyGray" }?.note
        )
    }

    @Test
    fun `setSimulatedPrivilegeMode updates helperStatus mode and capabilities`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.setSimulatedPrivilegeMode(PrivilegeMode.ROOT)
        advanceUntilIdle()

        assertEquals(PrivilegeMode.ROOT, vm.uiState.value.helperStatus.mode)
        assertTrue(vm.uiState.value.helperStatus.mode.canApplyMods)
        assertTrue(vm.uiState.value.helperStatus.mode.canSyncFlags)

        vm.setSimulatedPrivilegeMode(PrivilegeMode.NONE)
        advanceUntilIdle()

        assertEquals(PrivilegeMode.NONE, vm.uiState.value.helperStatus.mode)
        assertFalse(vm.uiState.value.helperStatus.mode.canSyncFlags)
        assertFalse(vm.uiState.value.helperStatus.mode.canApplyMods)
    }

    @Test
    fun `setFixedSeedHex switches to FIXED mode and updates hex immediately`() = runTest {
        val vm = createViewModel()
        advanceUntilIdle()

        vm.setFixedSeedHex(" #e91e63 ")
        assertEquals(com.flowstrap.mobile.domain.model.ThemeSeedMode.FIXED, vm.uiState.value.themeConfig.seedMode)
        assertEquals("#E91E63", vm.uiState.value.themeConfig.fixedSeedHex)

        vm.setFixedSeedHex("#FF3B82F6")
        assertEquals("#3B82F6", vm.uiState.value.themeConfig.fixedSeedHex)
        advanceUntilIdle()
        assertEquals("#3B82F6", vm.uiState.value.themeConfig.fixedSeedHex)
    }
}

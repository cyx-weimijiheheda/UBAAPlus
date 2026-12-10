package cn.edu.ubaa.plus.ui

import cn.edu.ubaa.plus.api.storage.AppPreferencesStore
import cn.edu.ubaa.plus.testing.TestSettings
import cn.edu.ubaa.plus.ui.screens.menu.*
import cn.edu.ubaa.plus.ui.screens.schedule.isSigninQrOpen
import kotlin.test.*

class QrAndFeatureGroupingTest {
  @Test
  fun `上课二维码从课前十分钟开放到下课`() {
    assertFalse(isSigninQrOpen("08:00", "08:45", 28_199))
    assertTrue(isSigninQrOpen("08:00", "08:45", 28_200))
    assertTrue(isSigninQrOpen("08:00", "08:45", 31_500))
    assertFalse(isSigninQrOpen("08:00", "08:45", 31_501))
    assertFalse(isSigninQrOpen(null, "08:45", 28_200))
  }

  @Test
  fun `图书馆属于学习且分类覆盖全部功能`() {
    assertTrue(isStudyFeature("libbook"))
    assertTrue(isStudyFeature("libservice"))
    assertFalse(isStudyFeature("finance"))
    assertTrue(studyFeatureIds.all { id -> regularFeatureItems().any { it.id == id } })
  }

  @Test
  fun `待办显示独立保存且不改变功能隐藏配置`() {
    TestSettings.installInMemorySettings()
    AppPreferencesStore.setTodoSourceVisible("EXAM", false)
    AppPreferencesStore.setTodoSourceVisible("LIBBOOK", false)
    assertEquals(setOf("EXAM", "LIBBOOK"), AppPreferencesStore.state.value.hiddenTodoSources)
    assertTrue(AppPreferencesStore.state.value.hiddenFeatures.isEmpty())
    val settings = AppPreferencesStore.settings
    AppPreferencesStore.settings = settings
    assertEquals(setOf("EXAM", "LIBBOOK"), AppPreferencesStore.state.value.hiddenTodoSources)
    AppPreferencesStore.setTodoSourceVisible("EXAM", true)
    assertEquals(setOf("LIBBOOK"), AppPreferencesStore.state.value.hiddenTodoSources)
  }
}

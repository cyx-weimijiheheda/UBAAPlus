package cn.edu.ubaa.plus.ui

import cn.edu.ubaa.plus.api.feature.IclassSigninLink
import cn.edu.ubaa.plus.api.storage.AppPreferencesStore
import cn.edu.ubaa.plus.testing.TestSettings
import cn.edu.ubaa.plus.ui.screens.menu.*
import cn.edu.ubaa.plus.ui.screens.schedule.signinOffsetMillis
import cn.edu.ubaa.plus.ui.screens.schedule.signinQrTimestamp
import kotlin.test.*

class QrAndFeatureGroupingTest {
  @Test
  fun `二维码偏移为秒且拒绝负数非法值和溢出`() {
    assertEquals(10000L, signinOffsetMillis("10"))
    assertEquals(0L, signinOffsetMillis("0"))
    for (value in listOf("", "-1", "1.2", "abc", Long.MAX_VALUE.toString())) assertNull(
        signinOffsetMillis(value)
    )
    assertNull(signinQrTimestamp(Long.MAX_VALUE, 1, "10"))
    assertEquals(13000L, signinQrTimestamp(2000, 1000, "10"))
    val link = IclassSigninLink.build("fixture", 10000L + 20000L)
    assertTrue(link.contains("timestamp=30000"))
    assertFalse(link.contains("sessionId"))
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

package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.util.AppLanguage
import com.example.util.LocaleHelper
import com.example.util.ObsidianPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Nocturne", appName)
  }

  @Test
  @Config(qualifiers = "zh-rTW")
  fun `read traditional chinese string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("Nocturne", context.getString(R.string.app_name))
    assertEquals("設定", context.getString(R.string.nav_settings))
    assertEquals("AI 總結與回顧", context.getString(R.string.settings_ai_title))
  }

  @Test
  fun `locale helper persists and wraps selected language`() {
    val base = ApplicationProvider.getApplicationContext<Context>()
    LocaleHelper.saveLanguage(base, AppLanguage.TRADITIONAL_CHINESE)
    assertEquals(AppLanguage.TRADITIONAL_CHINESE, LocaleHelper.getSavedLanguage(base))
    val wrapped = LocaleHelper.wrapContext(base)
    assertEquals("Nocturne", wrapped.getString(R.string.app_name))
    assertEquals("設定", wrapped.getString(R.string.nav_settings))
    LocaleHelper.saveLanguage(base, AppLanguage.SYSTEM)
  }

  @Test
  fun `ai reflection toggle persists in shared preferences`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertTrue(ObsidianPrefs.isAiReflectionEnabled(context))
    ObsidianPrefs.setAiReflectionEnabled(context, false)
    assertFalse(ObsidianPrefs.isAiReflectionEnabled(context))
    ObsidianPrefs.setAiReflectionEnabled(context, true)
    assertTrue(ObsidianPrefs.isAiReflectionEnabled(context))
  }
}

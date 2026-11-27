package cn.edu.ubaa.plus.api.storage

import com.russhwolf.settings.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** 默认自定义主题色（北航蓝 #005BAC）。 */
const val DEFAULT_CUSTOM_BRAND_ARGB: Int = -16753748

/** 应用可选的颜色主题。 */
enum class ThemePalette(val displayName: String) {
  BUAA_BLUE("北航蓝"),
  BIT_GREEN("北理绿"),
  PKU_RED("北大红"),
  THU_PURPLE("清华紫"),
  ROOMMATE_PINK("室友粉"),
  CUSTOM("自定义"),
}

/** 深色模式设置。 */
enum class ThemeMode(val displayName: String) {
  SYSTEM("跟随系统"),
  LIGHT("浅色"),
  DARK("深色"),
}

enum class WidgetColorMode(val displayName: String) {
  WALLPAPER("跟随壁纸"),
  APP("应用配色"),
  CUSTOM("自定义"),
}

/** 功能列表的展示方式。 */
enum class FeatureLayout(val displayName: String) {
  GRID("网格"),
  COMPACT_LIST("紧凑列表"),
}

/** 磨砂材质参数统一使用 0–100；50 为颜色调节的中性值。 */
data class GlassMaterial(
    val contrast: Int = 50,
    val saturation: Int = 50,
    val brightness: Int = 50,
    val opacity: Int = 94,
    val edgeStrength: Int = 35,
) {
  fun normalized() =
      copy(
          contrast = contrast.coerceIn(0, 100),
          saturation = saturation.coerceIn(0, 100),
          brightness = brightness.coerceIn(0, 100),
          opacity = opacity.coerceIn(0, 100),
          edgeStrength = edgeStrength.coerceIn(0, 100),
      )
}

/** 非敏感的用户外观与功能偏好。 */
data class AppPreferences(
    val themePalette: ThemePalette = ThemePalette.BUAA_BLUE,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val widgetThemeMode: ThemeMode = ThemeMode.SYSTEM,
    val widgetColorMode: WidgetColorMode = WidgetColorMode.WALLPAPER,
    val widgetCustomArgb: Int = DEFAULT_CUSTOM_BRAND_ARGB,
    val followWallpaper: Boolean = false,
    val customBrandArgb: Int = DEFAULT_CUSTOM_BRAND_ARGB,
    val glassEnabled: Boolean = true,
    val glassMaterial: GlassMaterial = GlassMaterial(),
    val mysterySwitchEnabled: Boolean = false,
    val backgroundRemindersEnabled: Boolean = true,
    val featureLayout: FeatureLayout = FeatureLayout.GRID,
    val featureOrder: List<String> = emptyList(),
    val hiddenFeatures: Set<String> = emptySet(),
    val hiddenTodoSources: Set<String> = emptySet(),
    val dormCampus: String = "",
    val dormBuilding: String = "",
    val dormRoom: String = "",
)

/** 主题、功能排序/显示、寝室默认值等偏好的统一存储。 */
object AppPreferencesStore {
  private const val KEY_THEME_PALETTE = "app_theme_palette"
  private const val KEY_THEME_MODE = "app_theme_mode"
  private const val KEY_FOLLOW_WALLPAPER = "app_follow_wallpaper"
  private const val KEY_CUSTOM_BRAND_ARGB = "app_theme_custom_argb"
  private const val KEY_GLASS_ENABLED = "app_liquid_glass_enabled"
  private const val KEY_BACKGROUND_REMINDERS = "app_background_reminders_enabled"
  private const val KEY_FEATURE_LAYOUT = "app_feature_layout"
  private const val KEY_FEATURE_ORDER = "app_feature_order"
  private const val KEY_FEATURE_HIDDEN = "app_feature_hidden"
  private const val KEY_DORM_CAMPUS = "dorm_campus"
  private const val KEY_DORM_BUILDING = "dorm_building"
  private const val KEY_DORM_ROOM = "dorm_room"

  private val json = Json { ignoreUnknownKeys = true }
  private var _settings: Settings? = null

  var settings: Settings
    get() = _settings ?: Settings().also { _settings = it }
    set(value) {
      _settings = value
      _state.value = load()
    }

  private val _state by lazy { MutableStateFlow(load()) }
  val state: StateFlow<AppPreferences> by lazy { _state.asStateFlow() }

  fun reload() {
    _state.value = load()
  }

  fun setWidgetAppearance(
      mode: ThemeMode = state.value.widgetThemeMode,
      color: WidgetColorMode = state.value.widgetColorMode,
      argb: Int = state.value.widgetCustomArgb,
  ) {
    settings.putString("widget_theme_mode", mode.name)
    settings.putString("widget_color_mode", color.name)
    settings.putInt("widget_custom_argb", argb)
    _state.value =
        _state.value.copy(widgetThemeMode = mode, widgetColorMode = color, widgetCustomArgb = argb)
  }

  fun setThemePalette(palette: ThemePalette) {
    settings.putString(KEY_THEME_PALETTE, palette.name)
    _state.value = _state.value.copy(themePalette = palette)
  }

  fun setThemeMode(mode: ThemeMode) {
    settings.putString(KEY_THEME_MODE, mode.name)
    _state.value = _state.value.copy(themeMode = mode)
  }

  fun setFollowWallpaper(enabled: Boolean) {
    settings.putBoolean(KEY_FOLLOW_WALLPAPER, enabled)
    _state.value = _state.value.copy(followWallpaper = enabled)
  }

  /** 选择自定义主题色时同时选中 CUSTOM，并关闭跟随壁纸。 */
  fun setCustomBrandColor(argb: Int) {
    settings.putInt(KEY_CUSTOM_BRAND_ARGB, argb)
    settings.putString(KEY_THEME_PALETTE, ThemePalette.CUSTOM.name)
    settings.putBoolean(KEY_FOLLOW_WALLPAPER, false)
    _state.value =
        _state.value.copy(
            customBrandArgb = argb,
            themePalette = ThemePalette.CUSTOM,
            followWallpaper = false,
        )
  }

  fun setMysterySwitchEnabled(enabled: Boolean) {
    settings.putBoolean("app_mystery_switch", enabled)
    _state.value = _state.value.copy(mysterySwitchEnabled = enabled)
  }

  fun setGlassMaterial(material: GlassMaterial) {
    val value = material.normalized()
    settings.putInt("glass_contrast", value.contrast)
    settings.putInt("glass_saturation", value.saturation)
    settings.putInt("glass_brightness", value.brightness)
    settings.putInt("glass_opacity", value.opacity)
    settings.putInt("glass_edge_strength", value.edgeStrength)
    _state.value = _state.value.copy(glassMaterial = value)
  }

  fun setGlassEnabled(enabled: Boolean) {
    settings.putBoolean(KEY_GLASS_ENABLED, enabled)
    _state.value = _state.value.copy(glassEnabled = enabled)
  }

  fun setBackgroundRemindersEnabled(enabled: Boolean) {
    settings.putBoolean(KEY_BACKGROUND_REMINDERS, enabled)
    _state.value = _state.value.copy(backgroundRemindersEnabled = enabled)
  }

  fun setFeatureLayout(layout: FeatureLayout) {
    settings.putString(KEY_FEATURE_LAYOUT, layout.name)
    _state.value = _state.value.copy(featureLayout = layout)
  }

  fun setTodoSourceVisible(source: String, visible: Boolean) {
    val hidden =
        if (visible) _state.value.hiddenTodoSources - source
        else _state.value.hiddenTodoSources + source
    settings.putString("hidden_todo_sources", json.encodeToString(hidden.toList()))
    _state.value = _state.value.copy(hiddenTodoSources = hidden)
  }

  fun setFeatureOrder(order: List<String>) {
    val sanitized = order.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    settings.putString(KEY_FEATURE_ORDER, json.encodeToString(sanitized))
    _state.value = _state.value.copy(featureOrder = sanitized)
  }

  fun setHiddenFeatures(hidden: Set<String>) {
    val sanitized = hidden.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    settings.putString(KEY_FEATURE_HIDDEN, json.encodeToString(sanitized.toList()))
    _state.value = _state.value.copy(hiddenFeatures = sanitized)
  }

  /** 同时更新顺序与隐藏集合，避免排序页连续写入时出现中间状态。 */
  fun updateFeatureCustomization(order: List<String>, hidden: Set<String>) {
    val sanitizedOrder = order.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    val sanitizedHidden = hidden.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    settings.putString(KEY_FEATURE_ORDER, json.encodeToString(sanitizedOrder))
    settings.putString(KEY_FEATURE_HIDDEN, json.encodeToString(sanitizedHidden.toList()))
    _state.value =
        _state.value.copy(featureOrder = sanitizedOrder, hiddenFeatures = sanitizedHidden)
  }

  fun setDormDefaults(campus: String, building: String, room: String) {
    val normalizedCampus = campus.trim()
    val normalizedBuilding = building.trim()
    val normalizedRoom = room.trim()
    settings.putString(KEY_DORM_CAMPUS, normalizedCampus)
    settings.putString(KEY_DORM_BUILDING, normalizedBuilding)
    settings.putString(KEY_DORM_ROOM, normalizedRoom)
    _state.value =
        _state.value.copy(
            dormCampus = normalizedCampus,
            dormBuilding = normalizedBuilding,
            dormRoom = normalizedRoom,
        )
  }

  fun resetFeatureCustomization() {
    settings.remove(KEY_FEATURE_ORDER)
    settings.remove(KEY_FEATURE_HIDDEN)
    _state.value = _state.value.copy(featureOrder = emptyList(), hiddenFeatures = emptySet())
  }

  private fun load(): AppPreferences {
    val palette =
        when (val stored = settings.getString(KEY_THEME_PALETTE, "")) {
          // 兼容旧版本保存的枚举名。
          "BJFU_GREEN" -> ThemePalette.BIT_GREEN
          else -> runCatching { ThemePalette.valueOf(stored) }.getOrDefault(ThemePalette.BUAA_BLUE)
        }
    val mode =
        runCatching { ThemeMode.valueOf(settings.getString(KEY_THEME_MODE, "")) }
            .getOrDefault(ThemeMode.SYSTEM)
    val layout =
        runCatching { FeatureLayout.valueOf(settings.getString(KEY_FEATURE_LAYOUT, "")) }
            .getOrDefault(FeatureLayout.GRID)
    val order =
        runCatching {
              json.decodeFromString<List<String>>(settings.getString(KEY_FEATURE_ORDER, "[]"))
            }
            .getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    val hidden =
        runCatching {
              json.decodeFromString<List<String>>(settings.getString(KEY_FEATURE_HIDDEN, "[]"))
            }
            .getOrDefault(emptyList())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toSet()

    return AppPreferences(
        themePalette = palette,
        themeMode = mode,
        widgetThemeMode =
            runCatching { ThemeMode.valueOf(settings.getString("widget_theme_mode", "")) }
                .getOrDefault(ThemeMode.SYSTEM),
        widgetColorMode =
            runCatching { WidgetColorMode.valueOf(settings.getString("widget_color_mode", "")) }
                .getOrDefault(WidgetColorMode.WALLPAPER),
        widgetCustomArgb = settings.getInt("widget_custom_argb", DEFAULT_CUSTOM_BRAND_ARGB),
        followWallpaper = settings.getBoolean(KEY_FOLLOW_WALLPAPER, false),
        customBrandArgb = settings.getInt(KEY_CUSTOM_BRAND_ARGB, DEFAULT_CUSTOM_BRAND_ARGB),
        glassEnabled = settings.getBoolean(KEY_GLASS_ENABLED, true),
        glassMaterial =
            GlassMaterial(
                    contrast = settings.getInt("glass_contrast", 50),
                    saturation = settings.getInt("glass_saturation", 50),
                    brightness = settings.getInt("glass_brightness", 50),
                    opacity = settings.getInt("glass_opacity", 94),
                    edgeStrength = settings.getInt("glass_edge_strength", 35),
                )
                .normalized(),
        mysterySwitchEnabled = settings.getBoolean("app_mystery_switch", false),
        backgroundRemindersEnabled = settings.getBoolean(KEY_BACKGROUND_REMINDERS, true),
        featureLayout = layout,
        featureOrder = order,
        hiddenFeatures = hidden,
        hiddenTodoSources =
            runCatching {
                  json
                      .decodeFromString<List<String>>(
                          settings.getString("hidden_todo_sources", "[]")
                      )
                      .toSet()
                }
                .getOrDefault(emptySet()),
        dormCampus = settings.getString(KEY_DORM_CAMPUS, ""),
        dormBuilding = settings.getString(KEY_DORM_BUILDING, ""),
        dormRoom = settings.getString(KEY_DORM_ROOM, ""),
    )
  }
}

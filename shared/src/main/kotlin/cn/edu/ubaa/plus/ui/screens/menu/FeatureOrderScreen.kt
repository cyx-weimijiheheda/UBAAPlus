package cn.edu.ubaa.plus.ui.screens.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.ubaa.plus.api.storage.AppPreferencesStore
import cn.edu.ubaa.plus.ui.common.components.UbaaAlertDialog
import cn.edu.ubaa.plus.ui.common.components.UbaaConfirmAction
import cn.edu.ubaa.plus.ui.common.components.UbaaIconAction
import cn.edu.ubaa.plus.ui.common.components.UbaaIconButton
import cn.edu.ubaa.plus.ui.common.components.UbaaSecondaryButton
import cn.edu.ubaa.plus.ui.theme.ubaaGlassSurface

/**
 * 功能排序与显示。
 *
 * 列表分成「显示」和「不显示」两层：开关在两层之间移动功能，上下按钮调整层内顺序。 不使用拖动，避免长按拖动在滚动容器中不跟手。
 */
@Composable
fun FeatureOrderScreen(modifier: Modifier = Modifier) {
  val preferences by AppPreferencesStore.state.collectAsState()
  var study by remember { mutableStateOf(true) }
  val all = remember(study) { regularFeatureItems().filter { isStudyFeature(it.id) == study } }
  val ordered =
      remember(preferences.featureOrder, all) { orderFeatureItems(preferences.featureOrder, all) }
  val visible = ordered.filter { it.id !in preferences.hiddenFeatures }
  val hidden = ordered.filter { it.id in preferences.hiddenFeatures }
  var showResetConfirm by remember { mutableStateOf(false) }

  fun persist(newVisible: List<FeatureItem>, newHidden: List<FeatureItem>) {
    AppPreferencesStore.updateFeatureCustomization(
        order =
            preferences.featureOrder.filter { id -> all.none { it.id == id } } +
                (newVisible + newHidden).map { it.id },
        hidden =
            preferences.hiddenFeatures.filter { id -> all.none { it.id == id } }.toSet() +
                newHidden.map { it.id },
    )
  }

  fun moveVisible(index: Int, delta: Int) {
    persist(swapped(visible, index, delta), hidden)
  }

  fun moveHidden(index: Int, delta: Int) {
    persist(visible, swapped(hidden, index, delta))
  }

  Column(
      modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    cn.edu.ubaa.plus.ui.common.components.UbaaSegmentedTabs(
        labels = listOf("学习", "生活"),
        selectedIndex = if (study) 0 else 1,
        onSelected = { study = it == 0 },
    )
    Text(
        text = "上方是功能页显示的功能，下方是隐藏的功能。开关在两层之间移动功能，↑ / ↓ 调整顺序。",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    FeatureSectionHeader("显示的功能（${visible.size}）")
    if (visible.isEmpty()) {
      EmptySectionHint("所有功能都已隐藏，功能页会是空的。")
    } else {
      visible.forEachIndexed { index, feature ->
        FeatureOrderRow(
            feature = feature,
            visible = true,
            canMoveUp = index > 0,
            canMoveDown = index < visible.lastIndex,
            onMoveUp = { moveVisible(index, -1) },
            onMoveDown = { moveVisible(index, 1) },
            onVisibilityChange = { checked ->
              if (checked) {
                persist(visible + feature, hidden - feature)
              } else {
                persist(visible - feature, hidden + feature)
              }
            },
        )
      }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

    FeatureSectionHeader("不显示的功能（${hidden.size}）")
    if (hidden.isEmpty()) {
      EmptySectionHint("没有被隐藏的功能。")
    } else {
      hidden.forEachIndexed { index, feature ->
        FeatureOrderRow(
            feature = feature,
            visible = false,
            canMoveUp = index > 0,
            canMoveDown = index < hidden.lastIndex,
            onMoveUp = { moveHidden(index, -1) },
            onMoveDown = { moveHidden(index, 1) },
            onVisibilityChange = { checked ->
              if (checked) {
                persist(visible + feature, hidden - feature)
              } else {
                persist(visible - feature, hidden + feature)
              }
            },
        )
      }
    }

    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
    UbaaSecondaryButton(
        onClick = { showResetConfirm = true },
        modifier = Modifier.fillMaxWidth(),
    ) {
      Text("恢复默认顺序与显示")
    }
  }

  if (showResetConfirm) {
    UbaaAlertDialog(
        onDismissRequest = { showResetConfirm = false },
        title = { Text("恢复默认设置") },
        text = { Text("当前栏目将恢复默认顺序并显示全部功能。") },
        confirmButton = {
          UbaaConfirmAction(
              onClick = {
                showResetConfirm = false
                persist(all, emptyList())
              },
              description = "恢复默认",
          )
        },
        dismissButton = {
          UbaaIconAction(
              onClick = { showResetConfirm = false },
              description = "取消",
              icon = Icons.Default.Close,
          )
        },
    )
  }
}

@Composable
private fun FeatureSectionHeader(title: String) {
  Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.padding(top = 4.dp),
  )
}

@Composable
private fun EmptySectionHint(text: String) {
  Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(vertical = 6.dp),
  )
}

@Composable
private fun FeatureOrderRow(
    feature: FeatureItem,
    visible: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onVisibilityChange: (Boolean) -> Unit,
) {
  Card(
      modifier = Modifier.ubaaGlassSurface().fillMaxWidth(),
      colors =
          CardDefaults.cardColors(
              containerColor =
                  if (visible) MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f)
                  else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
          ),
  ) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = RowHeight)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Icon(
          imageVector = feature.icon,
          contentDescription = null,
          tint =
              if (visible) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(24.dp),
      )
      Column(modifier = Modifier.weight(1f)) {
        Text(
            text = feature.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = feature.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
      }
      Switch(
          checked = visible,
          onCheckedChange = onVisibilityChange,
          modifier = Modifier.semantics { contentDescription = "${feature.title}显示" },
      )
      UbaaIconButton(
          onClick = onMoveUp,
          enabled = canMoveUp,
          modifier = Modifier.size(48.dp),
      ) {
        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "上移")
      }
      UbaaIconButton(
          onClick = onMoveDown,
          enabled = canMoveDown,
          modifier = Modifier.size(48.dp),
      ) {
        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "下移")
      }
    }
  }
}

private fun <T> swapped(items: List<T>, index: Int, delta: Int): List<T> {
  val target = index + delta
  if (index !in items.indices || target !in items.indices) return items
  return items.toMutableList().apply {
    val current = this[index]
    this[index] = this[target]
    this[target] = current
  }
}

private val RowHeight = 64.dp

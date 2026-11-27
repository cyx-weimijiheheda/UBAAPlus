package cn.edu.ubaa.plus.ui.common.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.edu.ubaa.plus.ui.theme.ubaaLiquidGlass

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppTopBar(
    title: String,
    canNavigateBack: Boolean,
    onNavigationIconClick: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    loading: Boolean = false,
    warning: Boolean = false,
    onWarningClick: () -> Unit = {},
) {
  Box(
      modifier = modifier.fillMaxWidth().ubaaLiquidGlass(shape = RectangleShape, outlined = false)
  ) {
    TopAppBar(
        expandedHeight = 56.dp,
        title = {
          Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Text(
                title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (warning)
                UbaaIconButton(
                    onClick = onWarningClick,
                    modifier = Modifier.semantics { contentDescription = "查看加载问题" },
                ) {
                  Surface(
                      color = Color(0xFFE0AA32),
                      shape = androidx.compose.foundation.shape.RoundedCornerShape(4.dp),
                  ) {
                    Text(
                        "!",
                        color = Color.Black,
                        modifier = Modifier.size(22.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                  }
                }
            else if (loading)
                UbaaProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
          }
        },
        navigationIcon = {
          if (canNavigateBack) {
            UbaaIconButton(onClick = onNavigationIconClick) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
            }
          }
        },
        actions = actions,
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
                titleContentColor = MaterialTheme.colorScheme.onSurface,
                navigationIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            ),
    )
  }
}

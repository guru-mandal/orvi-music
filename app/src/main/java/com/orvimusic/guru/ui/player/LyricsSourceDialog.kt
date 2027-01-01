package com.orvimusic.guru.ui.player

import com.orvimusic.guru.ui.common.roundedViewport
import com.orvimusic.guru.ui.skin.SkinCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Refresh
import com.orvimusic.guru.ui.theme.ThemedFilledTonalButton as FilledTonalButton
import com.orvimusic.guru.ui.theme.ThemedIcon as Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.orvimusic.guru.R
import com.orvimusic.guru.data.local.LyricsProvider
import com.orvimusic.guru.data.lyrics.LyricsSyncType
import com.orvimusic.guru.ui.common.ExpressiveModalSheet
import com.orvimusic.guru.ui.common.ExpressiveSegmentedOptionRow
import com.orvimusic.guru.ui.common.GroupGap
import com.orvimusic.guru.ui.common.groupPositionFor

@Composable
fun LyricsSourceDialog(
    currentSource: String?,
    currentProvider: LyricsProvider?,
    providerStatuses: Map<LyricsProvider, LyricsSyncType> = emptyMap(),
    onSelectProvider: (LyricsProvider) -> Unit,
    onTryAnotherSource: () -> Unit,
    onDismiss: () -> Unit,
) {
    val providers = LyricsProvider.entries

    ExpressiveModalSheet(
        title = stringResource(R.string.ly_source_title),
        subtitle = currentSource?.takeIf { it.isNotBlank() }?.let { stringResource(R.string.ly_source_current, it) },
        icon = Icons.Rounded.Lyrics,
        onDismiss = onDismiss,
    ) {
        FilledTonalButton(
            onClick = {
                onTryAnotherSource()
                onDismiss()
            },
            modifier = Modifier.fillMaxWidth(),
            shape = SkinCornerShape(20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.ly_try_another_source),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.ly_try_another_source_sub),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        Text(
            text = stringResource(R.string.ly_source_all_header),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 8.dp),
        )

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 400.dp).roundedViewport(),
            verticalArrangement = Arrangement.spacedBy(GroupGap),
        ) {
            itemsIndexed(
                providers,
                key = { _, provider -> provider.id },
            ) { index, provider ->
                val isSelected = provider == currentProvider
                val status = providerStatuses[provider]
                val statusText = if (provider == LyricsProvider.AUTO) {
                    "Auto"
                } else {
                    status?.label
                }

                ExpressiveSegmentedOptionRow(
                    selected = isSelected,
                    position = groupPositionFor(index, providers.size),
                    title = provider.title,
                    subtitle = provider.subtitle,
                    badge = statusText,
                    onClick = {
                        onSelectProvider(provider)
                        onDismiss()
                    },
                )
            }
        }
    }
}

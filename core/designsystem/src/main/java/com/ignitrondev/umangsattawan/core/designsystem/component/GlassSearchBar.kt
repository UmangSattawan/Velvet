/*
 * Copyright (c) 2026 Velvet
 */
package com.ignitrondev.umangsattawan.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.ignitrondev.umangsattawan.core.designsystem.R
import com.ignitrondev.umangsattawan.core.designsystem.icon.AuralisIcons
import com.ignitrondev.umangsattawan.core.designsystem.theme.AuralisTheme

/**
 * Capsule glass search bar with a liquid Hydra-split clear button:
 * - When [query] is empty, the search capsule spans 100% width with zero clutter inside.
 * - As soon as text is typed, the capsule smoothly shrinks horizontally while a detached circular
 *   floating glass `×` orb buds/splits out from the right edge with spring mitosis physics.
 * - Tapping the detached orb clears the query and smoothly merges it back into the capsule.
 */
@Composable
fun GlassSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
) {
    val colors = AuralisTheme.colors
    val spacing = AuralisTheme.spacing
    val focusManager = LocalFocusManager.current
    val hasQuery = query.isNotEmpty()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
            shape = AuralisTheme.shapes.capsule,
            style = GlassStyle.Floating,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = placeholder,
                    ) { focusRequester.requestFocus() }
                    .padding(horizontal = spacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = AuralisIcons.Search,
                    contentDescription = null,
                    tint = colors.contentSecondary,
                    modifier = Modifier.size(21.dp),
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = spacing.md),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = AuralisTheme.typography.body,
                            color = colors.contentTertiary,
                            maxLines = 1,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = AuralisTheme.typography.body.copy(color = colors.contentPrimary),
                        cursorBrush = SolidColor(colors.contentPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                focusManager.clearFocus()
                                onSearch(query)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                            .testTag("search_input_field"),
                    )
                }
            }
        }

        // Detached circular floating glass orb that buds/splits out from the right edge of the capsule
        AnimatedVisibility(
            visible = hasQuery,
            enter = expandHorizontally(
                expandFrom = Alignment.Start,
                animationSpec = spring(dampingRatio = 0.70f, stiffness = Spring.StiffnessMediumLow),
            ) + slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMediumLow),
                initialOffsetX = { -it },
            ) + scaleIn(
                animationSpec = spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium),
                initialScale = 0.25f,
            ) + fadeIn(spring(stiffness = Spring.StiffnessMedium)),
            exit = shrinkHorizontally(
                shrinkTowards = Alignment.Start,
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium),
            ) + slideOutHorizontally(
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                targetOffsetX = { -it },
            ) + scaleOut(
                animationSpec = spring(stiffness = Spring.StiffnessMedium),
                targetScale = 0.25f,
            ) + fadeOut(spring(stiffness = Spring.StiffnessMedium)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.width(10.dp))
                GlassIconButton(
                    icon = AuralisIcons.Close,
                    contentDescription = stringResource(R.string.core_designsystem_clear_search),
                    onClick = { onQueryChange("") },
                    size = 52.dp,
                    style = GlassStyle.Floating,
                    modifier = Modifier.testTag("search_clear_orb"),
                )
            }
        }
    }
}

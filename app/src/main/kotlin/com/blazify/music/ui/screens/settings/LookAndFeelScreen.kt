/**
 * Blazify Project (C) 2026
 * Licensed under GPL-3.0 | See NOTICE for contributors
 */

package com.blazify.music.ui.screens.settings

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.blazify.music.LocalPlayerAwareWindowInsets
import com.blazify.music.LocalPlayerConnection
import com.blazify.music.R
import com.blazify.music.constants.AppBarHeight
import com.blazify.music.constants.DarkModeKey
import com.blazify.music.constants.DefaultOpenTabKey
import com.blazify.music.constants.DynamicThemeKey
import com.blazify.music.constants.GridItemSize
import com.blazify.music.constants.GridItemsSizeKey
import com.blazify.music.constants.MiniPlayerDesignKey
import com.blazify.music.constants.NavBarStyle
import com.blazify.music.constants.NavBarStyleKey
import com.blazify.music.constants.PlayerDesignKey
import com.blazify.music.constants.PureBlackKey
import com.blazify.music.constants.PureBlackMiniPlayerKey
import com.blazify.music.constants.SelectedThemeColorKey
import com.blazify.music.constants.SliderStyle
import com.blazify.music.constants.SliderStyleKey
import com.blazify.music.constants.SquigglySliderKey
import com.blazify.music.constants.ShowHomeGreetingKey
import com.blazify.music.constants.ShowHomeSearchBarKey
import com.blazify.music.constants.SlimNavBarKey
import com.blazify.music.ui.component.EnumDialog
import com.blazify.music.ui.component.Material3SettingsGroup
import com.blazify.music.ui.component.Material3SettingsItem
import com.blazify.music.ui.player.MiniPlayerDesign
import com.blazify.music.ui.player.PlayerDesign
import com.blazify.music.ui.theme.BlazeThemeColor
import com.blazify.music.ui.theme.DefaultThemeColor
import com.blazify.music.utils.rememberEnumPreference
import com.blazify.music.utils.rememberPreference

/** Tabs of the Look & Feel hub. */
private enum class LookFeelTab(val labelRes: Int) {
    THEME(R.string.theme),
    PLAYER(R.string.player),
    MINI(R.string.mini_player),
    HOME(R.string.home),
}

/**
 * Unified personalization hub: one live phone-frame preview pinned on top, with tabbed
 * controls below. The preview reuses [ThemePhoneFrame] + [ThemePhonePreview]; the controls
 * reuse [ThemeControls] and [MiniPlayerDesignPicker], so edits reflect instantly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookAndFeelScreen(
    navController: NavController,
) {
    // ── Theme state (mirrors ThemeScreen so the preview + controls stay in sync) ──
    val (darkMode, onDarkModeChange) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (pureBlack, onPureBlackChangeRaw) = rememberPreference(PureBlackKey, defaultValue = true)
    val (_, onPureBlackMiniPlayerChange) = rememberPreference(PureBlackMiniPlayerKey, defaultValue = true)
    val (selectedThemeColorInt, onSelectedThemeColorChange) =
        rememberPreference(SelectedThemeColorKey, BlazeThemeColor.toArgb())
    val (_, onDynamicThemeChange) = rememberPreference(DynamicThemeKey, defaultValue = true)
    val selectedThemeColor = Color(selectedThemeColorInt)

    val onPureBlackChange: (Boolean) -> Unit = { enabled ->
        onPureBlackChangeRaw(enabled)
        onPureBlackMiniPlayerChange(enabled)
    }
    val handleColorSelection: (Color) -> Unit = { color ->
        onSelectedThemeColorChange(color.toArgb())
        onDynamicThemeChange(color == DefaultThemeColor)
    }

    // ── Mini-player state ──
    val (miniPlayerDesignId, onMiniPlayerDesignChange) =
        rememberPreference(MiniPlayerDesignKey, defaultValue = "")
    val selectedMiniPlayerDesign = remember(miniPlayerDesignId) { MiniPlayerDesign.fromId(miniPlayerDesignId) }

    // ── Player state ──
    val (playerDesignId) = rememberPreference(PlayerDesignKey, PlayerDesign.CLASSIC.id)
    val playerDesign = remember(playerDesignId) {
        PlayerDesign.entries.firstOrNull { it.id == playerDesignId } ?: PlayerDesign.CLASSIC
    }
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(SliderStyleKey, SliderStyle.SLIM)
    // Squiggly is a variant of WAVY rather than its own style, so it rides along.
    val (squigglySlider, onSquigglySliderChange) = rememberPreference(SquigglySliderKey, defaultValue = false)
    var showSliderStyleDialog by rememberSaveable { mutableStateOf(false) }
    val playerConnection = LocalPlayerConnection.current

    // ── Home / layout state ──
    val (defaultOpenTab, onDefaultOpenTabChange) =
        rememberEnumPreference(DefaultOpenTabKey, NavigationTab.HOME)
    var showDefaultOpenTabDialog by rememberSaveable { mutableStateOf(false) }
    val (gridItemSize, onGridItemSizeChange) =
        rememberEnumPreference(GridItemsSizeKey, GridItemSize.SMALL)
    var showGridSizeDialog by rememberSaveable { mutableStateOf(false) }
    val (slimNavBar, onSlimNavBarChange) = rememberPreference(SlimNavBarKey, defaultValue = false)
    val (navBarStyle, onNavBarStyleChange) = rememberEnumPreference(NavBarStyleKey, NavBarStyle.PILL)
    var showNavBarStyleDialog by rememberSaveable { mutableStateOf(false) }
    val (showHomeGreeting, onShowHomeGreetingChange) = rememberPreference(ShowHomeGreetingKey, defaultValue = true)
    val (festivalTouches, onFestivalTouchesChange) =
        rememberPreference(com.blazify.music.constants.FestivalTouchesKey, defaultValue = true)
    val (showHomeSearchBar, onShowHomeSearchBarChange) = rememberPreference(ShowHomeSearchBarKey, defaultValue = true)

    var tab by rememberSaveable { mutableStateOf(LookFeelTab.THEME) }

    // Preview frame scales with the screen (responsive) and leaves room for the tabs + controls.
    val configuration = LocalConfiguration.current
    val screenHeightDp = configuration.screenHeightDp.toFloat()
    // Sideways the preview stands beside the controls, so it may use the whole height.
    val sideBySide = configuration.screenWidthDp > configuration.screenHeightDp
    val frameHeight =
        if (sideBySide) {
            (screenHeightDp * 0.92f).coerceIn(180f, 460f).dp
        } else {
            (screenHeightDp * 0.48f).coerceIn(260f, 480f).dp
        }

    val controls: @Composable () -> Unit = {
            Crossfade(targetState = tab, label = "lookfeel-controls") { active ->
                when (active) {
                    LookFeelTab.THEME ->
                        ThemeControls(
                            darkMode = darkMode,
                            onDarkModeChange = onDarkModeChange,
                            pureBlack = pureBlack,
                            onPureBlackChange = onPureBlackChange,
                            selectedThemeColor = selectedThemeColor,
                            onSelectedThemeColorChange = handleColorSelection,
                        )

                    LookFeelTab.PLAYER ->
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            Material3SettingsGroup(
                                items = listOf(
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.palette),
                                        title = { Text(stringResource(R.string.player_theme)) },
                                        description = { Text(stringResource(playerDesign.nameRes)) },
                                        onClick = { navController.navigate("settings/appearance/player_design") },
                                    ),
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.sliders),
                                        title = { Text(stringResource(R.string.player_slider_style)) },
                                        description = { Text(sliderStyle.label(squigglySlider)) },
                                        onClick = { showSliderStyleDialog = true },
                                    ),
                                ),
                            )
                        }

                    LookFeelTab.HOME ->
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            Material3SettingsGroup(
                                items = listOf(
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.home_outlined),
                                        title = { Text(stringResource(R.string.default_open_tab)) },
                                        description = { Text(defaultOpenTab.label()) },
                                        onClick = { showDefaultOpenTabDialog = true },
                                    ),
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.grid_view),
                                        title = { Text(stringResource(R.string.grid_cell_size)) },
                                        description = { Text(gridItemSize.label()) },
                                        onClick = { showGridSizeDialog = true },
                                    ),
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.nav_bar),
                                        title = { Text(stringResource(R.string.nav_bar_style)) },
                                        description = { Text(navBarStyle.label()) },
                                        onClick = { showNavBarStyleDialog = true },
                                    ),
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.nav_bar),
                                        title = { Text(stringResource(R.string.slim_navbar)) },
                                        trailingContent = {
                                            Switch(checked = slimNavBar, onCheckedChange = onSlimNavBarChange)
                                        },
                                        onClick = { onSlimNavBarChange(!slimNavBar) },
                                    ),
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.home_outlined),
                                        title = { Text(stringResource(R.string.show_home_greeting)) },
                                        description = { Text(stringResource(R.string.show_home_greeting_desc)) },
                                        trailingContent = {
                                            Switch(checked = showHomeGreeting, onCheckedChange = onShowHomeGreetingChange)
                                        },
                                        onClick = { onShowHomeGreetingChange(!showHomeGreeting) },
                                    ),
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.search),
                                        title = { Text(stringResource(R.string.show_home_search_bar)) },
                                        description = { Text(stringResource(R.string.show_home_search_bar_desc)) },
                                        trailingContent = {
                                            Switch(checked = showHomeSearchBar, onCheckedChange = onShowHomeSearchBarChange)
                                        },
                                        onClick = { onShowHomeSearchBarChange(!showHomeSearchBar) },
                                    ),
                                    Material3SettingsItem(
                                        icon = painterResource(R.drawable.celebration),
                                        title = { Text(stringResource(R.string.festival_touches)) },
                                        description = { Text(stringResource(R.string.festival_touches_desc)) },
                                        trailingContent = {
                                            Switch(checked = festivalTouches, onCheckedChange = onFestivalTouchesChange)
                                        },
                                        onClick = { onFestivalTouchesChange(!festivalTouches) },
                                    ),
                                ),
                            )
                        }

                    LookFeelTab.MINI ->
                        Column(Modifier.fillMaxWidth()) {
                            MiniPlayerDesignPicker(
                                selected = selectedMiniPlayerDesign,
                                onSelect = { onMiniPlayerDesignChange(it.id) },
                            )
                            Spacer(Modifier.height(8.dp))
                            MiniPlayerButtonsPicker(design = selectedMiniPlayerDesign)
                        }
                }
            }
    }

    val preview: @Composable (Dp) -> Unit = { height ->
        ThemePhoneMock(
            height = height,
            // The player preview is drawn at a full phone's size, the others at their own
            // smaller one; either way the mock-up is scaled, never squeezed.
            baseWidth = if (tab == LookFeelTab.PLAYER) MockPhoneWidth else SmallMockWidth,
        ) {
            when (tab) {
                LookFeelTab.PLAYER -> LivePreview(playerDesign, playerConnection)
                else -> ThemePhonePreview(
                    darkMode = darkMode,
                    pureBlack = pureBlack,
                    themeColor = selectedThemeColor,
                )
            }
        }
    }

    // Sideways: the phone on the left, the tabs and their controls scrolling on the right.
    if (sideBySide) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                // Keep clear of the mini player and the navigation bar at the bottom.
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom))
                // The title bar floats over this screen, so everything starts below its real
                // height — 56dp left the tabs tucked under it.
                .padding(top = AppBarHeight + 8.dp, bottom = 8.dp),
        ) {
            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                // Whatever height this half really has, minus a little air — so the phone always
                // sits above the mini player instead of running behind it.
                preview((maxHeight - 8.dp).coerceAtMost(frameHeight))
            }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // The tabs stay put; only what is under them scrolls, so they cannot be
                // scrolled out of reach and a card is never chopped off at the top. The strip
                // gets the page's own background, or the cards would show through the gaps
                // between the pills as they pass behind it.
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(bottom = 8.dp),
                ) {
                    LookFeelTabRow(selected = tab, onSelect = { tab = it })
                }
                Spacer(Modifier.height(8.dp))
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    controls()
                    // Room to scroll the last card clear of the mini player.
                    Spacer(Modifier.height(96.dp))
                }
            }
        }
    } else {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
            .padding(top = AppBarHeight + 8.dp)
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(12.dp))

        // ── Pinned live preview (interior switches with the active tab) ──
        preview(frameHeight)
        Spacer(Modifier.height(18.dp))

        // ── Tab strip ──
        LookFeelTabRow(selected = tab, onSelect = { tab = it })
        Spacer(Modifier.height(16.dp))

        // ── Controls for the active tab ──
        controls()

        // Clear the now-playing mini-player + nav bar.
        Spacer(Modifier.windowInsetsBottomHeight(LocalPlayerAwareWindowInsets.current))
        Spacer(Modifier.height(24.dp))
    }
    }

    TopAppBar(
        title = { Text(stringResource(R.string.look_and_feel)) },
        navigationIcon = {
            IconButton(onClick = { navController.navigateUp() }) {
                Icon(
                    painter = painterResource(R.drawable.arrow_back),
                    contentDescription = stringResource(R.string.cd_back),
                )
            }
        },
    )

    if (showSliderStyleDialog) {
        SliderStyleDialog(
            current = sliderStyle,
            squiggly = squigglySlider,
            onSelect = { style, squig ->
                onSliderStyleChange(style)
                onSquigglySliderChange(squig)
                showSliderStyleDialog = false
            },
            onDismiss = { showSliderStyleDialog = false },
        )
    }

    if (showDefaultOpenTabDialog) {
        EnumDialog(
            onDismiss = { showDefaultOpenTabDialog = false },
            onSelect = {
                onDefaultOpenTabChange(it)
                showDefaultOpenTabDialog = false
            },
            title = stringResource(R.string.default_open_tab),
            current = defaultOpenTab,
            values = NavigationTab.entries.toList(),
            valueText = { it.label() },
        )
    }

    if (showNavBarStyleDialog) {
        EnumDialog(
            onDismiss = { showNavBarStyleDialog = false },
            onSelect = { onNavBarStyleChange(it); showNavBarStyleDialog = false },
            title = stringResource(R.string.nav_bar_style),
            current = navBarStyle,
            values = NavBarStyle.entries.toList(),
            valueText = { it.label() },
        )
    }

    if (showGridSizeDialog) {
        EnumDialog(
            onDismiss = { showGridSizeDialog = false },
            onSelect = {
                onGridItemSizeChange(it)
                showGridSizeDialog = false
            },
            title = stringResource(R.string.grid_cell_size),
            current = gridItemSize,
            values = GridItemSize.entries.toList(),
            valueText = { it.label() },
        )
    }
}

@Composable
private fun NavigationTab.label(): String = when (this) {
    NavigationTab.HOME -> stringResource(R.string.home)
    NavigationTab.SEARCH -> stringResource(R.string.search)
    NavigationTab.LIBRARY -> stringResource(R.string.filter_library)
}

@Composable
private fun SliderStyle.label(squiggly: Boolean): String = when (this) {
    SliderStyle.DEFAULT -> stringResource(R.string.slider_style_capsule)
    SliderStyle.WAVY ->
        if (squiggly) stringResource(R.string.squiggly) else stringResource(R.string.wavy)
    SliderStyle.SLIM -> stringResource(R.string.slim)
}

@Composable
private fun NavBarStyle.label(): String = when (this) {
    NavBarStyle.PILL -> stringResource(R.string.nav_style_pill)
    NavBarStyle.GRADIENT -> stringResource(R.string.nav_style_gradient)
    NavBarStyle.UNDERLINE -> stringResource(R.string.nav_style_underline)
    NavBarStyle.OUTLINED -> stringResource(R.string.nav_style_outlined)
}

@Composable
private fun GridItemSize.label(): String = when (this) {
    GridItemSize.BIG -> stringResource(R.string.big)
    GridItemSize.SMALL -> stringResource(R.string.small)
}

/** Amber pill tab strip; horizontally scrollable so it scales to any number of tabs. */
@Composable
private fun LookFeelTabRow(
    selected: LookFeelTab,
    onSelect: (LookFeelTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LookFeelTab.entries.forEach { t ->
            val active = t == selected
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .clickable { onSelect(t) }
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(t.labelRes),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

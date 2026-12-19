package top.yukonga.miuix.demo

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTopAppBar
import top.yukonga.miuix.kmp.basic.TopAppBar
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.nav.core.NavController
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.NavKey
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.ThemeController

private enum class Page(val label: String, val icon: ImageVector) {
    Device("设备信息", MiuixIcons.Symbol.HomeScreen.toImageVector()),
    Settings("设置", MiuixIcons.Symbol.Settings.toImageVector()),
}

/**
 * Navigation routes rendered by the official Miuix [NavDisplay]. [Main] is the tab host;
 * [About] is a second-level page pushed on top of it. Because each route owns a full
 * screen (top bar + content + bottom bar), a push/pop slides the whole screen together
 * and predictive back follows the finger 1:1 — both driven by the nav runtime.
 */
@Serializable
private sealed interface Route : NavKey {
    @Serializable data object Main : Route
    @Serializable data object About : Route
}

@Composable
fun MiuixDemoApp() {
    var currentPage by rememberSaveable { mutableStateOf(Page.Device) }

    val context = LocalContext.current
    // Seeded synchronously from SharedPreferences so the first frame already
    // uses the saved appearance (no light/dark flash on launch).
    var themeMode by remember { mutableStateOf(AppThemeMode.load(context)) }
    // ThemeController exposes colorSchemeMode as read-only, so a mode change
    // recreates the controller; MiuixTheme then recomposes with the new scheme.
    val themeController = remember(themeMode) {
        ThemeController(colorSchemeMode = themeMode.colorSchemeMode)
    }

    var blurBars by remember { mutableStateOf(AppSettings.loadBarBlur(context)) }
    var predictiveBackEnabled by remember {
        mutableStateOf(AppSettings.loadPredictiveBack(context))
    }

    val isDark = themeMode.resolveDark(isSystemInDarkTheme())

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    MiuixTheme(controller = themeController) {
        // The nav back stack: one base tab-host entry + pushed second-level pages.
        val backStack = rememberNavBackStack<Route>(Route.Main)
        val navController = remember(backStack) { NavController(backStack) }

        // Predictive-back toggle: NavDisplay drives the preview through the dispatcher in
        // LocalNavigationEventDispatcherOwner. When the toggle is off we give it a disabled
        // child dispatcher (back falls through to the plain BackHandler below).
        val parentOwner = LocalNavigationEventDispatcherOwner.current
        val scopedOwner = remember(parentOwner) {
            val parent = parentOwner?.navigationEventDispatcher
            if (parent != null) {
                val dispatcher = NavigationEventDispatcher(parent)
                object : NavigationEventDispatcherOwner {
                    override val navigationEventDispatcher: NavigationEventDispatcher = dispatcher
                }
            } else null
        }
        if (scopedOwner != null) {
            SideEffect {
                scopedOwner.navigationEventDispatcher.isEnabled = predictiveBackEnabled
            }
            DisposableEffect(scopedOwner) {
                onDispose { scopedOwner.navigationEventDispatcher.dispose() }
            }
        }
        val navBackOwner = if (predictiveBackEnabled) scopedOwner ?: parentOwner else scopedOwner
        val navContent: @Composable () -> Unit = {
            NavDisplay(
                backStack = backStack,
                modifier = Modifier.fillMaxSize(),
                onBack = { navController.pop() },
                transition = NavTransitions.MiuixDefault,
                effects = NavDisplayEffects(
                    cornerClipRadius = rememberNavSystemCornerRadius(),
                    dimAmount = 0f,
                    backdropColor = MiuixTheme.colorScheme.surface,
                ),
            ) {
                entry<Route.Main> {
                    MainScreen(
                        currentPage = currentPage,
                        onPageChange = { currentPage = it },
                        onShowAbout = { navController.push(Route.About) },
                        isDark = isDark,
                        themeMode = themeMode,
                        onThemeModeChange = { newMode ->
                            themeMode = newMode
                            AppThemeMode.save(context, newMode)
                        },
                        blurBars = blurBars,
                        onBlurBarsChange = { enabled ->
                            blurBars = enabled
                            AppSettings.saveBarBlur(context, enabled)
                        },
                        predictiveBackEnabled = predictiveBackEnabled,
                        onPredictiveBackChange = { enabled ->
                            predictiveBackEnabled = enabled
                            AppSettings.savePredictiveBack(context, enabled)
                        },
                    )
                }
                entry<Route.About> {
                    AboutPage(onBack = { navController.pop() })
                }
            }
        }
        if (navBackOwner != null) {
            androidx.compose.runtime.CompositionLocalProvider(
                LocalNavigationEventDispatcherOwner provides navBackOwner,
                content = navContent,
            )
        } else {
            navContent()
        }

        // When predictive preview is off, NavDisplay's handler is disabled; a plain
        // BackHandler keeps 返回 working (without the finger-follow preview).
        if (!predictiveBackEnabled) {
            BackHandler(enabled = backStack.size > 1) { navController.pop() }
        }
        // Back on the tab host returns to the first tab instead of exiting.
        BackHandler(enabled = backStack.size == 1 && currentPage != Page.Device) {
            currentPage = Page.Device
        }
    }
}

/** Theme/translucent styling shared by the frosted top and bottom bars. */
@Composable
private fun rememberBarStyle(blurBars: Boolean): BarStyle {
    val backdrop = rememberLayerBackdrop()
    val density = LocalDensity.current
    val color = if (blurBars) {
        MiuixTheme.colorScheme.surface.copy(alpha = 0.72f)
    } else {
        MiuixTheme.colorScheme.surface
    }
    val modifier = if (blurBars) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = { blur(24f * density.density) },
        )
    } else {
        Modifier
    }
    return BarStyle(color, modifier, backdrop)
}

private class BarStyle(
    val color: Color,
    val blurModifier: Modifier,
    val backdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
)

/** The tab host: large title + bottom navigation + the tab pages. */
@Composable
private fun MainScreen(
    currentPage: Page,
    onPageChange: (Page) -> Unit,
    onShowAbout: () -> Unit,
    isDark: Boolean,
    themeMode: AppThemeMode,
    onThemeModeChange: (AppThemeMode) -> Unit,
    blurBars: Boolean,
    onBlurBarsChange: (Boolean) -> Unit,
    predictiveBackEnabled: Boolean,
    onPredictiveBackChange: (Boolean) -> Unit,
) {
    val bar = rememberBarStyle(blurBars)
    val scrollBehavior = key(currentPage) { MiuixScrollBehavior() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = if (currentPage == Page.Device) "Miuix Demo" else currentPage.label,
                largeTitle = if (currentPage == Page.Device) "Miuix Demo" else currentPage.label,
                color = bar.color,
                modifier = bar.blurModifier,
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(bar.blurModifier)
                    .background(bar.color),
            ) {
                NavigationBar(color = Color.Transparent) {
                    Page.entries.forEach { page ->
                        NavigationBarItem(
                            selected = currentPage == page,
                            onClick = { onPageChange(page) },
                            icon = page.icon,
                            label = page.label,
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(bar.backdrop)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            AnimatedContent(
                targetState = currentPage,
                transitionSpec = PageTransitions.spec { initial, target ->
                    if (target.ordinal >= initial.ordinal) {
                        PageTransitions.Kind.PagerForward
                    } else {
                        PageTransitions.Kind.PagerBackward
                    }
                },
                label = "tabTransition",
            ) { targetPage ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MiuixTheme.colorScheme.surface),
                ) {
                    when (targetPage) {
                        Page.Device -> DeviceInfoPage(innerPadding = innerPadding, isDark = isDark)
                        Page.Settings -> SettingsPage(
                            innerPadding = innerPadding,
                            themeMode = themeMode,
                            onThemeModeChange = onThemeModeChange,
                            blurBars = blurBars,
                            onBlurBarsChange = onBlurBarsChange,
                            predictiveBackEnabled = predictiveBackEnabled,
                            onPredictiveBackChange = onPredictiveBackChange,
                            onShowAbout = onShowAbout,
                        )
                    }
                }
            }
        }
    }
}

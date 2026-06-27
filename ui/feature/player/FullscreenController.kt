@Composable
fun FullscreenController(
    isFullscreen: Boolean,
    onFullscreenChange: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity ?: return

    val orientationObserver = remember {
        OrientationEventListener(context) { angle ->
            val isLandscape = angle in 60..120 || angle in 240..300
            onFullscreenChange(isLandscape)
        }
    }

    LaunchedEffect(Unit) { orientationObserver.enable() }
    DisposableEffect(Unit) { onDispose { orientationObserver.disable() } }

    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .apply {
                    hide(WindowInsetsCompat.Type.systemBars())
                    systemBarsBehavior =
                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                }
        } else {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED // Restaurado a UNSPECIFIED
            WindowCompat.getInsetsController(activity.window, activity.window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
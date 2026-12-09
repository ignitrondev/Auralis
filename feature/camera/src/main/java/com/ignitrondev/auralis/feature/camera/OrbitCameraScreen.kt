package com.ignitrondev.auralis.feature.camera

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.ZoomState
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.ignitrondev.auralis.core.designsystem.component.Artwork
import com.ignitrondev.auralis.core.designsystem.component.GlassButton
import com.ignitrondev.auralis.core.designsystem.component.GlassChip
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassLayers
import com.ignitrondev.auralis.core.designsystem.component.GlassSegmentedControl
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersColorScheme
import com.ignitrondev.auralis.core.designsystem.theme.OrbitersPaletteExtractor
import com.ignitrondev.auralis.domain.model.MusicAlbum
import com.ignitrondev.auralis.domain.model.MusicPlaylist
import com.ignitrondev.auralis.core.designsystem.R as DesignR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.abs

private data class PickedGalleryPhoto(
    val bitmap: Bitmap,
    val mask: Bitmap?,
    val foregroundCutout: Bitmap?,
    val blurredBackdrop: Bitmap,
    val bounds: OrbitSubjectBounds?,
    val photoScheme: OrbitersColorScheme? = null,
)

@Composable
fun OrbitCameraDestination(
    onClose: () -> Unit,
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OrbitCameraViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    OrbitCameraScreen(
        state = state,
        onClose = onClose,
        onSignIn = onSignIn,
        onRetryLiked = viewModel::retry,
        onSelectLiked = viewModel::selectLikedSongs,
        onSelectAlbum = viewModel::selectAlbum,
        onSelectPlaylist = viewModel::selectPlaylist,
        onToggleCustomSong = viewModel::toggleCustomSong,
        onClearCustomSongs = viewModel::clearCustomSongs,
        onApplyCustomSongs = viewModel::applyCustomSongs,
        onLoadSavedAlbums = viewModel::loadSavedAlbums,
        onAlbumQueryChange = viewModel::onAlbumSearchQueryChange,
        onSelectBackgroundMode = viewModel::selectBackgroundMode,
        onToggleLens = viewModel::toggleLens,
        onCaptureStarted = viewModel::markCapturing,
        onCaptureResult = viewModel::markCaptureResult,
        onClearCaptureStatus = viewModel::clearCaptureStatus,
        modifier = modifier,
    )
}

@Composable
fun OrbitCameraScreen(
    state: OrbitCameraUiState,
    onClose: () -> Unit,
    onSignIn: () -> Unit,
    onRetryLiked: () -> Unit,
    onSelectLiked: () -> Unit,
    onSelectAlbum: (MusicAlbum) -> Unit,
    onSelectPlaylist: (MusicPlaylist) -> Unit,
    onToggleCustomSong: (OrbitCardSpec) -> Unit,
    onClearCustomSongs: () -> Unit,
    onApplyCustomSongs: () -> Unit,
    onLoadSavedAlbums: () -> Unit,
    onAlbumQueryChange: (String) -> Unit,
    onSelectBackgroundMode: (OrbitBackgroundMode) -> Unit,
    onToggleLens: () -> Unit,
    onCaptureStarted: () -> Unit,
    onCaptureResult: (Boolean) -> Unit,
    onClearCaptureStatus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    var permissionRequested by remember { mutableStateOf(false) }
    var cameraActive by remember { mutableStateOf(false) }
    var pendingOpenCamera by remember { mutableStateOf(false) }
    var pickedPhoto by remember { mutableStateOf<PickedGalleryPhoto?>(null) }
    var loadingGalleryPhoto by remember { mutableStateOf(false) }
    var galleryErrorVisible by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
        if (granted && pendingOpenCamera) {
            cameraActive = true
        }
        pendingOpenCamera = false
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        cameraActive = false
        loadingGalleryPhoto = true
        galleryErrorVisible = false
        scope.launch {
            val loaded = withContext(Dispatchers.Default) {
                val bitmap = loadGalleryBitmap(context, uri) ?: return@withContext null
                val segmentation = SingleImageSelfieSegmenter.segment(
                    bitmap = bitmap,
                    cacheKey = uri.toString(),
                    context = context,
                )
                val cutout = segmentation?.decontaminatedCutout
                    ?: OrbitPhotoCompositor.createForegroundCutout(bitmap, segmentation?.mask)
                val blurred = OrbitPhotoCompositor.createBlurredBackdrop(bitmap)
                val extractedPhotoScheme = OrbitersPaletteExtractor.extractFromBitmap(bitmap)
                PickedGalleryPhoto(
                    bitmap = bitmap,
                    mask = segmentation?.mask,
                    foregroundCutout = cutout,
                    blurredBackdrop = blurred,
                    bounds = segmentation?.subjectBounds,
                    photoScheme = extractedPhotoScheme,
                )
            }
            loadingGalleryPhoto = false
            if (loaded != null) {
                pickedPhoto = loaded
            } else {
                galleryErrorVisible = true
            }
        }
    }

    val launchGalleryPicker = {
        cameraActive = false
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    val openLiveCamera = {
        if (hasCameraPermission) {
            cameraActive = true
        } else {
            pendingOpenCamera = true
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(galleryErrorVisible) {
        if (galleryErrorVisible) {
            delay(2_200L)
            galleryErrorVisible = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        if (pickedPhoto != null || (cameraActive && hasCameraPermission)) {
            ActiveOrbitCameraView(
                state = state,
                hasCameraPermission = hasCameraPermission && cameraActive,
                pickedPhoto = pickedPhoto,
                loadingGalleryPhoto = loadingGalleryPhoto,
                galleryErrorVisible = galleryErrorVisible,
                onPickFromGallery = launchGalleryPicker,
                onClearPickedPhoto = {
                    pickedPhoto = null
                    cameraActive = false
                },
                onClose = onClose,
                onSignIn = onSignIn,
                onRetryLiked = onRetryLiked,
                onSelectLiked = onSelectLiked,
                onSelectAlbum = onSelectAlbum,
                onSelectPlaylist = onSelectPlaylist,
                onToggleCustomSong = onToggleCustomSong,
                onClearCustomSongs = onClearCustomSongs,
                onApplyCustomSongs = onApplyCustomSongs,
                onLoadSavedAlbums = onLoadSavedAlbums,
                onAlbumQueryChange = onAlbumQueryChange,
                onSelectBackgroundMode = onSelectBackgroundMode,
                onToggleLens = onToggleLens,
                onCaptureStarted = onCaptureStarted,
                onCaptureResult = onCaptureResult,
                onClearCaptureStatus = onClearCaptureStatus,
            )
        } else {
            OrbitStudioStartView(
                hasCameraPermission = hasCameraPermission,
                canOpenSettings = permissionRequested && !hasCameraPermission,
                loadingGalleryPhoto = loadingGalleryPhoto,
                onPickFromGallery = launchGalleryPicker,
                onOpenCamera = openLiveCamera,
                onOpenSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(intent)
                },
                onClose = onClose,
            )
        }
    }
}

@Composable
private fun ActiveOrbitCameraView(
    state: OrbitCameraUiState,
    hasCameraPermission: Boolean,
    pickedPhoto: PickedGalleryPhoto?,
    loadingGalleryPhoto: Boolean,
    galleryErrorVisible: Boolean,
    onPickFromGallery: () -> Unit,
    onClearPickedPhoto: () -> Unit,
    onClose: () -> Unit,
    onSignIn: () -> Unit,
    onRetryLiked: () -> Unit,
    onSelectLiked: () -> Unit,
    onSelectAlbum: (MusicAlbum) -> Unit,
    onSelectPlaylist: (MusicPlaylist) -> Unit,
    onToggleCustomSong: (OrbitCardSpec) -> Unit,
    onClearCustomSongs: () -> Unit,
    onApplyCustomSongs: () -> Unit,
    onLoadSavedAlbums: () -> Unit,
    onAlbumQueryChange: (String) -> Unit,
    onSelectBackgroundMode: (OrbitBackgroundMode) -> Unit,
    onToggleLens: () -> Unit,
    onCaptureStarted: () -> Unit,
    onCaptureResult: (Boolean) -> Unit,
    onClearCaptureStatus: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val liveAdaptiveScheme = AuralisTheme.adaptive

    LaunchedEffect(context) {
        OrbitStudioSettingsStore.load(context)
    }
    val studioSettings by OrbitStudioSettingsStore.state.collectAsStateWithLifecycle()
    val themeScheme = studioSettings.colorTheme.resolveScheme(
        albumScheme = liveAdaptiveScheme,
        photoScheme = pickedPhoto?.photoScheme,
    )
    var lockedScheme by remember { mutableStateOf<OrbitersColorScheme?>(null) }
    LaunchedEffect(studioSettings.paletteLocked) {
        lockedScheme = if (studioSettings.paletteLocked) {
            lockedScheme ?: themeScheme
        } else {
            null
        }
    }
    val adaptiveScheme = if (studioSettings.paletteLocked) {
        lockedScheme ?: themeScheme
    } else {
        themeScheme
    }

    val renderer = remember { OrbitCardRenderer() }
    val liveSegmenter = remember(context) { LiveSelfieSegmenter(context.applicationContext) }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
    val orbitersLogo = remember(context) {
        ResourcesCompat.getDrawable(context.resources, DesignR.drawable.orbiters_mark, null)
    }
    var showSourcePicker by remember { mutableStateOf(false) }
    var showStudioSettings by remember { mutableStateOf(false) }
    var featuredArtworkRaw by remember { mutableStateOf<Bitmap?>(null) }
    var featuredArtworkBackdrop by remember { mutableStateOf<Bitmap?>(null) }
    var galleryBlurredBackdrop by remember(pickedPhoto) { mutableStateOf(pickedPhoto?.blurredBackdrop) }
    var photoFraming by remember(pickedPhoto) { mutableStateOf(OrbitPhotoFraming()) }

    LaunchedEffect(state.featuredArtworkUri) {
        val uri = state.featuredArtworkUri
        featuredArtworkRaw = if (uri.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                loadArtworkBitmap(context, uri)
            }
        }
    }

    LaunchedEffect(featuredArtworkRaw, studioSettings.backgroundBlur) {
        val raw = featuredArtworkRaw
        if (raw == null || raw.isRecycled) {
            featuredArtworkBackdrop = null
            return@LaunchedEffect
        }
        delay(40L)
        featuredArtworkBackdrop = withContext(Dispatchers.Default) {
            OrbitPhotoCompositor.createBlurredBackdrop(raw, studioSettings.backgroundBlur)
        }
    }

    LaunchedEffect(pickedPhoto, studioSettings.backgroundBlur) {
        val photo = pickedPhoto ?: return@LaunchedEffect
        delay(50L)
        galleryBlurredBackdrop = withContext(Dispatchers.Default) {
            OrbitPhotoCompositor.createBlurredBackdrop(photo.bitmap, studioSettings.backgroundBlur)
        }
    }

    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraUnavailable by remember { mutableStateOf(false) }
    var minZoomRatio by remember { mutableFloatStateOf(1f) }
    var currentZoomRatio by remember { mutableFloatStateOf(1f) }

    var liveSubjectMask by remember { mutableStateOf<Bitmap?>(null) }
    var liveSubjectBounds by remember { mutableStateOf<OrbitSubjectBounds?>(null) }
    var orbitPhase by remember { mutableFloatStateOf(0f) }
    var flashVisible by remember { mutableStateOf(false) }
    var artworks by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }

    val visibleCards = remember(state.cards, studioSettings.cardCount) {
        state.cards.take(studioSettings.cardCount)
    }
    val currentLensFacing by rememberUpdatedState(state.lensFacing)
    val currentCards by rememberUpdatedState(visibleCards)
    val currentSettings by rememberUpdatedState(studioSettings)
    val isCapturing = state.captureStatus == OrbitCaptureStatus.Capturing
    val isGalleryMode = pickedPhoto != null

    val pendingCaptureAction = remember { mutableStateOf<(() -> Unit)?>(null) }
    val legacyStorageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pendingCaptureAction.value
        pendingCaptureAction.value = null
        if (granted) {
            action?.invoke()
        } else {
            onCaptureResult(false)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            liveSegmenter.close()
            analysisExecutor.shutdown()
        }
    }

    LaunchedEffect(state.cards) {
        if (state.cards.isEmpty()) {
            artworks = emptyMap()
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) {
            val map = LinkedHashMap<String, Bitmap>(state.cards.size)
            for (card in state.cards) {
                val bitmap = loadArtworkBitmap(context, card.artworkUri)
                if (bitmap != null) {
                    map[card.trackId] = bitmap
                }
            }
            map
        }
        artworks = loaded
    }

    LaunchedEffect(isCapturing, studioSettings.autoRotationEnabled) {
        if (isCapturing || !studioSettings.autoRotationEnabled) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSeconds = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    val speed = currentSettings.rotationSpeed
                    if (speed > 0f) {
                        orbitPhase += dtSeconds * OrbitLayoutEngine.DEFAULT_ORBIT_SPEED_RAD_PER_SEC * speed
                    }
                }
                lastFrameNanos = frameNanos
            }
        }
    }

    LaunchedEffect(state.lensFacing) {
        liveSubjectMask = null
        liveSubjectBounds = null
    }

    LaunchedEffect(state.captureStatus) {
        if (state.captureStatus == OrbitCaptureStatus.Saved || state.captureStatus == OrbitCaptureStatus.Failed) {
            delay(2_200L)
            onClearCaptureStatus()
        }
    }

    LaunchedEffect(flashVisible) {
        if (flashVisible) {
            delay(140L)
            flashVisible = false
        }
    }

    DisposableEffect(previewView, state.lensFacing, lifecycleOwner, isGalleryMode, hasCameraPermission) {
        if (isGalleryMode || !hasCameraPermission) {
            return@DisposableEffect onDispose {}
        }
        val targetPreviewView = previewView ?: return@DisposableEffect onDispose {}
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var providerRef: ProcessCameraProvider? = null
        var zoomLiveData: LiveData<ZoomState>? = null
        val zoomObserver = Observer<ZoomState> { zoom ->
            minZoomRatio = zoom.minZoomRatio
            currentZoomRatio = zoom.zoomRatio
        }
        var active = true

        providerFuture.addListener(
            {
                if (!active) return@addListener
                val provider = try {
                    providerFuture.get()
                } catch (_: Throwable) {
                    cameraUnavailable = true
                    return@addListener
                }
                providerRef = provider

                val requestedSelector = CameraSelector.Builder()
                    .requireLensFacing(state.lensFacing)
                    .build()
                val selector = when {
                    provider.hasCamera(requestedSelector) -> requestedSelector
                    provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                    provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> {
                        cameraUnavailable = true
                        return@addListener
                    }
                }

                val previewResolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .build()
                val preview = Preview.Builder()
                    .setResolutionSelector(previewResolution)
                    .build()
                    .also {
                        it.surfaceProvider = targetPreviewView.surfaceProvider
                    }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                val analysisResolution = ResolutionSelector.Builder()
                    .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(360, 480),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build()
                var emptySubjectFrames = 0
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolution)
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { useCase ->
                        useCase.setAnalyzer(analysisExecutor) { proxy ->
                            val isFront = currentLensFacing == CameraSelector.LENS_FACING_FRONT
                            liveSegmenter.analyze(
                                imageProxy = proxy,
                                mirrorHorizontally = isFront,
                                callbackExecutor = analysisExecutor,
                            ) { result ->
                                mainExecutor.execute {
                                    if (active) {
                                        liveSubjectMask = result.mask
                                        val detected = result.subjectBounds
                                        if (detected != null) {
                                            emptySubjectFrames = 0
                                            liveSubjectBounds = OrbitLayoutEngine.smoothBounds(
                                                previous = liveSubjectBounds,
                                                current = detected,
                                                factor = 0.38f,
                                            )
                                        } else {
                                            emptySubjectFrames++
                                            if (emptySubjectFrames >= 6) {
                                                liveSubjectBounds = null
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                try {
                    provider.unbindAll()
                    val camera = try {
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, capture, analysis)
                    } catch (_: Throwable) {
                        provider.unbindAll()
                        provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                    }
                    boundCamera = camera
                    imageCapture = capture
                    cameraUnavailable = false
                    zoomLiveData = camera.cameraInfo.zoomState.also { liveData ->
                        liveData.observe(lifecycleOwner, zoomObserver)
                    }
                } catch (_: Throwable) {
                    cameraUnavailable = true
                }
            },
            mainExecutor,
        )

        onDispose {
            active = false
            zoomLiveData?.removeObserver(zoomObserver)
            providerRef?.unbindAll()
            boundCamera = null
            imageCapture = null
        }
    }

    fun executeGallerySave(selected: PickedGalleryPhoto) {
        val frozenPhase = orbitPhase
        val frozenCards = currentCards
        val frozenArtworks = artworks
        val frozenSettings = currentSettings
        val frozenMode = frozenSettings.backgroundMode
        val frozenScheme = adaptiveScheme
        val frozenArtworkBg = featuredArtworkBackdrop
        val frozenBlur = galleryBlurredBackdrop ?: selected.blurredBackdrop

        onCaptureStarted()
        flashVisible = true

        scope.launch {
            val saved = withContext(Dispatchers.Default) {
                val composited = OrbitPhotoCompositor.composite(
                    photo = selected.bitmap,
                    subjectMask = selected.mask,
                    cards = frozenCards,
                    artworks = frozenArtworks,
                    phaseRadians = frozenPhase,
                    subjectBounds = selected.bounds,
                    foregroundCutout = selected.foregroundCutout,
                    blurredBackdrop = frozenBlur,
                    backgroundMode = frozenMode,
                    adaptiveScheme = frozenScheme,
                    artworkBackdrop = frozenArtworkBg,
                    settings = frozenSettings,
                    logoDrawable = if (frozenSettings.watermarkEnabled) {
                        orbitersLogo?.constantState?.newDrawable()?.mutate() ?: orbitersLogo
                    } else {
                        null
                    },
                    sourceLabel = state.sourceLabel,
                )
                OrbitPhotoCompositor.saveToGallery(context, composited) != null
            }
            onCaptureResult(saved)
        }
    }

    fun executeLiveCapture() {
        val captureUseCase = imageCapture ?: run {
            onCaptureResult(false)
            return
        }
        val frozenPhase = orbitPhase
        val frozenCards = currentCards
        val frozenArtworks = artworks
        val frozenBounds = liveSubjectBounds
        val frozenSettings = currentSettings
        val frozenMode = frozenSettings.backgroundMode
        val frozenScheme = adaptiveScheme
        val frozenArtworkBg = featuredArtworkBackdrop
        val mirrorFront = currentLensFacing == CameraSelector.LENS_FACING_FRONT

        onCaptureStarted()
        flashVisible = true

        captureUseCase.takePicture(
            analysisExecutor,
            object : ImageCapture.OnImageCapturedCallback() {
                override fun onCaptureSuccess(image: ImageProxy) {
                    scope.launch {
                        val saved = withContext(Dispatchers.Default) {
                            val photo = try {
                                OrbitPhotoCompositor.decodeAndOrient(image, mirrorHorizontally = mirrorFront)
                            } finally {
                                image.close()
                            } ?: return@withContext false

                            val needSegmentation = frozenSettings.subjectMaskingEnabled &&
                                (frozenCards.isNotEmpty() || frozenMode != OrbitBackgroundMode.Original)
                            val segmentation = if (needSegmentation) {
                                SingleImageSelfieSegmenter.segment(photo, context = context)
                            } else {
                                null
                            }
                            val composited = OrbitPhotoCompositor.composite(
                                photo = photo,
                                subjectMask = segmentation?.mask,
                                cards = frozenCards,
                                artworks = frozenArtworks,
                                phaseRadians = frozenPhase,
                                subjectBounds = segmentation?.subjectBounds ?: frozenBounds,
                                foregroundCutout = segmentation?.decontaminatedCutout,
                                backgroundMode = frozenMode,
                                adaptiveScheme = frozenScheme,
                                artworkBackdrop = frozenArtworkBg,
                                settings = frozenSettings,
                                logoDrawable = if (frozenSettings.watermarkEnabled) {
                                    orbitersLogo?.constantState?.newDrawable()?.mutate() ?: orbitersLogo
                                } else {
                                    null
                                },
                                sourceLabel = state.sourceLabel,
                            )
                            OrbitPhotoCompositor.saveToGallery(context, composited) != null
                        }
                        onCaptureResult(saved)
                    }
                }

                override fun onError(exception: ImageCaptureException) {
                    onCaptureResult(false)
                }
            },
        )
    }

    fun triggerCapture() {
        if (isCapturing || loadingGalleryPhoto) return
        val action: () -> Unit = {
            if (pickedPhoto != null) {
                executeGallerySave(pickedPhoto)
            } else {
                executeLiveCapture()
            }
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                pendingCaptureAction.value = action
                legacyStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                return
            }
        }
        action()
    }

    val activeMask = pickedPhoto?.mask ?: liveSubjectMask
    val activeBounds = pickedPhoto?.bounds ?: liveSubjectBounds

    Box(modifier = Modifier.fillMaxSize()) {
        if (pickedPhoto == null && !cameraUnavailable && hasCameraPermission) {
            AndroidView(
                factory = { ctx ->
                    PreviewView(ctx).apply {
                        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }.also { previewView = it }
                },
                onRelease = { released ->
                    if (previewView === released) {
                        previewView = null
                    }
                },
                modifier = Modifier.fillMaxSize(),
            )
        }

        GlassLayers(
            transparentBackground = !isGalleryMode,
            modifier = Modifier
            .fillMaxSize()
            .pointerInput(pickedPhoto) {
                if (pickedPhoto != null) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextZoom = (photoFraming.zoom * zoom).coerceIn(1f, 3f)
                        val zoomed = photoFraming.copy(zoom = nextZoom)
                        photoFraming = OrbitLayoutEngine.applyPanDelta(
                            framing = zoomed,
                            dragX = pan.x,
                            dragY = pan.y,
                            sourceWidth = pickedPhoto.bitmap.width,
                            sourceHeight = pickedPhoto.bitmap.height,
                            viewportWidth = size.width.toFloat(),
                            viewportHeight = size.height.toFloat(),
                        )
                    }
                } else {
                    detectHorizontalDragGestures { _, dragAmount ->
                        orbitPhase += dragAmount * 0.006f
                    }
                }
            }
            .pointerInput(pickedPhoto) {
                if (pickedPhoto != null) {
                    detectTapGestures(
                        onDoubleTap = {
                            photoFraming = OrbitPhotoFraming()
                        },
                    )
                }
            },
        overlay = {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = AuralisTheme.spacing.lg, vertical = AuralisTheme.spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                GlassIconButton(
                    icon = AuralisIcons.Close,
                    contentDescription = stringResource(R.string.feature_camera_close),
                    onClick = onClose,
                    style = GlassStyle.Floating,
                )

                StatusPill(
                    source = state.source,
                    likedSongs = state.likedSongs,
                    onSignIn = onSignIn,
                    onRetry = onRetryLiked,
                    onOpenPicker = {
                        onLoadSavedAlbums()
                        showSourcePicker = true
                    },
                    modifier = Modifier.weight(1f, fill = false).padding(horizontal = AuralisTheme.spacing.sm),
                )

                if (isGalleryMode) {
                    GlassIconButton(
                        icon = AuralisIcons.Camera,
                        contentDescription = stringResource(R.string.feature_camera_back_to_camera),
                        onClick = onClearPickedPhoto,
                        style = GlassStyle.Floating,
                    )
                } else {
                    GlassIconButton(
                        icon = AuralisIcons.FlipCamera,
                        contentDescription = stringResource(R.string.feature_camera_flip),
                        onClick = onToggleLens,
                        style = GlassStyle.Floating,
                    )
                }
            }

            GlassIconButton(
                icon = AuralisIcons.Settings,
                contentDescription = stringResource(R.string.feature_camera_settings_open),
                onClick = { showStudioSettings = true },
                style = GlassStyle.Floating,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 68.dp, end = AuralisTheme.spacing.lg),
            )

            val toastText = when {
                galleryErrorVisible -> stringResource(R.string.feature_camera_gallery_failed)
                state.captureStatus == OrbitCaptureStatus.Saved -> stringResource(R.string.feature_camera_saved)
                state.captureStatus == OrbitCaptureStatus.Failed -> stringResource(R.string.feature_camera_capture_failed)
                else -> null
            }

            AnimatedVisibility(
                visible = toastText != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 168.dp),
            ) {
                GlassSurface(shape = AuralisTheme.shapes.capsule, style = GlassStyle.Floating) {
                    Text(
                        text = toastText.orEmpty(),
                        style = AuralisTheme.typography.label,
                        color = AuralisTheme.colors.contentPrimary,
                        modifier = Modifier.padding(horizontal = AuralisTheme.spacing.lg, vertical = AuralisTheme.spacing.sm),
                    )
                }
            }

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = AuralisTheme.spacing.xl, start = AuralisTheme.spacing.lg, end = AuralisTheme.spacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.md),
            ) {
                val ultrawideLabel = OrbitLayoutEngine.formatUltrawideLabel(minZoomRatio)
                if (ultrawideLabel != null && !cameraUnavailable && !isGalleryMode) {
                    ZoomSelectorPill(
                        ultrawideLabel = ultrawideLabel,
                        minZoomRatio = minZoomRatio,
                        currentZoomRatio = currentZoomRatio,
                        onSelectZoom = { ratio ->
                            boundCamera?.cameraControl?.setZoomRatio(ratio)
                        },
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = AuralisTheme.spacing.xs),
                    horizontalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.xs),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(OrbitVisualPreset.entries) { preset ->
                        GlassChip(
                            label = orbitPresetLabel(preset),
                            selected = studioSettings.activePreset == preset,
                            onClick = {
                                OrbitStudioSettingsStore.update(context) { preset.applyTo(it) }
                                onSelectBackgroundMode(OrbitStudioSettingsStore.state.value.backgroundMode)
                            },
                        )
                    }
                }

                GlassSegmentedControl(
                    options = OrbitBackgroundMode.entries,
                    selected = studioSettings.backgroundMode,
                    labelOf = { mode ->
                        when (mode) {
                            OrbitBackgroundMode.Original -> stringResource(R.string.feature_camera_bg_original)
                            OrbitBackgroundMode.Adaptive -> stringResource(R.string.feature_camera_bg_adaptive)
                            OrbitBackgroundMode.Artwork -> stringResource(R.string.feature_camera_bg_artwork)
                            OrbitBackgroundMode.Hybrid -> stringResource(R.string.feature_camera_bg_hybrid)
                        }
                    },
                    onSelect = { mode ->
                        onSelectBackgroundMode(mode)
                        OrbitStudioSettingsStore.update(context) { it.copy(backgroundMode = mode) }
                    },
                    modifier = Modifier.padding(horizontal = AuralisTheme.spacing.xs),
                )

                Box(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = AuralisTheme.spacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    GlassIconButton(
                        icon = AuralisIcons.PhotoLibrary,
                        contentDescription = stringResource(R.string.feature_camera_pick_gallery),
                        onClick = onPickFromGallery,
                        enabled = !isCapturing && !loadingGalleryPhoto,
                        size = 54.dp,
                        style = GlassStyle.Floating,
                        modifier = Modifier.align(Alignment.CenterStart),
                    )

                    ShutterButton(
                        enabled = (isGalleryMode || !cameraUnavailable) && !isCapturing && !loadingGalleryPhoto,
                        capturing = isCapturing,
                        isSaveMode = isGalleryMode,
                        onClick = ::triggerCapture,
                    )

                    GlassIconButton(
                        icon = AuralisIcons.Album,
                        contentDescription = stringResource(R.string.feature_camera_choose_source),
                        onClick = {
                            onLoadSavedAlbums()
                            showSourcePicker = true
                        },
                        enabled = !isCapturing && !loadingGalleryPhoto,
                        size = 54.dp,
                        style = GlassStyle.Floating,
                        modifier = Modifier.align(Alignment.CenterEnd),
                    )
                }
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (pickedPhoto != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val mappedBounds = OrbitLayoutEngine.mapBoundsToViewport(
                        bounds = activeBounds,
                        sourceWidth = pickedPhoto.bitmap.width,
                        sourceHeight = pickedPhoto.bitmap.height,
                        viewportWidth = size.width,
                        viewportHeight = size.height,
                        framing = photoFraming,
                    )
                    val ringGeometry = OrbitLayoutEngine.computeRingGeometry(
                        viewportWidth = size.width,
                        viewportHeight = size.height,
                        subjectBounds = mappedBounds,
                        settings = studioSettings,
                    )
                    val placements = OrbitLayoutEngine.computePlacements(
                        count = visibleCards.size,
                        phaseRadians = orbitPhase,
                        viewportWidth = size.width,
                        viewportHeight = size.height,
                        subjectBounds = mappedBounds,
                        settings = studioSettings,
                    )
                    val activeBlur = galleryBlurredBackdrop ?: pickedPhoto.blurredBackdrop
                    renderer.drawOrbitScene(
                        canvas = drawContext.canvas.nativeCanvas,
                        cards = visibleCards,
                        artworks = artworks,
                        placements = placements,
                        subjectMask = activeMask,
                        sourcePhoto = pickedPhoto.bitmap,
                        foregroundCutout = pickedPhoto.foregroundCutout,
                        blurredBackground = activeBlur,
                        blurredForeground = activeBlur,
                        backgroundMode = studioSettings.backgroundMode,
                        adaptiveScheme = adaptiveScheme,
                        artworkBackdrop = featuredArtworkBackdrop,
                        ringGeometry = ringGeometry,
                        settings = studioSettings,
                        photoFraming = photoFraming,
                        isLivePreview = false,
                    )
                }
            } else if (cameraUnavailable) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(AuralisTheme.colors.background),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.feature_camera_unavailable),
                        style = AuralisTheme.typography.body,
                        color = AuralisTheme.colors.contentSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(AuralisTheme.spacing.xl),
                    )
                }
            } else {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val mappedBounds = if (activeMask != null && !activeMask.isRecycled) {
                        OrbitLayoutEngine.mapBoundsToViewport(
                            bounds = activeBounds,
                            sourceWidth = activeMask.width,
                            sourceHeight = activeMask.height,
                            viewportWidth = size.width,
                            viewportHeight = size.height,
                        )
                    } else {
                        activeBounds
                    }
                    val ringGeometry = OrbitLayoutEngine.computeRingGeometry(
                        viewportWidth = size.width,
                        viewportHeight = size.height,
                        subjectBounds = mappedBounds,
                        settings = studioSettings,
                    )
                    val placements = OrbitLayoutEngine.computePlacements(
                        count = visibleCards.size,
                        phaseRadians = orbitPhase,
                        viewportWidth = size.width,
                        viewportHeight = size.height,
                        subjectBounds = mappedBounds,
                        settings = studioSettings,
                    )
                    renderer.drawOrbitScene(
                        canvas = drawContext.canvas.nativeCanvas,
                        cards = visibleCards,
                        artworks = artworks,
                        placements = placements,
                        subjectMask = activeMask,
                        foregroundCutout = null,
                        backgroundMode = studioSettings.backgroundMode,
                        adaptiveScheme = adaptiveScheme,
                        artworkBackdrop = featuredArtworkBackdrop,
                        ringGeometry = ringGeometry,
                        settings = studioSettings,
                        isLivePreview = true,
                    )
                }
            }

            if (loadingGalleryPhoto) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp),
                    )
                }
            }

            val flashAlpha by animateFloatAsState(
                targetValue = if (flashVisible) 0.7f else 0f,
                label = "shutterFlash",
            )
            if (flashAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = flashAlpha)),
                )
            }
        }
        }
    }

    if (showSourcePicker) {
        OrbitSourcePickerSheet(
            selectedSource = state.source,
            pickerState = state.albumPicker,
            onQueryChange = onAlbumQueryChange,
            onSelectLiked = {
                onSelectLiked()
                showSourcePicker = false
            },
            onSelectAlbum = { album ->
                onSelectAlbum(album)
                showSourcePicker = false
            },
            onSelectPlaylist = { playlist ->
                onSelectPlaylist(playlist)
                showSourcePicker = false
            },
            onToggleSong = onToggleCustomSong,
            onClearSongs = onClearCustomSongs,
            onApplySongs = {
                onApplyCustomSongs()
                showSourcePicker = false
            },
            onDismiss = { showSourcePicker = false },
        )
    }

    if (showStudioSettings) {
        OrbitStudioSettingsSheet(
            settings = studioSettings,
            onUpdate = { transform ->
                OrbitStudioSettingsStore.update(context, transform)
                val updatedMode = OrbitStudioSettingsStore.state.value.backgroundMode
                onSelectBackgroundMode(updatedMode)
            },
            onReset = {
                OrbitStudioSettingsStore.reset(context)
                onSelectBackgroundMode(OrbitStudioSettings().backgroundMode)
            },
            onDismiss = { showStudioSettings = false },
        )
    }
}

@Composable
private fun StatusPill(
    source: OrbitSource,
    likedSongs: OrbitLikedSongsState,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors

    GlassSurface(modifier = modifier, shape = AuralisTheme.shapes.capsule, style = GlassStyle.Floating) {
        Row(
            modifier = Modifier
                .clickable(
                    onClick = when (likedSongs) {
                        OrbitLikedSongsState.SignedOut -> onSignIn
                        OrbitLikedSongsState.Error -> onRetry
                        else -> onOpenPicker
                    },
                )
                .padding(horizontal = spacing.md, vertical = spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.xs + spacing.xxs),
        ) {
            Image(
                painter = painterResource(DesignR.drawable.orbiters_mark),
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            when (likedSongs) {
                OrbitLikedSongsState.Loading -> {
                    Text(
                        text = stringResource(R.string.feature_camera_loading_source),
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OrbitLikedSongsState.SignedOut -> {
                    Text(
                        text = stringResource(R.string.feature_camera_sign_in_prompt),
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OrbitLikedSongsState.Empty -> {
                    Text(
                        text = stringResource(R.string.feature_camera_empty_liked),
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                OrbitLikedSongsState.Error -> {
                    Text(
                        text = stringResource(R.string.feature_camera_error_source),
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                is OrbitLikedSongsState.Ready -> {
                    val label = when (source) {
                        OrbitSource.LikedSongs -> stringResource(R.string.feature_camera_orbiting_count, likedSongs.cards.size)
                        is OrbitSource.Album -> source.title
                        is OrbitSource.Playlist -> source.title
                        is OrbitSource.CustomSongs -> stringResource(R.string.feature_camera_custom_orbiting_count, likedSongs.cards.size)
                    }
                    Text(
                        text = label,
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private enum class PickerTab {
    Songs,
    Playlists,
    Albums,
}

@Composable
private fun OrbitSourcePickerSheet(
    selectedSource: OrbitSource,
    pickerState: OrbitAlbumPickerState,
    onQueryChange: (String) -> Unit,
    onSelectLiked: () -> Unit,
    onSelectAlbum: (MusicAlbum) -> Unit,
    onSelectPlaylist: (MusicPlaylist) -> Unit,
    onToggleSong: (OrbitCardSpec) -> Unit,
    onClearSongs: () -> Unit,
    onApplySongs: () -> Unit,
    onDismiss: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors
    val adaptive = AuralisTheme.adaptive
    var activeTab by remember { mutableStateOf(PickerTab.Songs) }
    val showingSearch = pickerState.query.isNotBlank()
    val albums = if (showingSearch) pickerState.searchResults else pickerState.savedAlbums
    val playlists = if (showingSearch) pickerState.searchPlaylists else pickerState.savedPlaylists
    val songs = if (showingSearch) pickerState.searchSongs else pickerState.suggestedSongs
    val isLoading = if (showingSearch) pickerState.searching else pickerState.loadingSaved
    val selectedSongIds = remember(pickerState.selectedSongs) {
        pickerState.selectedSongs.map { it.trackId }.toSet()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = onDismiss)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss,
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            GlassSurface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = spacing.md, vertical = spacing.md)
                    .navigationBarsPadding()
                    .imePadding()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = AuralisTheme.shapes.extraLarge,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(spacing.xl),
                    verticalArrangement = Arrangement.spacedBy(spacing.md),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(AuralisTheme.shapes.capsule)
                            .background(colors.borderSubtle),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.feature_camera_choose_source),
                            style = AuralisTheme.typography.sectionTitle,
                            color = colors.contentPrimary,
                        )
                        GlassIconButton(
                            icon = AuralisIcons.Close,
                            contentDescription = stringResource(R.string.feature_camera_close),
                            onClick = onDismiss,
                            size = 40.dp,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AuralisTheme.shapes.large)
                            .background(colors.selection)
                            .border(
                                1.dp,
                                if (selectedSource is OrbitSource.LikedSongs) colors.contentPrimary else colors.borderSubtle,
                                AuralisTheme.shapes.large,
                            )
                            .clickable(onClick = onSelectLiked)
                            .padding(spacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                    ) {
                        Icon(
                            imageVector = AuralisIcons.Liked,
                            contentDescription = null,
                            tint = colors.contentPrimary,
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = stringResource(R.string.feature_camera_source_liked),
                            style = AuralisTheme.typography.itemTitle,
                            color = colors.contentPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        if (selectedSource is OrbitSource.LikedSongs) {
                            Icon(
                                imageVector = AuralisIcons.Saved,
                                contentDescription = null,
                                tint = colors.contentPrimary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }

                    GlassSegmentedControl(
                        options = PickerTab.entries,
                        selected = activeTab,
                        labelOf = { tab ->
                            when (tab) {
                                PickerTab.Songs -> stringResource(R.string.feature_camera_tab_songs)
                                PickerTab.Playlists -> stringResource(R.string.feature_camera_tab_playlists)
                                PickerTab.Albums -> stringResource(R.string.feature_camera_tab_albums)
                            }
                        },
                        onSelect = { activeTab = it },
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(AuralisTheme.shapes.capsule)
                            .background(colors.selection)
                            .border(1.dp, colors.borderSubtle, AuralisTheme.shapes.capsule)
                            .padding(horizontal = spacing.md, vertical = spacing.sm + spacing.xxs),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                    ) {
                        Icon(
                            imageVector = AuralisIcons.Search,
                            contentDescription = null,
                            tint = colors.contentSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (pickerState.query.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.feature_camera_search_music),
                                    style = AuralisTheme.typography.body,
                                    color = colors.contentTertiary,
                                )
                            }
                            BasicTextField(
                                value = pickerState.query,
                                onValueChange = onQueryChange,
                                singleLine = true,
                                textStyle = AuralisTheme.typography.body.copy(color = colors.contentPrimary),
                                cursorBrush = SolidColor(colors.contentPrimary),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (pickerState.query.isNotEmpty()) {
                            Icon(
                                imageVector = AuralisIcons.Close,
                                contentDescription = null,
                                tint = colors.contentSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { onQueryChange("") },
                            )
                        }
                    }

                    if (activeTab == PickerTab.Albums && !showingSearch && albums.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.feature_camera_saved_albums),
                            style = AuralisTheme.typography.labelSmall,
                            color = colors.contentSecondary,
                        )
                    } else if (activeTab == PickerTab.Playlists && !showingSearch && playlists.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.feature_camera_saved_playlists),
                            style = AuralisTheme.typography.labelSmall,
                            color = colors.contentSecondary,
                        )
                    }

                    when {
                        isLoading -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(120.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                CircularProgressIndicator(
                                    color = colors.contentSecondary,
                                    trackColor = colors.selection,
                                    strokeWidth = 2.5.dp,
                                    modifier = Modifier.size(26.dp),
                                )
                            }
                        }
                        activeTab == PickerTab.Songs && songs.isEmpty() -> {
                            Text(
                                text = stringResource(R.string.feature_camera_no_songs),
                                style = AuralisTheme.typography.bodySmall,
                                color = colors.contentTertiary,
                                modifier = Modifier.padding(vertical = spacing.md),
                            )
                        }
                        activeTab == PickerTab.Songs -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                            ) {
                                items(songs, key = { it.trackId }) { song ->
                                    val isChecked = song.trackId in selectedSongIds
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AuralisTheme.shapes.large)
                                            .background(if (isChecked) adaptive.vibrant.copy(alpha = 0.24f) else colors.selection)
                                            .border(
                                                1.dp,
                                                if (isChecked) adaptive.glassHighlight.copy(alpha = 0.78f) else colors.borderSubtle,
                                                AuralisTheme.shapes.large,
                                            )
                                            .clickable { onToggleSong(song) }
                                            .padding(spacing.sm + spacing.xxs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                    ) {
                                        Artwork(
                                            uri = song.artworkUri,
                                            contentDescription = null,
                                            shape = AuralisTheme.shapes.small,
                                            modifier = Modifier.size(44.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                style = AuralisTheme.typography.itemTitle,
                                                color = colors.contentPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (song.artist.isNotBlank()) {
                                                Text(
                                                    text = song.artist,
                                                    style = AuralisTheme.typography.itemSubtitle,
                                                    color = colors.contentSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(if (isChecked) adaptive.vibrant else Color.Transparent)
                                                .border(
                                                    1.5.dp,
                                                    if (isChecked) adaptive.glassHighlight else colors.borderSubtle,
                                                    CircleShape,
                                                ),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            if (isChecked) {
                                                Icon(
                                                    imageVector = AuralisIcons.Saved,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (pickerState.selectedSongs.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    GlassButton(
                                        text = stringResource(R.string.feature_camera_clear_selection),
                                        onClick = onClearSongs,
                                    )
                                    GlassButton(
                                        text = stringResource(R.string.feature_camera_use_selected_songs, pickerState.selectedSongs.size),
                                        onClick = onApplySongs,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                        activeTab == PickerTab.Playlists && playlists.isEmpty() -> {
                            Text(
                                text = stringResource(R.string.feature_camera_no_playlists),
                                style = AuralisTheme.typography.bodySmall,
                                color = colors.contentTertiary,
                                modifier = Modifier.padding(vertical = spacing.md),
                            )
                        }
                        activeTab == PickerTab.Playlists -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                            ) {
                                items(playlists, key = { it.id }) { playlist ->
                                    val isSelected = (selectedSource as? OrbitSource.Playlist)?.id == playlist.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AuralisTheme.shapes.large)
                                            .background(colors.selection)
                                            .border(
                                                1.dp,
                                                if (isSelected) colors.contentPrimary else colors.borderSubtle,
                                                AuralisTheme.shapes.large,
                                            )
                                            .clickable { onSelectPlaylist(playlist) }
                                            .padding(spacing.sm + spacing.xxs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                    ) {
                                        Artwork(
                                            uri = playlist.artworkUri,
                                            contentDescription = null,
                                            shape = AuralisTheme.shapes.small,
                                            modifier = Modifier.size(44.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = playlist.title,
                                                style = AuralisTheme.typography.itemTitle,
                                                color = colors.contentPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            playlist.author?.takeIf { it.isNotBlank() }?.let { author ->
                                                Text(
                                                    text = author,
                                                    style = AuralisTheme.typography.itemSubtitle,
                                                    color = colors.contentSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = AuralisIcons.Saved,
                                                contentDescription = null,
                                                tint = colors.contentPrimary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        albums.isEmpty() -> {
                            Text(
                                text = stringResource(R.string.feature_camera_no_albums),
                                style = AuralisTheme.typography.bodySmall,
                                color = colors.contentTertiary,
                                modifier = Modifier.padding(vertical = spacing.md),
                            )
                        }
                        else -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                                verticalArrangement = Arrangement.spacedBy(spacing.sm),
                            ) {
                                items(albums, key = { it.id }) { album ->
                                    val isSelected = (selectedSource as? OrbitSource.Album)?.id == album.id
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(AuralisTheme.shapes.large)
                                            .background(colors.selection)
                                            .border(
                                                1.dp,
                                                if (isSelected) colors.contentPrimary else colors.borderSubtle,
                                                AuralisTheme.shapes.large,
                                            )
                                            .clickable { onSelectAlbum(album) }
                                            .padding(spacing.sm + spacing.xxs),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(spacing.md),
                                    ) {
                                        Artwork(
                                            uri = album.artworkUri,
                                            contentDescription = null,
                                            shape = AuralisTheme.shapes.small,
                                            modifier = Modifier.size(44.dp),
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = album.title,
                                                style = AuralisTheme.typography.itemTitle,
                                                color = colors.contentPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            if (album.artistNames.isNotBlank()) {
                                                Text(
                                                    text = album.artistNames,
                                                    style = AuralisTheme.typography.itemSubtitle,
                                                    color = colors.contentSecondary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = AuralisIcons.Saved,
                                                contentDescription = null,
                                                tint = colors.contentPrimary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomSelectorPill(
    ultrawideLabel: String,
    minZoomRatio: Float,
    currentZoomRatio: Float,
    onSelectZoom: (Float) -> Unit,
) {
    val isUltrawideSelected = abs(currentZoomRatio - minZoomRatio) < abs(currentZoomRatio - 1f)
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors

    GlassSurface(shape = AuralisTheme.shapes.capsule, style = GlassStyle.Floating) {
        Row(
            modifier = Modifier.padding(spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ZoomOptionChip(
                label = ultrawideLabel,
                selected = isUltrawideSelected,
                onClick = { onSelectZoom(minZoomRatio) },
                selectedBg = colors.contentPrimary,
                selectedFg = colors.background,
                unselectedFg = colors.contentPrimary,
            )
            ZoomOptionChip(
                label = stringResource(R.string.feature_camera_zoom_standard),
                selected = !isUltrawideSelected,
                onClick = { onSelectZoom(1f) },
                selectedBg = colors.contentPrimary,
                selectedFg = colors.background,
                unselectedFg = colors.contentPrimary,
            )
        }
    }
}

@Composable
private fun ZoomOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    selectedBg: Color,
    selectedFg: Color,
    unselectedFg: Color,
) {
    Box(
        modifier = Modifier
            .clip(AuralisTheme.shapes.capsule)
            .background(if (selected) selectedBg else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = AuralisTheme.typography.label,
            color = if (selected) selectedFg else unselectedFg,
        )
    }
}

@Composable
private fun ShutterButton(
    enabled: Boolean,
    capturing: Boolean,
    isSaveMode: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(78.dp)
            .clip(CircleShape)
            .border(3.5.dp, Color.White.copy(alpha = if (enabled) 0.92f else 0.45f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (enabled) 0.96f else 0.5f)),
            contentAlignment = Alignment.Center,
        ) {
            if (capturing) {
                CircularProgressIndicator(
                    color = Color.Black,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier.size(26.dp),
                )
            } else if (isSaveMode) {
                Icon(
                    imageVector = AuralisIcons.Download,
                    contentDescription = stringResource(R.string.feature_camera_save_photo),
                    tint = Color.Black,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
    }
}

@Composable
private fun OrbitStudioStartView(
    hasCameraPermission: Boolean,
    canOpenSettings: Boolean,
    loadingGalleryPhoto: Boolean,
    onPickFromGallery: () -> Unit,
    onOpenCamera: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors

    GlassLayers(
        modifier = Modifier.fillMaxSize(),
        overlay = {
            GlassIconButton(
                icon = AuralisIcons.Close,
                contentDescription = stringResource(R.string.feature_camera_close),
                onClick = onClose,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(horizontal = spacing.lg, vertical = spacing.md),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = spacing.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(spacing.md),
            ) {
                Text(
                    text = stringResource(R.string.feature_camera_permission_title),
                    style = AuralisTheme.typography.sectionTitle,
                    color = colors.contentPrimary,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.feature_camera_studio_subtitle),
                    style = AuralisTheme.typography.body,
                    color = colors.contentSecondary,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(spacing.sm))
                if (loadingGalleryPhoto) {
                    CircularProgressIndicator(color = colors.contentPrimary)
                } else {
                    GlassButton(
                        text = stringResource(R.string.feature_camera_pick_gallery),
                        icon = AuralisIcons.PhotoLibrary,
                        onClick = onPickFromGallery,
                    )
                    GlassButton(
                        text = if (hasCameraPermission) {
                            stringResource(R.string.feature_camera_open_camera)
                        } else {
                            stringResource(R.string.feature_camera_permission_allow)
                        },
                        icon = AuralisIcons.Camera,
                        onClick = onOpenCamera,
                    )
                    if (canOpenSettings) {
                        GlassButton(
                            text = stringResource(R.string.feature_camera_permission_settings),
                            onClick = onOpenSettings,
                        )
                    }
                }
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background),
        )
    }
}

private suspend fun loadArtworkBitmap(context: Context, uri: String?): Bitmap? {
    if (uri.isNullOrBlank()) return null
    val request = ImageRequest.Builder(context)
        .data(uri)
        .size(ARTWORK_DECODE_SIZE)
        .allowHardware(false)
        .build()
    val result = SingletonImageLoader.get(context).execute(request)
    return (result as? SuccessResult)?.image?.toBitmap()
}

private suspend fun loadGalleryBitmap(context: Context, uri: Uri): Bitmap? {
    val request = ImageRequest.Builder(context)
        .data(uri)
        .size(GALLERY_DECODE_MAX_SIZE)
        .allowHardware(false)
        .build()
    val result = SingletonImageLoader.get(context).execute(request)
    return (result as? SuccessResult)?.image?.toBitmap()
}

private const val ARTWORK_DECODE_SIZE = 256
private const val GALLERY_DECODE_MAX_SIZE = 2048

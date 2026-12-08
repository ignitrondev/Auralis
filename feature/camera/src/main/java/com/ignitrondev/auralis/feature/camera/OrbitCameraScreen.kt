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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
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
import com.ignitrondev.auralis.core.designsystem.component.GlassButton
import com.ignitrondev.auralis.core.designsystem.component.GlassIconButton
import com.ignitrondev.auralis.core.designsystem.component.GlassLayers
import com.ignitrondev.auralis.core.designsystem.component.GlassStyle
import com.ignitrondev.auralis.core.designsystem.component.GlassSurface
import com.ignitrondev.auralis.core.designsystem.icon.AuralisIcons
import com.ignitrondev.auralis.core.designsystem.theme.AuralisTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import kotlin.math.abs

private data class PickedGalleryPhoto(
    val bitmap: Bitmap,
    val mask: Bitmap?,
    val bounds: OrbitSubjectBounds?,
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
    var pickedPhoto by remember { mutableStateOf<PickedGalleryPhoto?>(null) }
    var loadingGalleryPhoto by remember { mutableStateOf(false) }
    var galleryErrorVisible by remember { mutableStateOf(false) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraPermission = granted
        permissionRequested = true
    }

    val galleryPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        loadingGalleryPhoto = true
        galleryErrorVisible = false
        scope.launch {
            val loaded = withContext(Dispatchers.Default) {
                val bitmap = loadGalleryBitmap(context, uri) ?: return@withContext null
                val segmentation = SingleImageSelfieSegmenter.segment(bitmap)
                PickedGalleryPhoto(
                    bitmap = bitmap,
                    mask = segmentation?.mask,
                    bounds = segmentation?.subjectBounds,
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
        galleryPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
        )
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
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
        if (pickedPhoto != null || hasCameraPermission) {
            ActiveOrbitCameraView(
                state = state,
                hasCameraPermission = hasCameraPermission,
                pickedPhoto = pickedPhoto,
                loadingGalleryPhoto = loadingGalleryPhoto,
                galleryErrorVisible = galleryErrorVisible,
                onPickFromGallery = launchGalleryPicker,
                onClearPickedPhoto = { pickedPhoto = null },
                onClose = onClose,
                onSignIn = onSignIn,
                onRetryLiked = onRetryLiked,
                onToggleLens = onToggleLens,
                onCaptureStarted = onCaptureStarted,
                onCaptureResult = onCaptureResult,
                onClearCaptureStatus = onClearCaptureStatus,
            )
        } else {
            CameraPermissionView(
                canOpenSettings = permissionRequested,
                onRequestPermission = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                onPickFromGallery = launchGalleryPicker,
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
    onToggleLens: () -> Unit,
    onCaptureStarted: () -> Unit,
    onCaptureResult: (Boolean) -> Unit,
    onClearCaptureStatus: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val renderer = remember { OrbitCardRenderer() }
    val liveSegmenter = remember { LiveSelfieSegmenter() }
    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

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

    val currentLensFacing by rememberUpdatedState(state.lensFacing)
    val currentCards by rememberUpdatedState(state.cards)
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

    LaunchedEffect(isCapturing) {
        if (isCapturing) return@LaunchedEffect
        var lastFrameNanos = 0L
        while (true) {
            withFrameNanos { frameNanos ->
                if (lastFrameNanos != 0L) {
                    val dtSeconds = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.1f)
                    orbitPhase += dtSeconds * OrbitLayoutEngine.DEFAULT_ORBIT_SPEED_RAD_PER_SEC
                }
                lastFrameNanos = frameNanos
            }
        }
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

                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = targetPreviewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()
                val analysisResolution = ResolutionSelector.Builder()
                    .setResolutionStrategy(
                        ResolutionStrategy(
                            Size(480, 640),
                            ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                        ),
                    )
                    .build()
                val analysis = ImageAnalysis.Builder()
                    .setResolutionSelector(analysisResolution)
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
                                        liveSubjectBounds = OrbitLayoutEngine.smoothBounds(liveSubjectBounds, result.subjectBounds)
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

                            val segmentation = if (frozenCards.isNotEmpty()) {
                                SingleImageSelfieSegmenter.segment(photo)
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

    GlassLayers(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectHorizontalDragGestures { _, dragAmount ->
                    orbitPhase += dragAmount * 0.006f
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
                    likedSongs = state.likedSongs,
                    onSignIn = onSignIn,
                    onRetry = onRetryLiked,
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
                    .padding(bottom = AuralisTheme.spacing.xl, start = AuralisTheme.spacing.xl, end = AuralisTheme.spacing.xl),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(AuralisTheme.spacing.lg),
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

                Box(
                    modifier = Modifier.fillMaxWidth(),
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
                }
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (pickedPhoto != null) {
                Image(
                    bitmap = pickedPhoto.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val placements = OrbitLayoutEngine.computePlacements(
                        count = state.cards.size,
                        phaseRadians = orbitPhase,
                        viewportWidth = size.width,
                        viewportHeight = size.height,
                        subjectBounds = activeBounds,
                    )
                    renderer.drawOrbitScene(
                        canvas = drawContext.canvas.nativeCanvas,
                        cards = state.cards,
                        artworks = artworks,
                        placements = placements,
                        subjectMask = activeMask,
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
                AndroidView(
                    factory = { ctx ->
                        PreviewView(ctx).apply {
                            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }.also { previewView = it }
                    },
                    modifier = Modifier.fillMaxSize(),
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val placements = OrbitLayoutEngine.computePlacements(
                        count = state.cards.size,
                        phaseRadians = orbitPhase,
                        viewportWidth = size.width,
                        viewportHeight = size.height,
                        subjectBounds = activeBounds,
                    )
                    renderer.drawOrbitScene(
                        canvas = drawContext.canvas.nativeCanvas,
                        cards = state.cards,
                        artworks = artworks,
                        placements = placements,
                        subjectMask = activeMask,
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

@Composable
private fun StatusPill(
    likedSongs: OrbitLikedSongsState,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors

    GlassSurface(modifier = modifier, shape = AuralisTheme.shapes.capsule, style = GlassStyle.Floating) {
        when (likedSongs) {
            OrbitLikedSongsState.Loading -> {
                Text(
                    text = stringResource(R.string.feature_camera_loading_liked),
                    style = AuralisTheme.typography.labelSmall,
                    color = colors.contentSecondary,
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                )
            }
            OrbitLikedSongsState.SignedOut -> {
                Row(
                    modifier = Modifier
                        .clickable(onClick = onSignIn)
                        .padding(horizontal = spacing.md, vertical = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    Text(
                        text = stringResource(R.string.feature_camera_sign_in_prompt),
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentPrimary,
                    )
                    Text(
                        text = stringResource(R.string.feature_camera_sign_in_action),
                        style = AuralisTheme.typography.label,
                        color = colors.contentPrimary,
                    )
                }
            }
            OrbitLikedSongsState.Empty -> {
                Text(
                    text = stringResource(R.string.feature_camera_empty_liked),
                    style = AuralisTheme.typography.labelSmall,
                    color = colors.contentSecondary,
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                )
            }
            OrbitLikedSongsState.Error -> {
                Row(
                    modifier = Modifier
                        .clickable(onClick = onRetry)
                        .padding(horizontal = spacing.md, vertical = spacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm),
                ) {
                    Text(
                        text = stringResource(R.string.feature_camera_error_liked),
                        style = AuralisTheme.typography.labelSmall,
                        color = colors.contentSecondary,
                    )
                    Text(
                        text = stringResource(R.string.feature_camera_retry),
                        style = AuralisTheme.typography.label,
                        color = colors.contentPrimary,
                    )
                }
            }
            is OrbitLikedSongsState.Ready -> {
                Text(
                    text = stringResource(R.string.feature_camera_orbiting_count, likedSongs.cards.size),
                    style = AuralisTheme.typography.labelSmall,
                    color = colors.contentPrimary,
                    modifier = Modifier.padding(horizontal = spacing.md, vertical = spacing.sm),
                )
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
private fun CameraPermissionView(
    canOpenSettings: Boolean,
    onRequestPermission: () -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenSettings: () -> Unit,
    onClose: () -> Unit,
) {
    val spacing = AuralisTheme.spacing
    val colors = AuralisTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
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
                text = stringResource(R.string.feature_camera_permission_body),
                style = AuralisTheme.typography.body,
                color = colors.contentSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(spacing.sm))
            GlassButton(
                text = stringResource(R.string.feature_camera_permission_allow),
                onClick = onRequestPermission,
            )
            GlassButton(
                text = stringResource(R.string.feature_camera_pick_gallery),
                icon = AuralisIcons.PhotoLibrary,
                onClick = onPickFromGallery,
            )
            if (canOpenSettings) {
                GlassButton(
                    text = stringResource(R.string.feature_camera_permission_settings),
                    onClick = onOpenSettings,
                )
            }
        }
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

package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.data.AppSettings
import com.example.data.FormatUtils
import com.example.data.InputMethod
import com.example.data.OcrResult
import com.example.data.SubscriberEntity
import com.example.ui.components.DatePickerModal
import com.example.ui.theme.AmberAccent
import com.example.ui.theme.MeterNumberLargeStyle
import com.example.ui.theme.NumericAmountStyle
import com.example.util.MeterOcrParser
import com.example.util.PhotoStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
fun CameraScanScreen(
    subscriber: SubscriberEntity,
    previousReading: Double?,
    settings: AppSettings,
    onBack: () -> Unit,
    onSaveReading: (
        value: Double,
        rate: Double,
        fixedFee: Double,
        dateMillis: Long,
        photoPath: String?,
        inputMethod: InputMethod,
        notes: String
    ) -> Unit
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionRequestedOnce by remember { mutableStateOf(false) }

    // Refresh permission state automatically when returning from Android App Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasCameraPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRequestedOnce = true
        hasCameraPermission = granted
    }

    var capturedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var inputMethod by remember { mutableStateOf(InputMethod.CAMERA) }
    var isProcessingOcr by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var ocrResult by remember { mutableStateOf<OcrResult?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val defaultRate = subscriber.customRatePerKwh ?: settings.defaultRatePerKwh
    val defaultFee = if (previousReading == null) 0.0 else (subscriber.customFixedFee ?: settings.defaultFixedFee)

    var readingText by remember { mutableStateOf("") }
    var rateText by remember { mutableStateOf(FormatUtils.meterDigits(defaultRate)) }
    var feeText by remember { mutableStateOf(if (defaultFee == 0.0) "" else FormatUtils.meterDigits(defaultFee)) }
    var notes by remember { mutableStateOf("") }
    var selectedDate by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showDatePicker by remember { mutableStateOf(false) }

    fun processBitmapForOcr(bitmap: Bitmap, method: InputMethod) {
        inputMethod = method
        capturedBitmap = bitmap
        isProcessingOcr = true
        errorMessage = null
        scope.launch {
            val result = runCatching {
                MeterOcrParser.recognizeMeterReading(bitmap, previousReading)
            }.getOrNull()
            ocrResult = result
            readingText = result?.bestCandidate ?: ""
            isProcessingOcr = false
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val bmp = PhotoStorage.loadBitmapFromUri(context, uri)
                if (bmp != null) {
                    processBitmapForOcr(bmp, InputMethod.GALLERY)
                } else {
                    errorMessage = "تعذر قراءة الصورة المختارة."
                }
            }
        }
    }

    val activeBitmap = capturedBitmap
    if (activeBitmap != null) {
        ReviewOcrStep(
            activeBitmap = activeBitmap,
            subscriber = subscriber,
            previousReading = previousReading,
            settings = settings,
            isProcessingOcr = isProcessingOcr,
            isSaving = isSaving,
            ocrResult = ocrResult,
            readingText = readingText,
            rateText = rateText,
            feeText = feeText,
            notes = notes,
            selectedDate = selectedDate,
            defaultRate = defaultRate,
            onReadingTextChange = { readingText = FormatUtils.normalizeNumberInput(it) },
            onRateTextChange = { rateText = FormatUtils.normalizeNumberInput(it) },
            onFeeTextChange = { feeText = FormatUtils.normalizeNumberInput(it) },
            onNotesChange = { notes = it },
            onOpenDatePicker = { showDatePicker = true },
            onRetake = {
                capturedBitmap = null
                ocrResult = null
                readingText = ""
                errorMessage = null
            },
            onSave = { parsedReading, parsedRate, parsedFee ->
                if (!isSaving) {
                    isSaving = true
                    scope.launch {
                        runCatching {
                            val savedPath = PhotoStorage.saveBitmap(context, activeBitmap)
                            onSaveReading(
                                parsedReading,
                                parsedRate,
                                parsedFee,
                                selectedDate,
                                savedPath,
                                inputMethod,
                                notes
                            )
                        }.onFailure {
                            errorMessage = "تعذر حفظ الصورة محلياً."
                        }
                        isSaving = false
                    }
                }
            }
        )

        if (showDatePicker) {
            DatePickerModal(
                initialMillis = selectedDate,
                onDateSelected = {
                    selectedDate = it
                    showDatePicker = false
                },
                onDismiss = { showDatePicker = false }
            )
        }
        return
    }

    if (!hasCameraPermission) {
        CameraPermissionGate(
            showSettingsButton = permissionRequestedOnce,
            onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
            onOpenSettings = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", context.packageName, null)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            },
            onPickPhoto = {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onBack = onBack
        )
        return
    }

    // ---- Live CameraX Viewfinder Step ----
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var isCameraReady by remember { mutableStateOf(false) }
    var hasFlash by remember { mutableStateOf(false) }
    var torchEnabled by remember { mutableStateOf(false) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var maxZoomRatio by remember { mutableFloatStateOf(1f) }
    var isCapturing by remember { mutableStateOf(false) }

    // Use COMPATIBLE (TextureView) so the viewfinder never renders black behind Compose overlays
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        var providerRef: ProcessCameraProvider? = null
        var disposed = false
        val providerFuture = ProcessCameraProvider.getInstance(context)

        providerFuture.addListener({
            if (disposed) return@addListener
            runCatching {
                val cameraProvider = providerFuture.get()
                providerRef = cameraProvider
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .build()

                val selector = when {
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) ->
                        CameraSelector.DEFAULT_BACK_CAMERA
                    cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) ->
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    else -> error("لم يتم العثور على كاميرا متاحة في الجهاز")
                }

                cameraProvider.unbindAll()
                val bound = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    selector,
                    preview,
                    capture
                )
                camera = bound
                imageCapture = capture
                hasFlash = bound.cameraInfo.hasFlashUnit()
                maxZoomRatio = bound.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f
                isCameraReady = true
                errorMessage = null
            }.onFailure { err ->
                isCameraReady = false
                errorMessage = "تعذر تشغيل الكاميرا: ${err.localizedMessage ?: "تحقق من عدم استخدام الكاميرا بتطبيق آخر"}"
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            disposed = true
            isCameraReady = false
            torchEnabled = false
            runCatching { providerRef?.unbindAll() }
            camera = null
            imageCapture = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        // Dark overlay with clear rectangular amber reticle in center
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
        ) {
            drawRect(color = Color.Black.copy(alpha = 0.56f))
            val boxW = size.width * 0.86f
            val boxH = size.height * 0.22f
            val left = (size.width - boxW) / 2f
            val top = (size.height - boxH) / 2f
            drawRoundRect(
                color = Color.Transparent,
                topLeft = Offset(left, top),
                size = Size(boxW, boxH),
                cornerRadius = CornerRadius(24f, 24f),
                blendMode = BlendMode.Clear
            )
            val strokeW = 8f
            val corner = 44f
            val right = left + boxW
            val bottom = top + boxH
            drawLine(AmberAccent, Offset(left, top + corner), Offset(left, top), strokeW, StrokeCap.Round)
            drawLine(AmberAccent, Offset(left, top), Offset(left + corner, top), strokeW, StrokeCap.Round)
            drawLine(AmberAccent, Offset(right - corner, top), Offset(right, top), strokeW, StrokeCap.Round)
            drawLine(AmberAccent, Offset(right, top), Offset(right, top + corner), strokeW, StrokeCap.Round)
            drawLine(AmberAccent, Offset(left, bottom - corner), Offset(left, bottom), strokeW, StrokeCap.Round)
            drawLine(AmberAccent, Offset(left, bottom), Offset(left + corner, bottom), strokeW, StrokeCap.Round)
            drawLine(AmberAccent, Offset(right - corner, bottom), Offset(right, bottom), strokeW, StrokeCap.Round)
            drawLine(AmberAccent, Offset(right, bottom - corner), Offset(right, bottom), strokeW, StrokeCap.Round)
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back), tint = Color.White)
            }

            Surface(
                color = Color.Black.copy(alpha = 0.55f),
                shape = RoundedCornerShape(50)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = subscriber.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White
                    )
                    Text(
                        text = "عداد ${subscriber.meterNumber}" + (previousReading?.let { " • السابق: ${FormatUtils.meterDigits(it)}" } ?: ""),
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberAccent
                    )
                }
            }

            if (hasFlash) {
                IconButton(
                    onClick = {
                        val next = !torchEnabled
                        torchEnabled = next
                        runCatching { camera?.cameraControl?.enableTorch(next) }
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.45f))
                        .testTag("camera_torch_btn")
                ) {
                    Icon(
                        imageVector = if (torchEnabled) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                        contentDescription = stringResource(R.string.cd_toggle_flash),
                        tint = if (torchEnabled) AmberAccent else Color.White
                    )
                }
            } else {
                Spacer(modifier = Modifier.size(48.dp))
            }
        }

        // Guidance text + zoom chips + capture bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = 22.dp, start = 20.dp, end = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            errorMessage?.let { msg ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.padding(bottom = 12.dp)
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            Text(
                text = if (isCameraReady) "ضع أرقام شاشة العداد داخل الإطار الكهرماني" else "جاري تشغيل الكاميرا...",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(10.dp))

            val zoomLevels = remember(maxZoomRatio) {
                listOf(1f, 2f, 3f).filter { it == 1f || it <= maxZoomRatio }
            }
            if (zoomLevels.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    zoomLevels.forEach { z ->
                        FilterChip(
                            selected = zoomRatio == z,
                            onClick = {
                                zoomRatio = z
                                val clamped = z.coerceIn(
                                    camera?.cameraInfo?.zoomState?.value?.minZoomRatio ?: 1f,
                                    camera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 1f
                                )
                                runCatching { camera?.cameraControl?.setZoomRatio(clamped) }
                            },
                            label = { Text("${z.toInt()}x") },
                            modifier = Modifier.heightIn(min = 48.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.2f))
                        .testTag("camera_pick_photo_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = stringResource(R.string.cd_pick_photo),
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }

                // Shutter button
                Surface(
                    onClick = {
                        val cap = imageCapture
                        if (cap == null || !isCameraReady) {
                            errorMessage = "الكاميرا لا تزال قيد التهيئة، انتظر لحظة أو اختر صورة."
                            return@Surface
                        }
                        if (isCapturing) return@Surface
                        isCapturing = true
                        errorMessage = null
                        cap.takePicture(
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageCapturedCallback() {
                                override fun onCaptureSuccess(image: ImageProxy) {
                                    scope.launch {
                                        val bitmap = withContext(Dispatchers.IO) {
                                            try {
                                                imageProxyToScaledBitmap(image, maxDim = 1600)
                                            } finally {
                                                image.close()
                                            }
                                        }
                                        isCapturing = false
                                        if (bitmap != null) {
                                            processBitmapForOcr(bitmap, InputMethod.CAMERA)
                                        } else {
                                            errorMessage = "تعذر معالجة الصورة الملتقطة، حاول مجدداً."
                                        }
                                    }
                                }

                                override fun onError(exception: ImageCaptureException) {
                                    isCapturing = false
                                    errorMessage = "تعذر التقاط الصورة (${exception.imageCaptureError})، حاول مجدداً."
                                }
                            }
                        )
                    },
                    shape = CircleShape,
                    color = if (isCameraReady) AmberAccent else AmberAccent.copy(alpha = 0.55f),
                    border = BorderStroke(4.dp, Color.White),
                    modifier = Modifier
                        .size(78.dp)
                        .testTag("camera_capture_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isCapturing || !isCameraReady) {
                            CircularProgressIndicator(
                                color = Color.Black,
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 3.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.CameraAlt,
                                contentDescription = stringResource(R.string.cd_scan_button),
                                tint = Color(0xFF1F1300),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }

                Box(modifier = Modifier.size(56.dp))
            }
        }
    }
}

/**
 * Safely decodes an ImageProxy (JPEG or YUV/RGBA) to an upright, downscaled Bitmap
 * avoiding OOM crashes and JPEG format issues with ImageProxy.toBitmap() across OEMs.
 */
private fun imageProxyToScaledBitmap(image: ImageProxy, maxDim: Int): Bitmap? {
    val rotation = image.imageInfo.rotationDegrees
    val decoded = runCatching {
        if (image.format == ImageFormat.JPEG && image.planes.isNotEmpty()) {
            val buffer = image.planes[0].buffer
            val bytes = ByteArray(buffer.remaining())
            buffer.get(bytes)

            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sampleSize = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > maxDim) {
                sampleSize *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } else {
            image.toBitmap()
        }
    }.getOrNull() ?: return null

    return if (rotation != 0) PhotoStorage.rotateBitmap(decoded, rotation) else decoded
}

@Composable
private fun CameraPermissionGate(
    showSettingsButton: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onPickPhoto: () -> Unit,
    onBack: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Surface(
                modifier = Modifier.size(84.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(40.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (showSettingsButton) {
                    "يبدو أن صلاحية الكاميرا مرفوضة. يرجى تفعيلها من إعدادات التطبيق لاستخدام الماسح المباشر، أو اختر صورة من جهازك."
                } else {
                    stringResource(R.string.camera_permission_desc)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRequestPermission,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("grant_camera_permission_btn")
            ) {
                Text(stringResource(R.string.camera_grant_button), fontWeight = FontWeight.Bold)
            }
            if (showSettingsButton) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 50.dp)
                        .testTag("open_camera_settings_btn")
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("فتح إعدادات التطبيق")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onPickPhoto,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 50.dp)
            ) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("اختيار صورة عداد من الجهاز")
            }
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
            ) {
                Text("رجوع")
            }
        }
    }
}

@Composable
private fun ReviewOcrStep(
    activeBitmap: Bitmap,
    subscriber: SubscriberEntity,
    previousReading: Double?,
    settings: AppSettings,
    isProcessingOcr: Boolean,
    isSaving: Boolean,
    ocrResult: OcrResult?,
    readingText: String,
    rateText: String,
    feeText: String,
    notes: String,
    selectedDate: Long,
    defaultRate: Double,
    onReadingTextChange: (String) -> Unit,
    onRateTextChange: (String) -> Unit,
    onFeeTextChange: (String) -> Unit,
    onNotesChange: (String) -> Unit,
    onOpenDatePicker: () -> Unit,
    onRetake: () -> Unit,
    onSave: (parsedReading: Double, parsedRate: Double, parsedFee: Double) -> Unit
) {
    val parsedReading = FormatUtils.parseDoubleOrNull(readingText)
    val parsedRate = FormatUtils.parseDoubleOrNull(rateText) ?: defaultRate
    val parsedFee = FormatUtils.parseDoubleOrNull(feeText) ?: 0.0
    val diff = if (parsedReading != null && previousReading != null) parsedReading - previousReading else 0.0
    val isLowerThanPrev = parsedReading != null && previousReading != null && parsedReading < previousReading
    val totalCost = if (previousReading == null) parsedFee else (max(0.0, diff) * parsedRate + parsedFee)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onRetake) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.cd_back))
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("تأكيد قراءة العداد", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "${subscriber.name} • عداد ${subscriber.meterNumber}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRetake) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "إعادة التصوير")
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    bitmap = activeBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.cd_meter_photo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(18.dp))
                )

                if (isProcessingOcr) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.5.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text("جاري استخراج أرقام العداد بدون إنترنت...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                } else {
                    val candidates = ocrResult?.candidates.orEmpty()
                    if (candidates.isNotEmpty()) {
                        Text(
                            text = "الأرقام المكتشفة (اضغط للاختيار أو عدّل يدوياً):",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(candidates) { cand ->
                                SuggestionChip(
                                    onClick = { onReadingTextChange(cand) },
                                    label = {
                                        Text(
                                            text = cand,
                                            style = NumericAmountStyle,
                                            fontWeight = if (readingText == cand) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                )
                            }
                        }
                    } else {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "لم يتم اكتشاف رقم واضح تلقائياً. يمكنك كتابة الرقم أدناه وستُحفظ الصورة كمرجع مع القراءة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = readingText,
                    onValueChange = onReadingTextChange,
                    label = { Text("رقم القراءة الحالية (ك.و.س) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    textStyle = MeterNumberLargeStyle.copy(textAlign = TextAlign.Center),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ocr_reading_input")
                )

                if (isLowerThanPrev) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "القراءة أقل من السابقة (${FormatUtils.meterDigits(previousReading ?: 0.0)}). تأكد من الرقم قبل الحفظ.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }

                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("السابقة", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = previousReading?.let { FormatUtils.meterDigits(it) } ?: "افتتاحية",
                                style = NumericAmountStyle
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("فارق الاستهلاك", style = MaterialTheme.typography.labelSmall)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Bolt, contentDescription = null, tint = AmberAccent, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (previousReading == null || parsedReading == null) "—"
                                    else "${FormatUtils.kwh(max(0.0, diff))} ك.و.س",
                                    style = NumericAmountStyle,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("الإجمالي", style = MaterialTheme.typography.labelSmall)
                            Text(
                                text = if (parsedReading == null) "—" else FormatUtils.money(totalCost, settings.currency),
                                style = NumericAmountStyle,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = rateText,
                        onValueChange = onRateTextChange,
                        label = { Text("سعر ك.و.س (${settings.currency})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = feeText,
                        onValueChange = onFeeTextChange,
                        label = { Text("رسوم اختيارية") },
                        placeholder = { Text("0") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedButton(
                    onClick = onOpenDatePicker,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("التاريخ: ${FormatUtils.date(selectedDate)}")
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = onNotesChange,
                    label = { Text("ملاحظات (اختياري)") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
            }

            Surface(
                tonalElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onRetake,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                    ) {
                        Text("إعادة التصوير")
                    }
                    Button(
                        onClick = {
                            if (parsedReading != null) {
                                onSave(parsedReading, parsedRate, parsedFee)
                            }
                        },
                        enabled = parsedReading != null && !isProcessingOcr && !isSaving,
                        modifier = Modifier
                            .weight(1.5f)
                            .heightIn(min = 52.dp)
                            .testTag("confirm_ocr_save_btn")
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isSaving) "جاري الحفظ..." else "حفظ القراءة والصورة", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

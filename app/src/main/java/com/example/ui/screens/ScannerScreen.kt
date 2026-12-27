package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.PointF
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.engine.OcrEngine
import com.example.data.engine.PdfEngine
import com.example.data.engine.ScanImageProcessor
import com.example.data.model.DocCategory
import com.example.data.model.ScanFilter
import com.example.ui.components.TextInputDialog
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyAccent
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.hypot

@Composable
fun ScannerScreen(
    scansDir: File,
    onSaved: (File, String, DocCategory, Int, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .build()
    }

    // Multi-page captured/processed tray
    val scannedPages = remember { mutableStateListOf<Bitmap>() }
    var activeRawBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activePreviewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isCropMode by remember { mutableStateOf(false) }
    var isBusy by remember { mutableStateOf(false) }
    var ocrPreview by remember { mutableStateOf("") }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveFormat by remember { mutableStateOf("PDF") }

    // 4 draggable corners (TL, TR, BR, BL normalized 0..1)
    var corners by remember {
        mutableStateOf(listOf(PointF(0.06f, 0.06f), PointF(0.94f, 0.06f), PointF(0.94f, 0.94f), PointF(0.06f, 0.94f)))
    }
    var selectedFilter by remember { mutableStateOf(ScanFilter.ENHANCED) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var sharpness by remember { mutableFloatStateOf(0.2f) }
    var rotationDeg by remember { mutableIntStateOf(0) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            scope.launch {
                val bmp = context.contentResolver.openInputStream(it)?.use { stream -> BitmapFactory.decodeStream(stream) }
                if (bmp != null) {
                    activeRawBitmap = bmp
                    corners = ScanImageProcessor.detectDocumentCorners(bmp)
                    rotationDeg = 0
                    isCropMode = true
                }
            }
        }
    }

    // Recompute enhanced preview whenever filters change
    LaunchedEffect(activeRawBitmap, selectedFilter, brightness, contrast, sharpness, rotationDeg, isCropMode) {
        val raw = activeRawBitmap ?: return@LaunchedEffect
        if (!isCropMode) {
            isBusy = true
            activePreviewBitmap = ScanImageProcessor.applyEnhancements(
                raw, selectedFilter, brightness, contrast, sharpness, rotationDeg
            )
            isBusy = false
        } else {
            activePreviewBitmap = raw
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .background(NavyDeep)
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Text(
                text = if (activeRawBitmap == null) "HD Document Scanner" else if (isCropMode) "Adjust Corners" else "Enhance Scan",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            if (scannedPages.isNotEmpty() && activeRawBitmap == null) {
                Button(
                    onClick = { saveFormat = "PDF"; showSaveDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("scanner_save_pdf_button")
                ) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save (${scannedPages.size})")
                }
            }
        }

        // Main Area: Camera OR Corner Cropper OR Filter Editor
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            when {
                activeRawBitmap != null && isCropMode -> {
                    var boxSize by remember { mutableStateOf(IntSize(1, 1)) }
                    var activeCornerIdx by remember { mutableIntStateOf(-1) }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp)
                            .onSizeChanged { boxSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { start ->
                                        val w = boxSize.width.toFloat().coerceAtLeast(1f)
                                        val h = boxSize.height.toFloat().coerceAtLeast(1f)
                                        var bestIdx = -1
                                        var bestDist = 80f
                                        corners.forEachIndexed { idx, pt ->
                                            val d = hypot(start.x - pt.x * w, start.y - pt.y * h)
                                            if (d < bestDist) {
                                                bestDist = d
                                                bestIdx = idx
                                            }
                                        }
                                        activeCornerIdx = bestIdx
                                    },
                                    onDrag = { change, _ ->
                                        if (activeCornerIdx >= 0) {
                                            change.consume()
                                            val w = boxSize.width.toFloat().coerceAtLeast(1f)
                                            val h = boxSize.height.toFloat().coerceAtLeast(1f)
                                            val nx = (change.position.x / w).coerceIn(0.02f, 0.98f)
                                            val ny = (change.position.y / h).coerceIn(0.02f, 0.98f)
                                            corners = corners.toMutableList().also { it[activeCornerIdx] = PointF(nx, ny) }
                                        }
                                    },
                                    onDragEnd = { activeCornerIdx = -1 }
                                )
                            }
                    ) {
                        Image(
                            bitmap = activeRawBitmap!!.asImageBitmap(),
                            contentDescription = "Captured document",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillBounds
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val pts = corners.map { Offset(it.x * size.width, it.y * size.height) }
                            val path = Path().apply {
                                moveTo(pts[0].x, pts[0].y)
                                lineTo(pts[1].x, pts[1].y)
                                lineTo(pts[2].x, pts[2].y)
                                lineTo(pts[3].x, pts[3].y)
                                close()
                            }
                            drawPath(path, SkyAccent, style = Stroke(width = 6f))
                            pts.forEach { p ->
                                drawCircle(RoyalBlue, radius = 22f, center = p)
                                drawCircle(Color.White, radius = 14f, center = p)
                            }
                        }
                    }
                }
                activePreviewBitmap != null -> {
                    Image(
                        bitmap = activePreviewBitmap!!.asImageBitmap(),
                        contentDescription = "Enhanced scan preview",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(14.dp),
                        contentScale = ContentScale.Fit
                    )
                    if (isBusy) CircularProgressIndicator(color = SkyAccent)
                }
                hasCameraPermission -> {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx)
                            val future = ProcessCameraProvider.getInstance(ctx)
                            future.addListener({
                                try {
                                    val provider = future.get()
                                    val preview = Preview.Builder().build().also {
                                        it.setSurfaceProvider(previewView.surfaceProvider)
                                    }
                                    provider.unbindAll()
                                    provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture
                                    )
                                } catch (_: Exception) {}
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Subtle viewfinder corners guide
                    Box(
                        modifier = Modifier
                            .fillMaxSize(0.82f)
                            .border(2.dp, SkyAccent.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                    )
                }
                else -> {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(Icons.Filled.CameraAlt, contentDescription = null, tint = SkyAccent, modifier = Modifier.size(56.dp))
                        Spacer(Modifier.height(12.dp))
                        Text("Camera permission lets you scan documents directly.", color = Color.White)
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                                Text("Enable Camera")
                            }
                            OutlinedButton(onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }) {
                                Text("Pick Photo", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        // Bottom Controls Panel
        Surface(
            color = NavyDeep,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            when {
                activeRawBitmap != null && isCropMode -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { activeRawBitmap = null; activePreviewBitmap = null; isCropMode = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, tint = Color.White)
                            Spacer(Modifier.width(4.dp))
                            Text("Retake", color = Color.White)
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    isBusy = true
                                    val warped = ScanImageProcessor.cropPerspective(activeRawBitmap!!, corners)
                                    activeRawBitmap = warped
                                    isCropMode = false
                                    isBusy = false
                                }
                            },
                            modifier = Modifier.weight(1f).testTag("scanner_apply_crop")
                        ) {
                            Icon(Icons.Filled.Crop, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Apply Crop")
                        }
                    }
                }
                activeRawBitmap != null -> {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ScanFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = selectedFilter == f,
                                    onClick = { selectedFilter = f },
                                    label = { Text(f.label) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Bright", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(52.dp))
                            Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -40f..40f, modifier = Modifier.weight(1f))
                            Text("Contrast", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp))
                            Slider(value = contrast, onValueChange = { contrast = it }, valueRange = 0.7f..1.8f, modifier = Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = { rotationDeg = (rotationDeg + 90) % 360 }) {
                                Icon(Icons.AutoMirrored.Filled.RotateRight, contentDescription = "Rotate", tint = Color.White)
                            }
                            IconButton(onClick = { isCropMode = true }) {
                                Icon(Icons.Filled.Crop, contentDescription = "Re-crop corners", tint = Color.White)
                            }
                            IconButton(onClick = {
                                val bmp = activePreviewBitmap ?: return@IconButton
                                scope.launch {
                                    OcrEngine.recognizeBitmap(bmp).onSuccess {
                                        ocrPreview = if (ocrPreview.isBlank()) it else "$ocrPreview\n$it"
                                    }
                                }
                            }) {
                                Icon(Icons.Filled.TextSnippet, contentDescription = "Extract OCR", tint = SkyAccent)
                            }
                            OutlinedButton(onClick = { activeRawBitmap = null; activePreviewBitmap = null }) {
                                Text("Discard", color = Color.White)
                            }
                            Button(onClick = {
                                activePreviewBitmap?.let { scannedPages.add(it) }
                                activeRawBitmap = null
                                activePreviewBitmap = null
                            }, modifier = Modifier.testTag("scanner_add_page")) {
                                Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Keep")
                            }
                        }
                    }
                }
                else -> {
                    Column(modifier = Modifier.padding(12.dp)) {
                        if (scannedPages.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(bottom = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                scannedPages.forEachIndexed { idx, bmp ->
                                    Box(modifier = Modifier.size(54.dp, 68.dp)) {
                                        Image(
                                            bitmap = bmp.asImageBitmap(),
                                            contentDescription = "Page ${idx + 1}",
                                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)),
                                            contentScale = ContentScale.Crop
                                        )
                                        IconButton(
                                            onClick = { scannedPages.removeAt(idx) },
                                            modifier = Modifier.align(Alignment.TopEnd).size(26.dp)
                                        ) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Remove page", tint = Color.Red, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                                // Quick JPG/PNG export chips
                                FilterChip(
                                    selected = false,
                                    onClick = { saveFormat = "JPG"; showSaveDialog = true },
                                    label = { Text("Save JPG") }
                                )
                                FilterChip(
                                    selected = false,
                                    onClick = { saveFormat = "PNG"; showSaveDialog = true },
                                    label = { Text("Save PNG") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            }, modifier = Modifier.testTag("scanner_gallery_button")) {
                                Icon(Icons.Filled.PhotoLibrary, contentDescription = "Import Photo", tint = Color.White)
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.White,
                                modifier = Modifier
                                    .size(68.dp)
                                    .border(4.dp, SkyAccent, CircleShape)
                                    .clickable {
                                        val tmp = File(context.cacheDir, "scan_${System.currentTimeMillis()}.jpg")
                                        val outOpts = ImageCapture.OutputFileOptions.Builder(tmp).build()
                                        imageCapture.takePicture(
                                            outOpts,
                                            ContextCompat.getMainExecutor(context),
                                            object : ImageCapture.OnImageSavedCallback {
                                                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                                    scope.launch {
                                                        val bmp = BitmapFactory.decodeFile(tmp.absolutePath)
                                                        if (bmp != null) {
                                                            activeRawBitmap = bmp
                                                            corners = ScanImageProcessor.detectDocumentCorners(bmp)
                                                            rotationDeg = 0
                                                            isCropMode = true
                                                        }
                                                    }
                                                }
                                                override fun onError(exception: ImageCaptureException) {}
                                            }
                                        )
                                    }
                                    .testTag("scanner_capture_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.CameraAlt, contentDescription = "Capture Scan", tint = NavyDeep, modifier = Modifier.size(28.dp))
                                }
                            }
                            IconButton(
                                onClick = { if (scannedPages.isNotEmpty()) { saveFormat = "PDF"; showSaveDialog = true } },
                                enabled = scannedPages.isNotEmpty()
                            ) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = "Save Scan",
                                    tint = if (scannedPages.isNotEmpty()) SkyAccent else Color.Gray
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog && scannedPages.isNotEmpty()) {
        TextInputDialog(
            title = "Save Scan as $saveFormat",
            label = "Document name",
            initialValue = "Scan_${System.currentTimeMillis() / 1000}",
            confirmLabel = "Save",
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                scope.launch {
                    scansDir.mkdirs()
                    when (saveFormat) {
                        "JPG" -> {
                            val out = File(scansDir, "$name.jpg")
                            ScanImageProcessor.saveImage(scannedPages.last(), out, Bitmap.CompressFormat.JPEG, 95)
                                .onSuccess { onSaved(it, name, DocCategory.SCAN, 1, ocrPreview) }
                        }
                        "PNG" -> {
                            val out = File(scansDir, "$name.png")
                            ScanImageProcessor.saveImage(scannedPages.last(), out, Bitmap.CompressFormat.PNG, 100)
                                .onSuccess { onSaved(it, name, DocCategory.SCAN, 1, ocrPreview) }
                        }
                        else -> {
                            val out = File(scansDir, "$name.pdf")
                            PdfEngine.createPdfFromBitmaps(scannedPages.toList(), out, jpegQuality = 90)
                                .onSuccess { onSaved(it, name, DocCategory.SCAN, scannedPages.size, ocrPreview) }
                        }
                    }
                }
            }
        )
    }
}

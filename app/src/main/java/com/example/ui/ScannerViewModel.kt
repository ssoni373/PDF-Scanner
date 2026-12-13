package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ScanDatabase
import com.example.data.model.CropMode
import com.example.data.model.DecodedBarcode
import com.example.data.model.DefaultFolders
import com.example.data.model.DefaultTags
import com.example.data.model.InvoiceMetadata
import com.example.data.model.QrContentType
import com.example.data.model.ScanFilter
import com.example.data.model.ScanItem
import com.example.data.model.ScanKind
import com.example.data.model.ScannerMode
import com.example.data.remote.CloudScanRecord
import com.example.data.remote.CloudSyncRepository
import com.example.data.remote.OperationType
import com.example.data.remote.UserProfile
import com.example.data.remote.handleFirestoreError
import com.example.data.repository.ScanRepository
import com.example.util.AiCleanupStudio
import com.example.util.AiCleanupTool
import com.example.util.AiDocumentAssistant
import com.example.util.AiDocumentEnhancer
import com.example.util.AiEnhancementPlan
import com.example.util.AiEnhancementUiState
import com.example.util.AppRole
import com.example.util.ConversionResult
import com.example.util.ConversionTool
import com.example.util.DocumentBoundaryDetector
import com.example.util.DocumentConverter
import com.example.util.DocumentQuad
import com.example.util.ImageProcessor
import com.example.util.MlKitHelper
import com.example.util.NormalizedPoint
import com.example.util.OcrLanguage
import com.example.util.OfficeFormatExporters
import com.example.util.PageAnnotationEngine
import com.example.util.PageAnnotationLayer
import com.example.util.PdfCompileOptions
import com.example.util.PdfCreatorEngine
import com.example.util.PdfExporter
import com.example.util.PdfPageSize
import com.example.util.PdfPageStyle
import com.example.util.PdfQuality
import com.example.util.SecurityVault
import com.example.util.SmartDocumentProcessor
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DraftPage(
    val id: String,
    val rawPath: String,
    val rotationDegrees: Float = 0f,
    val cropQuad: DocumentQuad? = null,
    val autoCropEnabled: Boolean = true,
    val wasAutoDetected: Boolean = false,
    val cropMode: CropMode = CropMode.AUTO,
    val annotations: PageAnnotationLayer = PageAnnotationLayer(),
    val aiPlan: AiEnhancementPlan? = null
)

data class DraftScanState(
    val title: String = "",
    val kind: ScanKind = ScanKind.DOCUMENT,
    val folderName: String = "General",
    val tags: List<String> = emptyList(),
    val isLocked: Boolean = false,
    val invoice: InvoiceMetadata = InvoiceMetadata(),
    val pages: List<DraftPage> = emptyList(),
    val activePageIndex: Int = 0,
    val selectedFilter: ScanFilter = ScanFilter.MAGIC_SCAN,
    val extractedText: String = "",
    val isRunningOcr: Boolean = false,
    val isRunningAiCleanup: Boolean = false,
    val aiCleanupMessage: String? = null,
    val isDetectingEdges: Boolean = false,
    val isSaving: Boolean = false,
    val isAdjustingCrop: Boolean = false,
    val aiEnhancementState: AiEnhancementUiState = AiEnhancementUiState.Idle,
    val rawPreviewBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val unannotatedPreviewBitmap: Bitmap? = null,
    val kycFrontPath: String? = null,
    val kycBackPath: String? = null,
    val kycStampText: String = "For KYC verification only"
) {
    val activePage: DraftPage? get() = pages.getOrNull(activePageIndex)
    val isKycSheet: Boolean get() = !kycFrontPath.isNullOrBlank() && !kycBackPath.isNullOrBlank()
}

data class PdfExportRequest(
    val title: String,
    val imagePaths: List<String>,
    val fallbackText: String = ""
) {
    val pageCount: Int get() = imagePaths.size.coerceAtLeast(if (fallbackText.isNotBlank()) 1 else 0)
}

data class AccountSummary(
    val userId: String,
    val displayName: String,
    val email: String?,
    val photoUrl: String?,
    val isGuest: Boolean = false
)

data class SecuritySettingsState(
    val hasPin: Boolean = false,
    val appLockEnabled: Boolean = false,
    val biometricEnabled: Boolean = true,
    val activeRole: AppRole = AppRole.OWNER
)

sealed class ConverterUiState {
    data object Idle : ConverterUiState()
    data class Converting(val tool: ConversionTool, val status: String) : ConverterUiState()
    data class Success(val result: ConversionResult) : ConverterUiState()
    data class Error(val tool: ConversionTool, val message: String) : ConverterUiState()
}

class ScannerViewModel(
    private val appContext: Context,
    private val cloudSyncRepository: CloudSyncRepository?,
    val accountSummary: AccountSummary
) : ViewModel() {

    private val currentUserId: String = accountSummary.userId
    private val isGuest: Boolean = accountSummary.isGuest

    private val repository = ScanRepository(
        scanDao = ScanDatabase.getInstance(appContext).scanDao(),
        context = appContext
    )

    val allScans: StateFlow<List<ScanItem>> = repository.allScans.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _cloudSyncError = MutableStateFlow<String?>(null)
    val cloudSyncError: StateFlow<String?> = _cloudSyncError.asStateFlow()

    val userProfile: StateFlow<UserProfile?> = if (isGuest || cloudSyncRepository == null) {
        flowOf(null)
    } else {
        cloudSyncRepository
            .observeUserProfile(currentUserId)
            .catch { e ->
                val cause = generateSequence<Throwable>(e) { it.cause }
                    .firstOrNull { it is FirebaseFirestoreException }
                    ?: e
                if (cause is CancellationException) throw cause
                handleFirestoreError(
                    cause as? Exception ?: Exception(cause),
                    OperationType.GET,
                    "users/$currentUserId"
                )
                _cloudSyncError.value = cause.localizedMessage ?: "Unable to load cloud profile"
                emit(null)
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = null
    )

    val cloudScans: StateFlow<List<CloudScanRecord>> = if (isGuest || cloudSyncRepository == null) {
        flowOf(emptyList())
    } else {
        cloudSyncRepository
            .observeCloudScans(currentUserId)
            .catch { e ->
                val cause = generateSequence<Throwable>(e) { it.cause }
                    .firstOrNull { it is FirebaseFirestoreException }
                    ?: e
                if (cause is CancellationException) throw cause
                handleFirestoreError(
                    cause as? Exception ?: Exception(cause),
                    OperationType.LIST,
                    "users/$currentUserId/scans"
                )
                _cloudSyncError.value = cause.localizedMessage ?: "Cloud sync unavailable"
                emit(emptyList())
            }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _preferredCropMode = MutableStateFlow(CropMode.AUTO)
    val preferredCropMode: StateFlow<CropMode> = _preferredCropMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _selectedKindFilter = MutableStateFlow<ScanKind?>(null)
    val selectedKindFilter: StateFlow<ScanKind?> = _selectedKindFilter.asStateFlow()

    private val _selectedFolderFilter = MutableStateFlow<String?>(null)
    val selectedFolderFilter: StateFlow<String?> = _selectedFolderFilter.asStateFlow()

    private val _selectedTagFilter = MutableStateFlow<String?>(null)
    val selectedTagFilter: StateFlow<String?> = _selectedTagFilter.asStateFlow()

    private val _customFolders = MutableStateFlow(SecurityVault.getCustomFolders(appContext))

    val availableFolders: StateFlow<List<String>> = combine(allScans, _customFolders) { scans, custom ->
        (DefaultFolders.PRESETS + custom + scans.map { it.folderName }).distinct()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DefaultFolders.PRESETS
    )

    val availableTags: StateFlow<List<String>> = combine(allScans, _selectedTagFilter) { scans, selected ->
        (DefaultTags.PRESETS + scans.flatMap { it.tags } + listOfNotNull(selected)).distinct()
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DefaultTags.PRESETS
    )

    val filteredScans: StateFlow<List<ScanItem>> = combine(
        allScans,
        _searchQuery,
        _selectedKindFilter,
        _selectedFolderFilter,
        _selectedTagFilter
    ) { scans, query, kindFilter, folderFilter, tagFilter ->
        scans.filter { item ->
            val matchesKind = kindFilter == null || item.kind == kindFilter
            val matchesFolder = folderFilter == null || item.folderName.equals(folderFilter, ignoreCase = true)
            val matchesTag = tagFilter == null || item.tags.any { it.equals(tagFilter, ignoreCase = true) }
            val q = query.trim().lowercase(Locale.getDefault())
            val matchesQuery = q.isEmpty() ||
                item.title.lowercase(Locale.getDefault()).contains(q) ||
                item.folderName.lowercase(Locale.getDefault()).contains(q) ||
                item.tags.any { it.lowercase(Locale.getDefault()).contains(q) } ||
                item.extractedText.lowercase(Locale.getDefault()).contains(q) ||
                item.qrRawValue.lowercase(Locale.getDefault()).contains(q) ||
                item.qrFormat.lowercase(Locale.getDefault()).contains(q) ||
                item.invoice.vendorName.lowercase(Locale.getDefault()).contains(q) ||
                item.invoice.invoiceNumber.lowercase(Locale.getDefault()).contains(q) ||
                item.invoice.gstin.lowercase(Locale.getDefault()).contains(q)
            matchesKind && matchesFolder && matchesTag && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    private val _securitySettings = MutableStateFlow(readSecurityState())
    val securitySettings: StateFlow<SecuritySettingsState> = _securitySettings.asStateFlow()

    private val _draftScan = MutableStateFlow<DraftScanState?>(null)
    val draftScan: StateFlow<DraftScanState?> = _draftScan.asStateFlow()

    private val _pendingIdFrontPath = MutableStateFlow<String?>(null)
    val pendingIdFrontPath: StateFlow<String?> = _pendingIdFrontPath.asStateFlow()

    private val _kycStampText = MutableStateFlow("For KYC verification only")
    val kycStampText: StateFlow<String> = _kycStampText.asStateFlow()

    private val _detectedBarcode = MutableStateFlow<DecodedBarcode?>(null)
    val detectedBarcode: StateFlow<DecodedBarcode?> = _detectedBarcode.asStateFlow()

    private val _sessionBarcodeCount = MutableStateFlow(0)
    val sessionBarcodeCount: StateFlow<Int> = _sessionBarcodeCount.asStateFlow()

    private val _isProcessingCapture = MutableStateFlow(false)
    val isProcessingCapture: StateFlow<Boolean> = _isProcessingCapture.asStateFlow()

    private val _storageBytes = MutableStateFlow(0L)
    val storageBytes: StateFlow<Long> = _storageBytes.asStateFlow()

    private val _activePdfExport = MutableStateFlow<PdfExportRequest?>(null)
    val activePdfExport: StateFlow<PdfExportRequest?> = _activePdfExport.asStateFlow()

    private val _converterState = MutableStateFlow<ConverterUiState>(ConverterUiState.Idle)
    val converterState: StateFlow<ConverterUiState> = _converterState.asStateFlow()

    private val _autoSaveJpgEnabled = MutableStateFlow(SecurityVault.isAutoSaveJpgEnabled(appContext))
    val autoSaveJpgEnabled: StateFlow<Boolean> = _autoSaveJpgEnabled.asStateFlow()

    private val _aiAutoEnhanceOnCapture = MutableStateFlow(SecurityVault.isAiAutoEnhanceEnabled(appContext))
    val aiAutoEnhanceOnCapture: StateFlow<Boolean> = _aiAutoEnhanceOnCapture.asStateFlow()

    private val _defaultScanFilter = MutableStateFlow(
        runCatching { ScanFilter.valueOf(SecurityVault.getDefaultScanFilterName(appContext)) }
            .getOrDefault(ScanFilter.MAGIC_SCAN)
    )
    val defaultScanFilter: StateFlow<ScanFilter> = _defaultScanFilter.asStateFlow()

    private val _defaultPdfPageSize = MutableStateFlow(SecurityVault.getDefaultPdfPageSize(appContext))
    val defaultPdfPageSize: StateFlow<PdfPageSize> = _defaultPdfPageSize.asStateFlow()

    private val _defaultPdfQuality = MutableStateFlow(SecurityVault.getDefaultPdfQuality(appContext))
    val defaultPdfQuality: StateFlow<PdfQuality> = _defaultPdfQuality.asStateFlow()

    private val _defaultOcrLanguage = MutableStateFlow(SecurityVault.getDefaultOcrLanguage(appContext))
    val defaultOcrLanguage: StateFlow<OcrLanguage> = _defaultOcrLanguage.asStateFlow()

    private val _isOpeningExternalPdf = MutableStateFlow(false)
    val isOpeningExternalPdf: StateFlow<Boolean> = _isOpeningExternalPdf.asStateFlow()

    private val _savedPageAiState = MutableStateFlow<AiEnhancementUiState>(AiEnhancementUiState.Idle)
    val savedPageAiState: StateFlow<AiEnhancementUiState> = _savedPageAiState.asStateFlow()

    private val _savedPageCleanupLoading = MutableStateFlow(false)
    val savedPageCleanupLoading: StateFlow<Boolean> = _savedPageCleanupLoading.asStateFlow()

    private val _savedPageOcrLoading = MutableStateFlow(false)
    val savedPageOcrLoading: StateFlow<Boolean> = _savedPageOcrLoading.asStateFlow()

    private val _isCreatingPdf = MutableStateFlow(false)
    val isCreatingPdf: StateFlow<Boolean> = _isCreatingPdf.asStateFlow()

    private val _aiAssistantLoading = MutableStateFlow(false)
    val aiAssistantLoading: StateFlow<Boolean> = _aiAssistantLoading.asStateFlow()

    private val _aiAssistantResult = MutableStateFlow<Pair<String, String>?>(null)
    val aiAssistantResult: StateFlow<Pair<String, String>?> = _aiAssistantResult.asStateFlow()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 10)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private var lastSavedBarcodeValue: String? = null
    private var lastSavedBarcodeTimeMs: Long = 0L

    init {
        refreshStorageUsage()
        if (!isGuest) {
            viewModelScope.launch {
                userProfile.collect { profile ->
                    if (profile != null) {
                        _preferredCropMode.value = profile.resolvedCropMode()
                        _cloudSyncError.value = null
                    }
                }
            }
        }
    }

    private fun readSecurityState() = SecuritySettingsState(
        hasPin = SecurityVault.hasPin(appContext),
        appLockEnabled = SecurityVault.isAppLockEnabled(appContext),
        biometricEnabled = SecurityVault.isBiometricEnabled(appContext),
        activeRole = SecurityVault.getActiveRole(appContext)
    )

    fun refreshSecuritySettings() {
        _securitySettings.value = readSecurityState()
    }

    fun configurePin(pin: String) {
        runCatching {
            SecurityVault.setPin(appContext, pin)
            refreshSecuritySettings()
            _events.tryEmit("App & Vault PIN lock enabled")
        }.onFailure {
            _events.tryEmit(it.localizedMessage ?: "Enter a 4 to 6 digit PIN")
        }
    }

    fun removePin() {
        SecurityVault.clearPin(appContext)
        refreshSecuritySettings()
        _events.tryEmit("App Lock PIN removed")
    }

    fun setAppLockEnabled(enabled: Boolean) {
        SecurityVault.setAppLockEnabled(appContext, enabled)
        refreshSecuritySettings()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        SecurityVault.setBiometricEnabled(appContext, enabled)
        refreshSecuritySettings()
    }

    fun setActiveRole(role: AppRole) {
        SecurityVault.setActiveRole(appContext, role)
        refreshSecuritySettings()
        _events.tryEmit("Role switched to ${role.label}")
    }

    fun setAutoSaveJpgEnabled(enabled: Boolean) {
        SecurityVault.setAutoSaveJpgEnabled(appContext, enabled)
        _autoSaveJpgEnabled.value = enabled
        _events.tryEmit(
            if (enabled) "Auto-save scans as JPG to Gallery enabled"
            else "Auto-save JPG to Gallery turned off"
        )
    }

    fun setAiAutoEnhanceOnCapture(enabled: Boolean) {
        SecurityVault.setAiAutoEnhanceEnabled(appContext, enabled)
        _aiAutoEnhanceOnCapture.value = enabled
        _events.tryEmit(
            if (enabled) "AI Auto Enhancement on capture enabled"
            else "AI Auto Enhancement on capture turned off"
        )
    }

    fun setDefaultScanFilter(filter: ScanFilter) {
        SecurityVault.setDefaultScanFilterName(appContext, filter.name)
        _defaultScanFilter.value = filter
        _events.tryEmit("Default scan filter set to ${filter.label}")
    }

    fun setDefaultPdfPageSize(size: PdfPageSize) {
        SecurityVault.setDefaultPdfPageSize(appContext, size)
        _defaultPdfPageSize.value = size
        _events.tryEmit("Default PDF page size set to ${size.label}")
    }

    fun setDefaultPdfQuality(quality: PdfQuality) {
        SecurityVault.setDefaultPdfQuality(appContext, quality)
        _defaultPdfQuality.value = quality
        _events.tryEmit("Default PDF quality set to ${quality.label}")
    }

    fun setDefaultOcrLanguage(language: OcrLanguage) {
        SecurityVault.setDefaultOcrLanguage(appContext, language)
        _defaultOcrLanguage.value = language
        _events.tryEmit("Default OCR language set to ${language.label}")
    }

    fun openExternalPdfForViewing(pdfUri: Uri, onOpened: (Long) -> Unit) {
        if (_isOpeningExternalPdf.value) return
        viewModelScope.launch {
            _isOpeningExternalPdf.value = true
            try {
                val rendered = DocumentConverter.convertPdfToImages(
                    context = appContext,
                    pdfUri = pdfUri,
                    tool = ConversionTool.PDF_TO_JPG
                )
                val conv = rendered.getOrElse { err ->
                    _events.tryEmit(err.localizedMessage ?: "Unable to open PDF file")
                    return@launch
                }
                val savedPaths = withContext(Dispatchers.IO) {
                    conv.outputFiles.mapNotNull { file ->
                        val bmp = ImageProcessor.decodeSampledBitmapFromFile(file.absolutePath)
                            ?: return@mapNotNull null
                        try {
                            ImageProcessor.saveBitmapToScans(appContext, bmp, prefix = "pdfview")
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
                if (savedPaths.isEmpty()) {
                    _events.tryEmit("No readable pages found in selected PDF")
                    return@launch
                }
                val cleanTitle = conv.title.replace('_', ' ').trim().ifEmpty { "Imported PDF" }
                val newId = repository.saveNewScan(
                    title = cleanTitle,
                    kind = ScanKind.DOCUMENT,
                    pagePaths = savedPaths,
                    appliedFilter = ScanFilter.ORIGINAL
                )
                refreshStorageUsage()
                syncScanToCloudIfSignedIn(
                    localScanId = newId,
                    title = cleanTitle,
                    kind = ScanKind.DOCUMENT,
                    pageCount = savedPaths.size,
                    extractedText = "",
                    qrRawValue = "",
                    qrFormat = "",
                    qrType = QrContentType.TEXT,
                    appliedFilter = ScanFilter.ORIGINAL,
                    cropMode = _preferredCropMode.value,
                    pinned = false
                )
                _events.tryEmit("Opened \"$cleanTitle\" (${savedPaths.size} pages) — ready to view, sign & comment")
                onOpened(newId)
            } finally {
                _isOpeningExternalPdf.value = false
            }
        }
    }

    fun createNewPdfDocument(
        title: String,
        subtitle: String,
        bodyText: String,
        pageStyle: PdfPageStyle,
        signaturePath: String?,
        onCreated: (Long) -> Unit
    ) {
        if (_isCreatingPdf.value) return
        viewModelScope.launch {
            _isCreatingPdf.value = true
            try {
                val cleanTitle = title.trim().ifEmpty { "New PDF Document" }
                val pagePaths = PdfCreatorEngine.renderNewPdfPages(
                    context = appContext,
                    title = cleanTitle,
                    subtitle = subtitle,
                    bodyText = bodyText,
                    pageStyle = pageStyle,
                    signaturePath = signaturePath
                )
                if (pagePaths.isEmpty()) {
                    _events.tryEmit("Unable to create PDF pages")
                    return@launch
                }
                val newId = repository.saveNewScan(
                    title = cleanTitle,
                    kind = ScanKind.DOCUMENT,
                    pagePaths = pagePaths,
                    extractedText = bodyText.trim(),
                    appliedFilter = ScanFilter.ORIGINAL
                )
                refreshStorageUsage()
                syncScanToCloudIfSignedIn(
                    localScanId = newId,
                    title = cleanTitle,
                    kind = ScanKind.DOCUMENT,
                    pageCount = pagePaths.size,
                    extractedText = bodyText.trim(),
                    qrRawValue = "",
                    qrFormat = "",
                    qrType = QrContentType.TEXT,
                    appliedFilter = ScanFilter.ORIGINAL,
                    cropMode = _preferredCropMode.value,
                    pinned = false
                )
                _events.tryEmit("Created \"$cleanTitle\" (${pagePaths.size} HD A4 ${if (pagePaths.size == 1) "page" else "pages"})")
                onCreated(newId)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                _events.tryEmit(e.localizedMessage ?: "Failed to create PDF")
            } finally {
                _isCreatingPdf.value = false
            }
        }
    }

    fun createPdfFromPhotos(imageUris: List<Uri>, onCreated: (Long) -> Unit) {
        if (imageUris.isEmpty() || _isCreatingPdf.value) return
        viewModelScope.launch {
            _isCreatingPdf.value = true
            try {
                val savedPaths = withContext(Dispatchers.IO) {
                    imageUris.mapNotNull { uri ->
                        val bmp = ImageProcessor.decodeSampledBitmapFromUri(appContext, uri)
                            ?: return@mapNotNull null
                        try {
                            ImageProcessor.saveBitmapToScans(appContext, bmp, prefix = "photopdf")
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
                if (savedPaths.isEmpty()) {
                    _events.tryEmit("Unable to read selected photos")
                    return@launch
                }
                val stamp = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
                val docTitle = "Photo PDF $stamp"
                val newId = repository.saveNewScan(
                    title = docTitle,
                    kind = ScanKind.DOCUMENT,
                    pagePaths = savedPaths,
                    appliedFilter = ScanFilter.ORIGINAL
                )
                refreshStorageUsage()
                syncScanToCloudIfSignedIn(
                    localScanId = newId,
                    title = docTitle,
                    kind = ScanKind.DOCUMENT,
                    pageCount = savedPaths.size,
                    extractedText = "",
                    qrRawValue = "",
                    qrFormat = "",
                    qrType = QrContentType.TEXT,
                    appliedFilter = ScanFilter.ORIGINAL,
                    cropMode = _preferredCropMode.value,
                    pinned = false
                )
                _events.tryEmit("Created \"$docTitle\" from ${savedPaths.size} photos")
                onCreated(newId)
            } finally {
                _isCreatingPdf.value = false
            }
        }
    }

    fun clearAiAssistantResult() {
        _aiAssistantResult.value = null
    }

    fun runAiSummaryOnSavedScan(item: ScanItem, pageIndex: Int) {
        if (_aiAssistantLoading.value) return
        viewModelScope.launch {
            _aiAssistantLoading.value = true
            try {
                val bmp = item.pagePaths.getOrNull(pageIndex)?.let { path ->
                    withContext(Dispatchers.IO) { ImageProcessor.decodeSampledBitmapFromFile(path) }
                }
                val result = try {
                    AiDocumentAssistant.summarizeDocument(
                        pageBitmap = bmp,
                        extractedText = item.extractedText,
                        title = item.title
                    )
                } finally {
                    bmp?.recycle()
                }
                result.onSuccess { summary ->
                    _aiAssistantResult.value = "AI Summary • ${item.title}" to summary
                }.onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "AI summary failed")
                }
            } finally {
                _aiAssistantLoading.value = false
            }
        }
    }

    fun runAiTranslateOnSavedScan(item: ScanItem, pageIndex: Int, targetLanguage: OcrLanguage) {
        if (_aiAssistantLoading.value) return
        viewModelScope.launch {
            _aiAssistantLoading.value = true
            try {
                val bmp = item.pagePaths.getOrNull(pageIndex)?.let { path ->
                    withContext(Dispatchers.IO) { ImageProcessor.decodeSampledBitmapFromFile(path) }
                }
                val result = try {
                    AiDocumentAssistant.translateDocument(
                        pageBitmap = bmp,
                        extractedText = item.extractedText,
                        targetLanguage = targetLanguage
                    )
                } finally {
                    bmp?.recycle()
                }
                result.onSuccess { translated ->
                    _aiAssistantResult.value = "AI Translation (${targetLanguage.label})" to translated
                }.onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "AI translation failed")
                }
            } finally {
                _aiAssistantLoading.value = false
            }
        }
    }

    fun applyAnnotationToSavedScanPage(
        item: ScanItem,
        pageIndex: Int,
        layer: PageAnnotationLayer
    ) {
        val targetPath = item.pagePaths.getOrNull(pageIndex) ?: return
        if (!layer.hasAnyAnnotation()) return
        viewModelScope.launch {
            val newPath = withContext(Dispatchers.Default) {
                val base = ImageProcessor.decodeSampledBitmapFromFile(targetPath) ?: return@withContext null
                val rendered = PageAnnotationEngine.bakeAnnotationsOntoBitmap(base, layer)
                if (rendered !== base) base.recycle()
                val saved = ImageProcessor.saveBitmapToScans(appContext, rendered, prefix = "signed")
                rendered.recycle()
                saved
            } ?: run {
                _events.tryEmit("Unable to save annotations on this page")
                return@launch
            }
            val updatedPaths = item.pagePaths.toMutableList().apply { set(pageIndex, newPath) }
            val updatedItem = item.copy(pagePaths = updatedPaths, updatedAt = System.currentTimeMillis())
            repository.updateScan(updatedItem)
            runCatching { File(targetPath).delete() }
            syncItemToCloudIfSignedIn(updatedItem, _preferredCropMode.value)
            refreshStorageUsage()
            _events.tryEmit("Saved signature & comments to Page ${pageIndex + 1}")
        }
    }

    fun createCustomFolder(name: String) {
        val clean = name.trim().take(28)
        if (clean.isEmpty()) return
        SecurityVault.addCustomFolder(appContext, clean)
        _customFolders.value = SecurityVault.getCustomFolders(appContext)
        _events.tryEmit("Folder \"$clean\" created")
    }

    fun selectFolderFilter(folder: String?) {
        _selectedFolderFilter.value = folder
    }

    fun selectTagFilter(tag: String?) {
        _selectedTagFilter.value = tag
    }

    fun setPreferredCropMode(mode: CropMode) {
        if (_preferredCropMode.value == mode) return
        _preferredCropMode.value = mode
        if (!isGuest && cloudSyncRepository != null) {
            viewModelScope.launch {
                cloudSyncRepository.updateDefaultCropMode(currentUserId, mode)
                    .onFailure { _cloudSyncError.value = it.localizedMessage }
            }
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun selectKindFilter(kind: ScanKind?) {
        _selectedKindFilter.value = kind
    }

    fun observeScan(scanId: Long): Flow<ScanItem?> = repository.observeScan(scanId)

    fun refreshStorageUsage() {
        viewModelScope.launch {
            _storageBytes.value = repository.getLocalStorageBytes()
        }
    }

    fun updateKycStampText(text: String) {
        _kycStampText.value = text
    }

    fun cancelPendingIdFront() {
        val old = _pendingIdFrontPath.value
        _pendingIdFrontPath.value = null
        if (old != null) {
            viewModelScope.launch(Dispatchers.IO) { runCatching { File(old).delete() } }
        }
    }

    // --- PDF Export & Multi-Channel Sharing ---

    fun openPdfExportForScan(item: ScanItem) {
        _activePdfExport.value = PdfExportRequest(
            title = item.title,
            imagePaths = item.pagePaths,
            fallbackText = item.extractedText.ifBlank { item.qrRawValue }
        )
    }

    fun openPdfExportForMultipleScans(selectedIds: Set<Long>) {
        val selected = allScans.value.filter { it.id in selectedIds }
        if (selected.isEmpty()) return
        val combinedPaths = selected.flatMap { it.pagePaths }
        val combinedText = selected
            .mapNotNull { scan ->
                val body = scan.extractedText.ifBlank { scan.qrRawValue }
                if (body.isNotBlank()) "${scan.title}\n$body" else null
            }
            .joinToString("\n\n---\n\n")
        val stamp = SimpleDateFormat("MMM d", Locale.getDefault()).format(Date())
        _activePdfExport.value = PdfExportRequest(
            title = "Combined_Scans_${selected.size}docs_$stamp",
            imagePaths = combinedPaths,
            fallbackText = combinedText
        )
    }

    fun dismissPdfExport() {
        _activePdfExport.value = null
    }

    suspend fun compilePdfFile(request: PdfExportRequest, options: PdfCompileOptions): File? {
        return PdfExporter.compileMultiPagePdf(
            context = appContext,
            imagePaths = request.imagePaths,
            options = options,
            fallbackText = request.fallbackText
        )
    }

    fun sharePdfViaEmail(file: File, title: String, pageCount: Int) {
        PdfExporter.sharePdfViaEmail(appContext, file, title, pageCount)
    }

    fun sharePdfViaWhatsApp(file: File, title: String) {
        PdfExporter.shareToWhatsApp(appContext, file, title, "application/pdf")
    }

    fun sharePdfViaTelegram(file: File, title: String) {
        PdfExporter.shareToTelegram(appContext, file, title, "application/pdf")
    }

    fun sharePdfViaMessaging(file: File, title: String) {
        PdfExporter.sharePdfViaMessagingOrCloud(
            context = appContext,
            pdfFile = file,
            documentTitle = title,
            chooserTitle = "Share via Bluetooth or Apps"
        )
    }

    fun sharePdfToCloud(file: File, title: String) {
        PdfExporter.shareToCloudDrive(appContext, file, title, "application/pdf")
    }

    fun sharePdfToDropbox(file: File, title: String) {
        PdfExporter.shareToDropbox(appContext, file, title, "application/pdf")
    }

    fun sharePdfToOneDrive(file: File, title: String) {
        PdfExporter.shareToOneDrive(appContext, file, title, "application/pdf")
    }

    suspend fun compileScanToTempPdf(item: ScanItem): File? {
        return PdfExporter.compileMultiPagePdf(
            context = appContext,
            imagePaths = item.pagePaths,
            options = PdfCompileOptions(
                title = item.title,
                pageSize = PdfPageSize.A4,
                quality = PdfQuality.HIGH,
                includePageNumbers = item.pagePaths.size > 1
            ),
            fallbackText = item.extractedText.ifBlank { item.qrRawValue }
        )
    }

    suspend fun compileBitmapToTempPdf(bitmap: Bitmap, title: String): File? {
        val tempPath = ImageProcessor.saveBitmapToScans(appContext, bitmap, prefix = "print_tmp")
        return try {
            PdfExporter.compileMultiPagePdf(
                context = appContext,
                imagePaths = listOf(tempPath),
                options = PdfCompileOptions(
                    title = title,
                    pageSize = PdfPageSize.FIT_IMAGE,
                    quality = PdfQuality.HIGH,
                    includePageNumbers = false
                )
            )
        } finally {
            withContext(Dispatchers.IO) { runCatching { File(tempPath).delete() } }
        }
    }

    fun saveCompiledPdfToUri(file: File, destinationUri: Uri) {
        viewModelScope.launch {
            val success = PdfExporter.copyFileToUri(appContext, file, destinationUri)
            _events.tryEmit(if (success) "PDF saved to selected storage" else "Failed to save PDF")
        }
    }

    fun savePdfExportRequestAsJpgToGallery(request: PdfExportRequest) {
        if (request.imagePaths.isEmpty()) {
            _events.tryEmit("No scanned image pages available to save as JPG")
            return
        }
        viewModelScope.launch {
            val result = PdfExporter.saveImagePathsAsJpgToGallery(
                context = appContext,
                imagePaths = request.imagePaths,
                title = request.title
            )
            result.onSuccess { count ->
                _events.tryEmit(
                    "Saved $count HD ${if (count == 1) "JPG" else "JPGs"} to Pictures/PDF Scaner"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save JPG to Gallery")
            }
        }
    }

    // --- Live QR, UPI & Retail Barcode (EAN-13, UPC-A, Code 128) ---

    fun onLiveBarcodeDetected(barcode: DecodedBarcode) {
        if (_detectedBarcode.value?.rawValue == barcode.rawValue) return
        _detectedBarcode.value = barcode

        val now = System.currentTimeMillis()
        if (lastSavedBarcodeValue == barcode.rawValue && (now - lastSavedBarcodeTimeMs) < 5_000L) {
            return
        }
        lastSavedBarcodeValue = barcode.rawValue
        lastSavedBarcodeTimeMs = now
        _sessionBarcodeCount.value = _sessionBarcodeCount.value + 1

        viewModelScope.launch {
            val friendlyTitle = when {
                barcode.contentType == QrContentType.UPI && !barcode.upiName.isNullOrBlank() ->
                    "UPI: ${barcode.upiName}"
                barcode.contentType == QrContentType.UPI && !barcode.upiVpa.isNullOrBlank() ->
                    "UPI: ${barcode.upiVpa}"
                !barcode.wifiSsid.isNullOrBlank() -> "Wi-Fi: ${barcode.wifiSsid}"
                barcode.isRetailBarcode -> "${barcode.formatLabel}: ${barcode.displayValue}"
                barcode.displayValue.length > 36 -> barcode.displayValue.take(36) + "…"
                else -> barcode.displayValue
            }
            val folder = if (barcode.isRetailBarcode) "Invoices & Bills" else "General"
            val newId = repository.saveNewScan(
                title = friendlyTitle,
                kind = ScanKind.QR_CODE,
                qrRawValue = barcode.rawValue,
                qrFormat = barcode.formatLabel,
                qrType = barcode.contentType,
                folderName = folder
            )
            refreshStorageUsage()
            syncScanToCloudIfSignedIn(
                localScanId = newId,
                title = friendlyTitle,
                kind = ScanKind.QR_CODE,
                pageCount = 0,
                extractedText = "",
                qrRawValue = barcode.rawValue,
                qrFormat = barcode.formatLabel,
                qrType = barcode.contentType,
                appliedFilter = ScanFilter.ORIGINAL,
                cropMode = _preferredCropMode.value,
                pinned = false
            )
        }
    }

    fun dismissDetectedBarcode() {
        _detectedBarcode.value = null
    }

    // --- Camera Capture & Photo Import Pipeline ---

    fun handleCapturedFile(
        file: File,
        mode: ScannerMode,
        appendToScanId: Long = -1L,
        cropMode: CropMode = _preferredCropMode.value,
        liveDetectedQuad: DocumentQuad? = null,
        stayInBatchMode: Boolean = false,
        onReadyForEditor: () -> Unit,
        onAppendedToExisting: (Long) -> Unit
    ) {
        viewModelScope.launch {
            _isProcessingCapture.value = true
            try {
                val bitmap = ImageProcessor.decodeSampledBitmapFromFile(file.absolutePath)
                if (bitmap == null) {
                    _events.tryEmit("Unable to read captured image")
                    return@launch
                }
                processIncomingBitmap(
                    bitmap = bitmap,
                    mode = mode,
                    appendToScanId = appendToScanId,
                    cropMode = cropMode,
                    liveDetectedQuad = liveDetectedQuad,
                    stayInBatchMode = stayInBatchMode,
                    onReadyForEditor = onReadyForEditor,
                    onAppendedToExisting = onAppendedToExisting
                )
            } finally {
                _isProcessingCapture.value = false
            }
        }
    }

    fun handleImportedUri(
        uri: Uri,
        mode: ScannerMode,
        appendToScanId: Long = -1L,
        cropMode: CropMode = _preferredCropMode.value,
        onReadyForEditor: () -> Unit,
        onAppendedToExisting: (Long) -> Unit
    ) {
        viewModelScope.launch {
            _isProcessingCapture.value = true
            try {
                val bitmap = ImageProcessor.decodeSampledBitmapFromUri(appContext, uri)
                if (bitmap == null) {
                    _events.tryEmit("Unable to open selected photo")
                    return@launch
                }
                processIncomingBitmap(
                    bitmap = bitmap,
                    mode = mode,
                    appendToScanId = appendToScanId,
                    cropMode = cropMode,
                    liveDetectedQuad = null,
                    stayInBatchMode = false,
                    onReadyForEditor = onReadyForEditor,
                    onAppendedToExisting = onAppendedToExisting
                )
            } finally {
                _isProcessingCapture.value = false
            }
        }
    }

    private suspend fun processIncomingBitmap(
        bitmap: Bitmap,
        mode: ScannerMode,
        appendToScanId: Long,
        cropMode: CropMode,
        liveDetectedQuad: DocumentQuad?,
        stayInBatchMode: Boolean,
        onReadyForEditor: () -> Unit,
        onAppendedToExisting: (Long) -> Unit
    ) {
        if (mode == ScannerMode.QR_BARCODE) {
            val codes = MlKitHelper.scanBarcodesFromBitmap(bitmap)
            if (codes.isNotEmpty()) {
                onLiveBarcodeDetected(codes.first())
                _events.tryEmit("Decoded ${codes.first().formatLabel}")
            } else {
                _events.tryEmit("No QR or barcode found in image")
            }
            return
        }

        // ID Card & Passport KYC Mode (2-step Front + Back onto one A4 HD sheet with stamp)
        if (mode == ScannerMode.ID_KYC && appendToScanId <= 0L) {
            val detected = DocumentBoundaryDetector.detectFromBitmap(bitmap)
                ?: liveDetectedQuad?.takeIf { it.isReasonableDocument() }
            val croppedCard = if (detected != null) {
                DocumentBoundaryDetector.cropAndDewarp(bitmap, detected)
            } else {
                bitmap
            }
            val pendingFront = _pendingIdFrontPath.value
            if (pendingFront == null) {
                val frontPath = ImageProcessor.saveBitmapToScans(appContext, croppedCard, prefix = "kyc_front")
                _pendingIdFrontPath.value = frontPath
                _events.tryEmit("Front side captured! Now scan the BACK side of the ID.")
                return
            } else {
                val backPath = ImageProcessor.saveBitmapToScans(appContext, croppedCard, prefix = "kyc_back")
                _pendingIdFrontPath.value = null
                val frontBmp = ImageProcessor.decodeSampledBitmapFromFile(pendingFront) ?: croppedCard
                val stamp = _kycStampText.value
                val composedA4 = withContext(Dispatchers.Default) {
                    SmartDocumentProcessor.composeIdKycA4Sheet(frontBmp, croppedCard, stamp)
                }
                if (frontBmp !== croppedCard) frontBmp.recycle()
                val sheetPath = ImageProcessor.saveBitmapToScans(appContext, composedA4, prefix = "kyc_sheet")
                composedA4.recycle()
                val stampDate = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
                val kycPage = DraftPage(
                    id = "kyc_${System.currentTimeMillis()}",
                    rawPath = sheetPath,
                    cropQuad = DocumentQuad.fullFrame(),
                    autoCropEnabled = false,
                    wasAutoDetected = true,
                    cropMode = CropMode.AUTO
                )
                _draftScan.value = DraftScanState(
                    title = "KYC ID Sheet $stampDate",
                    kind = ScanKind.DOCUMENT,
                    folderName = "KYC & IDs",
                    isLocked = false,
                    pages = listOf(kycPage),
                    activePageIndex = 0,
                    selectedFilter = ScanFilter.ORIGINAL,
                    kycFrontPath = pendingFront,
                    kycBackPath = backPath,
                    kycStampText = stamp
                )
                renderActiveDraftPreview()
                _events.tryEmit("Front & Back paired onto A4 KYC Sheet")
                onReadyForEditor()
                return
            }
        }

        // Book Mode: Splits a two-page open book spread cleanly into Left & Right flat pages
        if (mode == ScannerMode.BOOK_SPLIT && appendToScanId <= 0L) {
            val (leftPath, rightPath) = withContext(Dispatchers.Default) {
                val detected = DocumentBoundaryDetector.detectFromBitmap(bitmap)
                    ?: liveDetectedQuad?.takeIf { it.isReasonableDocument() }
                val flatSpread = if (cropMode == CropMode.AUTO && detected != null) {
                    DocumentBoundaryDetector.cropAndDewarp(bitmap, detected)
                } else {
                    bitmap
                }
                val (leftBmp, rightBmp) = SmartDocumentProcessor.splitBookSpread(flatSpread)
                val lp = ImageProcessor.saveBitmapToScans(appContext, leftBmp, prefix = "book_l")
                val rp = ImageProcessor.saveBitmapToScans(appContext, rightBmp, prefix = "book_r")
                leftBmp.recycle()
                rightBmp.recycle()
                lp to rp
            }
            val nowMs = System.currentTimeMillis()
            val leftPage = DraftPage(
                id = "bl_$nowMs",
                rawPath = leftPath,
                cropQuad = DocumentQuad.fullFrame(),
                autoCropEnabled = false,
                wasAutoDetected = true,
                cropMode = CropMode.AUTO
            )
            val rightPage = DraftPage(
                id = "br_${nowMs + 1}",
                rawPath = rightPath,
                cropQuad = DocumentQuad.fullFrame(),
                autoCropEnabled = false,
                wasAutoDetected = true,
                cropMode = CropMode.AUTO
            )
            val currentDraft = _draftScan.value
            val stampDate = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
            _draftScan.value = if (currentDraft == null) {
                DraftScanState(
                    title = "Book Scan $stampDate",
                    kind = ScanKind.DOCUMENT,
                    folderName = "General",
                    pages = listOf(leftPage, rightPage),
                    activePageIndex = 0,
                    selectedFilter = _defaultScanFilter.value
                )
            } else {
                val combined = currentDraft.pages + listOf(leftPage, rightPage)
                currentDraft.copy(pages = combined, activePageIndex = combined.size - 2)
            }
            renderActiveDraftPreview()
            _events.tryEmit("Book spread split into 2 flat pages")
            if (!stayInBatchMode) onReadyForEditor()
            return
        }

        val isAutoMode = cropMode == CropMode.AUTO
        val detectedQuad = DocumentBoundaryDetector.detectFromBitmap(bitmap)
            ?: liveDetectedQuad?.takeIf { it.isReasonableDocument() }

        val savedRawPath = ImageProcessor.saveBitmapToScans(appContext, bitmap, prefix = "raw")

        if (appendToScanId > 0L) {
            val existing = repository.getScan(appendToScanId)
            if (existing != null) {
                val cropped = if (isAutoMode && detectedQuad != null) {
                    DocumentBoundaryDetector.cropAndDewarp(bitmap, detectedQuad)
                } else {
                    bitmap
                }
                val filtered = ImageProcessor.applyOpticalFilter(cropped, existing.appliedFilter)
                val finalPath = ImageProcessor.saveBitmapToScans(appContext, filtered, prefix = "page")
                File(savedRawPath).delete()
                val updated = existing.copy(pagePaths = existing.pagePaths + finalPath)
                repository.updateScan(updated)
                syncItemToCloudIfSignedIn(updated, cropMode)
                refreshStorageUsage()
                _events.tryEmit(
                    if (isAutoMode && detectedQuad != null) "Auto-cropped & added Page ${updated.pageCount}"
                    else "Page ${updated.pageCount} added"
                )
                onAppendedToExisting(appendToScanId)
                return
            }
        }

        val initialQuad = when {
            isAutoMode -> detectedQuad
            else -> detectedQuad ?: DocumentQuad.manualDefault()
        }

        val newPage = DraftPage(
            id = "p_${System.currentTimeMillis()}",
            rawPath = savedRawPath,
            cropQuad = initialQuad,
            autoCropEnabled = if (isAutoMode) detectedQuad != null else true,
            wasAutoDetected = detectedQuad != null,
            cropMode = cropMode
        )

        val currentDraft = _draftScan.value
        val targetKind = if (mode == ScannerMode.OCR_TEXT) ScanKind.OCR_TEXT else ScanKind.DOCUMENT
        val stamp = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date())
        val defaultTitle = if (targetKind == ScanKind.OCR_TEXT) "OCR / Note $stamp" else "Scan $stamp"
        val openManualCropperDirectly = !isAutoMode && !stayInBatchMode

        val updatedDraft = if (currentDraft == null) {
            DraftScanState(
                title = defaultTitle,
                kind = targetKind,
                folderName = "General",
                pages = listOf(newPage),
                activePageIndex = 0,
                selectedFilter = _defaultScanFilter.value,
                isAdjustingCrop = openManualCropperDirectly
            )
        } else {
            val newPages = currentDraft.pages + newPage
            currentDraft.copy(
                pages = newPages,
                activePageIndex = newPages.lastIndex,
                isAdjustingCrop = openManualCropperDirectly
            )
        }

        _draftScan.value = updatedDraft
        renderActiveDraftPreview()

        if (!isAutoMode) {
            _events.tryEmit("Manual Crop: drag the 4 corners to frame your document")
        } else if (detectedQuad != null) {
            _events.tryEmit("Auto-cropped document edges (Page ${updatedDraft.pages.size})")
        } else if (stayInBatchMode) {
            _events.tryEmit("Captured Page ${updatedDraft.pages.size}")
        }

        if (mode == ScannerMode.OCR_TEXT && isAutoMode) {
            runOcrOnActiveDraft()
        }

        if (_aiAutoEnhanceOnCapture.value && isAutoMode && !stayInBatchMode) {
            runAiAutoEnhanceOnActiveDraft()
        }

        if (!stayInBatchMode) {
            onReadyForEditor()
        }
    }

    // --- Draft Editor Operations (Crop, Filter, Annotations, KYC Stamp, Invoice Fields, Folders) ---

    fun updateDraftKycStamp(newStamp: String) {
        val draft = _draftScan.value ?: return
        val frontPath = draft.kycFrontPath ?: return
        val backPath = draft.kycBackPath ?: return
        val page = draft.pages.firstOrNull() ?: return
        viewModelScope.launch {
            val recomposedPath = withContext(Dispatchers.Default) {
                val f = ImageProcessor.decodeSampledBitmapFromFile(frontPath) ?: return@withContext null
                val b = ImageProcessor.decodeSampledBitmapFromFile(backPath) ?: return@withContext null
                val sheet = SmartDocumentProcessor.composeIdKycA4Sheet(f, b, newStamp)
                f.recycle()
                b.recycle()
                val path = ImageProcessor.saveBitmapToScans(appContext, sheet, prefix = "kyc_sheet")
                sheet.recycle()
                runCatching { File(page.rawPath).delete() }
                path
            } ?: return@launch

            _kycStampText.value = newStamp
            _draftScan.update { cur ->
                if (cur == null) return@update null
                val pages = cur.pages.toMutableList()
                if (pages.isNotEmpty()) pages[0] = pages[0].copy(rawPath = recomposedPath)
                cur.copy(pages = pages, kycStampText = newStamp)
            }
            renderActiveDraftPreview()
            _events.tryEmit("KYC stamp updated")
        }
    }

    fun updateActivePageAnnotations(layer: PageAnnotationLayer) {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(annotations = layer)
        _draftScan.value = draft.copy(pages = updatedPages)
        renderActiveDraftPreview()
        _events.tryEmit("Edits & signature applied to Page ${draft.activePageIndex + 1}")
    }

    fun selectDraftPage(index: Int) {
        val draft = _draftScan.value ?: return
        if (index !in draft.pages.indices) return
        val nextPlan = draft.pages[index].aiPlan
        _draftScan.value = draft.copy(
            activePageIndex = index,
            isAdjustingCrop = false,
            aiEnhancementState = if (nextPlan != null) AiEnhancementUiState.Applied(nextPlan) else AiEnhancementUiState.Idle
        )
        renderActiveDraftPreview()
    }

    fun moveDraftPage(fromIndex: Int, toIndex: Int) {
        val draft = _draftScan.value ?: return
        if (fromIndex !in draft.pages.indices || toIndex !in draft.pages.indices) return
        val mutable = draft.pages.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved)
        _draftScan.value = draft.copy(pages = mutable, activePageIndex = toIndex)
        renderActiveDraftPreview()
    }

    fun removeDraftPage(index: Int) {
        val draft = _draftScan.value ?: return
        if (index !in draft.pages.indices) return
        val removed = draft.pages[index]
        viewModelScope.launch(Dispatchers.IO) { runCatching { File(removed.rawPath).delete() } }
        val remaining = draft.pages.toMutableList().apply { removeAt(index) }
        if (remaining.isEmpty()) {
            _draftScan.value = null
            return
        }
        val nextIndex = index.coerceAtMost(remaining.lastIndex)
        _draftScan.value = draft.copy(pages = remaining, activePageIndex = nextIndex, isAdjustingCrop = false)
        renderActiveDraftPreview()
    }

    fun switchActivePageToManualCrop() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val ensuredQuad = page.cropQuad ?: DocumentQuad.manualDefault()
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(
            cropQuad = ensuredQuad,
            cropMode = CropMode.MANUAL,
            autoCropEnabled = true
        )
        _draftScan.value = draft.copy(pages = updatedPages, isAdjustingCrop = true)
        renderActiveDraftPreview()
    }

    fun switchActivePageToAutoCrop() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(cropMode = CropMode.AUTO)
        _draftScan.value = draft.copy(pages = updatedPages, isAdjustingCrop = false)
        redetectActivePageBoundaries()
    }

    fun toggleCropAdjustmentMode(enabled: Boolean) {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val ensuredQuad = page.cropQuad ?: DocumentQuad.manualDefault()
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(
            cropQuad = ensuredQuad,
            cropMode = if (enabled) CropMode.MANUAL else page.cropMode
        )
        _draftScan.value = draft.copy(pages = updatedPages, isAdjustingCrop = enabled)
        renderActiveDraftPreview()
    }

    fun updateActiveDraftCropCorner(cornerIndex: Int, newPoint: NormalizedPoint) {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val current = page.cropQuad ?: DocumentQuad.manualDefault()
        val clamped = newPoint.clamped()
        val updatedQuad = when (cornerIndex) {
            0 -> current.copy(topLeft = clamped)
            1 -> current.copy(topRight = clamped)
            2 -> current.copy(bottomRight = clamped)
            else -> current.copy(bottomLeft = clamped)
        }
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(
            cropQuad = updatedQuad,
            autoCropEnabled = true,
            cropMode = CropMode.MANUAL
        )
        _draftScan.value = draft.copy(pages = updatedPages)
    }

    fun applyManualCropAndCloseAdjuster() {
        _draftScan.update { it?.copy(isAdjustingCrop = false) }
        renderActiveDraftPreview()
        _events.tryEmit("Manual perspective crop applied")
    }

    fun toggleActivePageAutoCrop() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val nextEnabled = !page.autoCropEnabled
        if (nextEnabled && page.cropQuad == null) {
            redetectActivePageBoundaries()
            return
        }
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(autoCropEnabled = nextEnabled)
        _draftScan.value = draft.copy(pages = updatedPages)
        renderActiveDraftPreview()
    }

    fun redetectActivePageBoundaries() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        viewModelScope.launch {
            _draftScan.update { it?.copy(isDetectingEdges = true) }
            try {
                val detected = withContext(Dispatchers.Default) {
                    val raw = ImageProcessor.decodeSampledBitmapFromFile(page.rawPath) ?: return@withContext null
                    val rotated = ImageProcessor.rotateBitmap(raw, page.rotationDegrees)
                    DocumentBoundaryDetector.detectFromBitmap(rotated)
                }
                _draftScan.update { current ->
                    if (current == null) return@update null
                    val idx = current.activePageIndex
                    val target = current.pages.getOrNull(idx) ?: return@update current.copy(isDetectingEdges = false)
                    val pages = current.pages.toMutableList()
                    pages[idx] = target.copy(
                        cropQuad = detected ?: DocumentQuad.fullFrame(),
                        autoCropEnabled = detected != null,
                        wasAutoDetected = detected != null,
                        cropMode = if (detected != null) CropMode.AUTO else target.cropMode
                    )
                    current.copy(pages = pages, isDetectingEdges = false)
                }
                renderActiveDraftPreview()
                _events.tryEmit(
                    if (detected != null) "Auto-Crop edges detected" else "No crisp edge lock — use Manual Crop"
                )
            } catch (_: Exception) {
                _draftScan.update { it?.copy(isDetectingEdges = false) }
            }
        }
    }

    fun resetActivePageFullFrame() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(
            cropQuad = DocumentQuad.fullFrame(),
            autoCropEnabled = false
        )
        _draftScan.value = draft.copy(pages = updatedPages)
        renderActiveDraftPreview()
    }

    fun updateDraftTitle(title: String) {
        _draftScan.update { it?.copy(title = title) }
    }

    fun updateDraftKind(kind: ScanKind) {
        _draftScan.update { current ->
            val nextFolder = if (kind == ScanKind.RECEIPT && current?.folderName == "General") {
                "Invoices & Bills"
            } else {
                current?.folderName ?: "General"
            }
            current?.copy(kind = kind, folderName = nextFolder)
        }
    }

    fun updateDraftFolder(folder: String) {
        _draftScan.update { it?.copy(folderName = folder) }
    }

    fun toggleDraftTag(tag: String) {
        val clean = tag.trim().take(24)
        if (clean.isEmpty()) return
        _draftScan.update { cur ->
            if (cur == null) return@update null
            val next = if (cur.tags.any { it.equals(clean, ignoreCase = true) }) {
                cur.tags.filterNot { it.equals(clean, ignoreCase = true) }
            } else {
                cur.tags + clean
            }
            cur.copy(tags = next)
        }
    }

    fun addCustomDraftTag(tag: String) {
        val clean = tag.trim().take(24)
        if (clean.isEmpty()) return
        _draftScan.update { cur ->
            if (cur == null) return@update null
            if (cur.tags.any { it.equals(clean, ignoreCase = true) }) cur
            else cur.copy(tags = cur.tags + clean)
        }
    }

    fun updateDraftLocked(locked: Boolean) {
        _draftScan.update { it?.copy(isLocked = locked) }
    }

    fun updateDraftInvoice(invoice: InvoiceMetadata) {
        _draftScan.update { it?.copy(invoice = invoice) }
    }

    fun updateDraftFilter(filter: ScanFilter) {
        _draftScan.update { cur ->
            if (cur == null) return@update null
            val pages = cur.pages.toMutableList()
            val idx = cur.activePageIndex
            if (idx in pages.indices && pages[idx].aiPlan != null) {
                pages[idx] = pages[idx].copy(aiPlan = null)
            }
            cur.copy(
                pages = pages,
                selectedFilter = filter,
                aiEnhancementState = AiEnhancementUiState.Idle
            )
        }
        renderActiveDraftPreview()
    }

    fun runAiAutoEnhanceOnActiveDraft() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val targetPageId = page.id
        if (draft.aiEnhancementState is AiEnhancementUiState.Analyzing) return

        viewModelScope.launch {
            _draftScan.update { it?.copy(aiEnhancementState = AiEnhancementUiState.Analyzing) }
            try {
                val croppedBitmap = withContext(Dispatchers.Default) {
                    val raw = ImageProcessor.decodeSampledBitmapFromFile(page.rawPath) ?: return@withContext null
                    val rotated = ImageProcessor.rotateBitmap(raw, page.rotationDegrees)
                    if (page.autoCropEnabled && page.cropQuad != null && page.cropQuad.isConvex()) {
                        DocumentBoundaryDetector.cropAndDewarp(rotated, page.cropQuad)
                    } else {
                        rotated
                    }
                }
                if (croppedBitmap == null) {
                    _draftScan.update {
                        it?.copy(aiEnhancementState = AiEnhancementUiState.Error("Unable to load page image for AI analysis."))
                    }
                    return@launch
                }

                val result = AiDocumentEnhancer.analyzeDocumentForEnhancement(croppedBitmap)
                result.onSuccess { plan ->
                    _draftScan.update { current ->
                        if (current == null) return@update null
                        val pages = current.pages.toMutableList()
                        val idx = pages.indexOfFirst { it.id == targetPageId }
                        if (idx !in pages.indices) return@update current
                        pages[idx] = pages[idx].copy(aiPlan = plan)
                        val shouldReplaceTitle = plan.suggestedTitle.isNotBlank() && (
                            current.title.isBlank() ||
                                current.title.startsWith("Scan ") ||
                                current.title.startsWith("OCR / Note ") ||
                                current.title.startsWith("Book Scan ")
                            )
                        current.copy(
                            pages = pages,
                            selectedFilter = plan.recommendedFilter,
                            title = if (shouldReplaceTitle) plan.suggestedTitle else current.title,
                            aiEnhancementState = AiEnhancementUiState.Applied(plan)
                        )
                    }
                    renderActiveDraftPreview()
                    _events.tryEmit("AI Enhanced (${plan.qualityScoreBefore} → ${plan.qualityScoreAfter}): ${plan.summary}")
                }.onFailure { err ->
                    val message = err.localizedMessage ?: "AI auto enhancement failed. Please try again."
                    _draftScan.update {
                        it?.copy(aiEnhancementState = AiEnhancementUiState.Error(message))
                    }
                    _events.tryEmit(message)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val message = e.localizedMessage ?: "AI auto enhancement failed."
                _draftScan.update {
                    it?.copy(aiEnhancementState = AiEnhancementUiState.Error(message))
                }
                _events.tryEmit(message)
            }
        }
    }

    fun clearAiEnhancementOnActiveDraft() {
        _draftScan.update { cur ->
            if (cur == null) return@update null
            val pages = cur.pages.toMutableList()
            val idx = cur.activePageIndex
            if (idx in pages.indices) {
                pages[idx] = pages[idx].copy(aiPlan = null)
            }
            cur.copy(pages = pages, aiEnhancementState = AiEnhancementUiState.Idle)
        }
        renderActiveDraftPreview()
        _events.tryEmit("AI enhancement reverted")
    }

    fun rotateActiveDraftPage(deltaDegrees: Float) {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val rotatedQuad = page.cropQuad?.let { quad ->
            if (deltaDegrees > 0f) quad.rotateClockwise90() else quad.rotateCounterClockwise90()
        }
        val updatedPages = draft.pages.toMutableList()
        updatedPages[draft.activePageIndex] = page.copy(
            rotationDegrees = (page.rotationDegrees + deltaDegrees) % 360f,
            cropQuad = rotatedQuad
        )
        _draftScan.value = draft.copy(pages = updatedPages)
        renderActiveDraftPreview()
    }

    fun updateDraftExtractedText(text: String) {
        _draftScan.update { it?.copy(extractedText = text) }
    }

    fun runOcrOnActiveDraft() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        viewModelScope.launch {
            _draftScan.update { it?.copy(isRunningOcr = true) }
            try {
                val prepared = buildBaseProcessedBitmapForPage(page, ScanFilter.ORIGINAL)
                if (prepared != null) {
                    val text = MlKitHelper.recognizeTextFromBitmap(prepared)
                    val parsedInvoice = SmartDocumentProcessor.parseInvoiceMetadata(text)
                    val looksLikeInvoice = parsedInvoice.gstin.isNotBlank() ||
                        parsedInvoice.invoiceNumber.isNotBlank() ||
                        parsedInvoice.totalAmount.isNotBlank()
                    _draftScan.update { current ->
                        if (current == null) return@update null
                        current.copy(
                            extractedText = if (text.isNotBlank()) text else current.extractedText,
                            invoice = if (looksLikeInvoice) parsedInvoice else current.invoice,
                            kind = if (looksLikeInvoice) ScanKind.RECEIPT else current.kind,
                            folderName = if (looksLikeInvoice && current.folderName == "General") "Invoices & Bills" else current.folderName,
                            isRunningOcr = false
                        )
                    }
                    _events.tryEmit(
                        when {
                            text.isBlank() -> "No readable text detected on this page"
                            looksLikeInvoice -> "OCR & Invoice/GST fields extracted!"
                            else -> "Printed & handwritten text extracted"
                        }
                    )
                } else {
                    _draftScan.update { it?.copy(isRunningOcr = false) }
                }
            } catch (_: Exception) {
                _draftScan.update { it?.copy(isRunningOcr = false) }
            }
        }
    }

    fun runAiCleanupOnActiveDraft(tool: AiCleanupTool) {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val targetPageId = page.id
        if (draft.isRunningAiCleanup) return

        viewModelScope.launch {
            _draftScan.update { it?.copy(isRunningAiCleanup = true, aiCleanupMessage = "Running ${tool.label} with AI…") }
            try {
                val base = buildBaseProcessedBitmapForPage(page, ScanFilter.ORIGINAL)
                if (base == null) {
                    _draftScan.update { it?.copy(isRunningAiCleanup = false, aiCleanupMessage = "Unable to load page image.") }
                    return@launch
                }
                val result = AiCleanupStudio.runAiCleanup(base, tool)
                result.onSuccess { (cleanedBmp, recipe) ->
                    val newRawPath = withContext(Dispatchers.IO) {
                        val saved = ImageProcessor.saveBitmapToScans(appContext, cleanedBmp, prefix = "clean")
                        cleanedBmp.recycle()
                        saved
                    }
                    base.recycle()
                    _draftScan.update { cur ->
                        if (cur == null) return@update null
                        val idx = cur.pages.indexOfFirst { it.id == targetPageId }
                        if (idx !in cur.pages.indices) return@update cur.copy(isRunningAiCleanup = false)
                        val pages = cur.pages.toMutableList()
                        val oldPath = pages[idx].rawPath
                        pages[idx] = pages[idx].copy(
                            rawPath = newRawPath,
                            rotationDegrees = 0f,
                            cropQuad = DocumentQuad.fullFrame(),
                            autoCropEnabled = false,
                            aiPlan = null
                        )
                        viewModelScope.launch(Dispatchers.IO) { runCatching { File(oldPath).delete() } }
                        cur.copy(
                            pages = pages,
                            selectedFilter = ScanFilter.ORIGINAL,
                            isRunningAiCleanup = false,
                            aiCleanupMessage = recipe.summary,
                            aiEnhancementState = AiEnhancementUiState.Idle
                        )
                    }
                    renderActiveDraftPreview()
                    _events.tryEmit("${tool.label}: ${recipe.summary}")
                }.onFailure { err ->
                    base.recycle()
                    val msg = err.localizedMessage ?: "${tool.label} failed."
                    _draftScan.update { it?.copy(isRunningAiCleanup = false, aiCleanupMessage = msg) }
                    _events.tryEmit(msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "${tool.label} failed."
                _draftScan.update { it?.copy(isRunningAiCleanup = false, aiCleanupMessage = msg) }
                _events.tryEmit(msg)
            }
        }
    }

    fun runMultiLanguageOcrOnActiveDraft(language: OcrLanguage) {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        if (draft.isRunningOcr) return

        viewModelScope.launch {
            _draftScan.update { it?.copy(isRunningOcr = true) }
            try {
                val prepared = buildBaseProcessedBitmapForPage(page, ScanFilter.ORIGINAL)
                if (prepared == null) {
                    _draftScan.update { it?.copy(isRunningOcr = false) }
                    _events.tryEmit("Unable to read page image for OCR")
                    return@launch
                }
                val result = AiCleanupStudio.extractMultiLanguageOcr(prepared, language)
                prepared.recycle()
                result.onSuccess { text ->
                    val parsedInvoice = SmartDocumentProcessor.parseInvoiceMetadata(text)
                    val looksLikeInvoice = parsedInvoice.gstin.isNotBlank() ||
                        parsedInvoice.invoiceNumber.isNotBlank() ||
                        parsedInvoice.totalAmount.isNotBlank()
                    _draftScan.update { cur ->
                        cur?.copy(
                            extractedText = text,
                            invoice = if (looksLikeInvoice) parsedInvoice else cur.invoice,
                            kind = if (looksLikeInvoice) ScanKind.RECEIPT else cur.kind,
                            folderName = if (looksLikeInvoice && cur.folderName == "General") "Invoices & Bills" else cur.folderName,
                            isRunningOcr = false
                        )
                    }
                    _events.tryEmit("Extracted ${language.label} OCR text!")
                }.onFailure { err ->
                    _draftScan.update { it?.copy(isRunningOcr = false) }
                    _events.tryEmit(err.localizedMessage ?: "Multi-language OCR failed")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _draftScan.update { it?.copy(isRunningOcr = false) }
                _events.tryEmit(e.localizedMessage ?: "Multi-language OCR failed")
            }
        }
    }

    private suspend fun buildBaseProcessedBitmapForPage(page: DraftPage, filter: ScanFilter): Bitmap? =
        withContext(Dispatchers.Default) {
            val raw = ImageProcessor.decodeSampledBitmapFromFile(page.rawPath) ?: return@withContext null
            val rotated = ImageProcessor.rotateBitmap(raw, page.rotationDegrees)
            val cropped = if (page.autoCropEnabled && page.cropQuad != null && page.cropQuad.isConvex()) {
                DocumentBoundaryDetector.cropAndDewarp(rotated, page.cropQuad)
            } else {
                rotated
            }
            val aiPlan = page.aiPlan
            if (aiPlan != null) {
                ImageProcessor.applyAiEnhancementPlan(cropped, aiPlan)
            } else {
                ImageProcessor.applyOpticalFilter(cropped, filter)
            }
        }

    private suspend fun buildFinalBitmapForPage(page: DraftPage, filter: ScanFilter): Bitmap? =
        withContext(Dispatchers.Default) {
            val base = buildBaseProcessedBitmapForPage(page, filter) ?: return@withContext null
            if (page.annotations.hasAnyAnnotation()) {
                PageAnnotationEngine.bakeAnnotationsOntoBitmap(base, page.annotations)
            } else {
                base
            }
        }

    private fun renderActiveDraftPreview() {
        val draft = _draftScan.value ?: return
        val page = draft.activePage ?: return
        val filter = draft.selectedFilter
        viewModelScope.launch {
            val triple = withContext(Dispatchers.Default) {
                val raw = ImageProcessor.decodeSampledBitmapFromFile(page.rawPath)
                    ?: return@withContext Triple<Bitmap?, Bitmap?, Bitmap?>(null, null, null)
                val rotated = ImageProcessor.rotateBitmap(raw, page.rotationDegrees)
                val cropped = if (page.autoCropEnabled && page.cropQuad != null && page.cropQuad.isConvex()) {
                    DocumentBoundaryDetector.cropAndDewarp(rotated, page.cropQuad)
                } else {
                    rotated
                }
                val aiPlan = page.aiPlan
                val filtered = if (aiPlan != null) {
                    ImageProcessor.applyAiEnhancementPlan(cropped, aiPlan)
                } else {
                    ImageProcessor.applyOpticalFilter(cropped, filter)
                }
                val annotated = if (page.annotations.hasAnyAnnotation()) {
                    PageAnnotationEngine.bakeAnnotationsOntoBitmap(filtered, page.annotations)
                } else {
                    filtered
                }
                Triple(rotated, filtered, annotated)
            }
            _draftScan.update {
                it?.copy(
                    rawPreviewBitmap = triple.first,
                    unannotatedPreviewBitmap = triple.second,
                    previewBitmap = triple.third
                )
            }
        }
    }

    fun discardDraft() {
        val draft = _draftScan.value
        _draftScan.value = null
        if (draft != null) {
            viewModelScope.launch(Dispatchers.IO) {
                draft.pages.forEach { runCatching { File(it.rawPath).delete() } }
                draft.kycFrontPath?.let { runCatching { File(it).delete() } }
                draft.kycBackPath?.let { runCatching { File(it).delete() } }
            }
        }
    }

    fun commitDraft(
        openPdfSheetAfterSave: Boolean = false,
        saveAsJpgToGallery: Boolean = false,
        onSaved: (Long) -> Unit
    ) {
        val draft = _draftScan.value ?: return
        if (draft.pages.isEmpty() || draft.isSaving) return
        viewModelScope.launch {
            _draftScan.update { it?.copy(isSaving = true) }
            try {
                val finalPaths = withContext(Dispatchers.Default) {
                    draft.pages.mapNotNull { page ->
                        val processed = buildFinalBitmapForPage(page, draft.selectedFilter)
                            ?: return@mapNotNull null
                        val outPath = ImageProcessor.saveBitmapToScans(appContext, processed, prefix = "doc")
                        runCatching { File(page.rawPath).delete() }
                        outPath
                    }
                }
                draft.kycFrontPath?.let { runCatching { File(it).delete() } }
                draft.kycBackPath?.let { runCatching { File(it).delete() } }

                val usedCropMode = draft.pages.lastOrNull()?.cropMode ?: _preferredCropMode.value
                val newId = repository.saveNewScan(
                    title = draft.title,
                    kind = draft.kind,
                    pagePaths = finalPaths,
                    extractedText = draft.extractedText,
                    appliedFilter = draft.selectedFilter,
                    folderName = draft.folderName,
                    tags = draft.tags,
                    invoice = draft.invoice,
                    isLocked = draft.isLocked
                )
                val savedTitle = draft.title.ifBlank { "Scanned Document" }
                val savedText = draft.extractedText

                var jpgSavedCount = 0
                if (saveAsJpgToGallery || _autoSaveJpgEnabled.value) {
                    val jpgRes = PdfExporter.saveImagePathsAsJpgToGallery(
                        context = appContext,
                        imagePaths = finalPaths,
                        title = savedTitle
                    )
                    jpgSavedCount = jpgRes.getOrDefault(0)
                }

                _draftScan.value = null
                refreshStorageUsage()

                syncScanToCloudIfSignedIn(
                    localScanId = newId,
                    title = savedTitle,
                    kind = draft.kind,
                    pageCount = finalPaths.size,
                    extractedText = if (draft.isLocked) "" else savedText,
                    qrRawValue = "",
                    qrFormat = "",
                    qrType = QrContentType.TEXT,
                    appliedFilter = draft.selectedFilter,
                    cropMode = usedCropMode,
                    pinned = false
                )

                val statusMsg = when {
                    jpgSavedCount > 0 ->
                        "Saved $jpgSavedCount HD ${if (jpgSavedCount == 1) "JPG" else "JPGs"} to Pictures/PDF Scaner & Library"
                    isGuest ->
                        "Saved ${finalPaths.size} ${if (finalPaths.size == 1) "page" else "pages"} locally (Guest)"
                    else ->
                        "Saved ${finalPaths.size} ${if (finalPaths.size == 1) "page" else "pages"} & synced to cloud"
                }
                _events.tryEmit(statusMsg)
                if (openPdfSheetAfterSave) {
                    _activePdfExport.value = PdfExportRequest(
                        title = savedTitle,
                        imagePaths = finalPaths,
                        fallbackText = savedText
                    )
                }
                onSaved(newId)
            } catch (_: Exception) {
                _draftScan.update { it?.copy(isSaving = false) }
                _events.tryEmit("Failed to save document")
            }
        }
    }

    // --- Saved Scan Operations ---

    fun saveGeneratedQrToLibrary(title: String, payload: String, qrBitmap: Bitmap) {
        viewModelScope.launch {
            val savedPath = ImageProcessor.saveBitmapToScans(appContext, qrBitmap, prefix = "qr")
            val finalTitle = title.ifBlank { "Generated QR" }
            val newId = repository.saveNewScan(
                title = finalTitle,
                kind = ScanKind.QR_CODE,
                pagePaths = listOf(savedPath),
                qrRawValue = payload,
                qrFormat = "QR Code (Created)"
            )
            refreshStorageUsage()
            syncScanToCloudIfSignedIn(
                localScanId = newId,
                title = finalTitle,
                kind = ScanKind.QR_CODE,
                pageCount = 1,
                extractedText = "",
                qrRawValue = payload,
                qrFormat = "QR Code (Created)",
                qrType = QrContentType.TEXT,
                appliedFilter = ScanFilter.ORIGINAL,
                cropMode = _preferredCropMode.value,
                pinned = false
            )
            _events.tryEmit(if (isGuest) "QR code saved locally" else "QR code saved & synced")
        }
    }

    fun renameScan(item: ScanItem, newTitle: String) {
        if (newTitle.isBlank()) return
        viewModelScope.launch {
            val updated = item.copy(title = newTitle.trim())
            repository.updateScan(updated)
            syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
            _events.tryEmit("Renamed to ${newTitle.trim()}")
        }
    }

    fun moveScanToFolder(item: ScanItem, folderName: String) {
        viewModelScope.launch {
            val updated = item.copy(folderName = folderName)
            repository.updateScan(updated)
            _events.tryEmit("Moved to $folderName")
        }
    }

    fun updateSavedScanTags(item: ScanItem, tags: List<String>) {
        viewModelScope.launch {
            val clean = tags.map { it.trim().take(24) }.filter { it.isNotEmpty() }.distinct()
            val updated = item.copy(tags = clean)
            repository.updateScan(updated)
            _events.tryEmit("Tags updated")
        }
    }

    fun reorderSavedScanPage(item: ScanItem, fromIndex: Int, toIndex: Int) {
        if (fromIndex !in item.pagePaths.indices || toIndex !in item.pagePaths.indices || fromIndex == toIndex) return
        viewModelScope.launch {
            val reordered = item.pagePaths.toMutableList()
            val moved = reordered.removeAt(fromIndex)
            reordered.add(toIndex, moved)
            val updated = item.copy(pagePaths = reordered)
            repository.updateScan(updated)
            syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
            _events.tryEmit("Moved page ${fromIndex + 1} → ${toIndex + 1}")
        }
    }

    fun saveIdPhotoToLibrary(bitmap: Bitmap, title: String) {
        viewModelScope.launch {
            val savedPath = ImageProcessor.saveBitmapToScans(appContext, bitmap, prefix = "id_photo")
            val newId = repository.saveNewScan(
                title = title.ifBlank { "Passport ID Photo" },
                kind = ScanKind.DOCUMENT,
                pagePaths = listOf(savedPath),
                appliedFilter = ScanFilter.ORIGINAL,
                folderName = "KYC & IDs",
                tags = listOf("ID Photo", "Passport")
            )
            refreshStorageUsage()
            syncScanToCloudIfSignedIn(
                localScanId = newId,
                title = title.ifBlank { "Passport ID Photo" },
                kind = ScanKind.DOCUMENT,
                pageCount = 1,
                extractedText = "",
                qrRawValue = "",
                qrFormat = "",
                qrType = QrContentType.TEXT,
                appliedFilter = ScanFilter.ORIGINAL,
                cropMode = _preferredCropMode.value,
                pinned = false
            )
            _events.tryEmit("ID Photo saved to KYC & IDs library")
        }
    }

    fun saveBitmapAsJpgToGallery(bitmap: Bitmap, title: String) {
        viewModelScope.launch {
            val result = PdfExporter.saveBitmapAsJpgToGallery(appContext, bitmap, title)
            result.onSuccess {
                _events.tryEmit("Saved HD JPG to Pictures/PDF Scaner")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save JPG")
            }
        }
    }

    fun toggleScanLock(item: ScanItem) {
        viewModelScope.launch {
            val nextLocked = !item.isLocked
            val updated = item.copy(isLocked = nextLocked)
            repository.updateScan(updated)
            _events.tryEmit(if (nextLocked) "Encrypted & locked in Vault" else "Removed from locked Vault")
        }
    }

    fun updateSavedScanInvoice(item: ScanItem, invoice: InvoiceMetadata) {
        viewModelScope.launch {
            val updated = item.copy(invoice = invoice, kind = ScanKind.RECEIPT)
            repository.updateScan(updated)
            _events.tryEmit("Invoice details updated")
        }
    }

    fun runOcrOnSavedScan(item: ScanItem, pageIndex: Int = 0) {
        val path = item.pagePaths.getOrNull(pageIndex) ?: return
        viewModelScope.launch {
            val bitmap = ImageProcessor.decodeSampledBitmapFromFile(path) ?: return@launch
            val text = MlKitHelper.recognizeTextFromBitmap(bitmap)
            if (text.isNotBlank()) {
                val merged = if (item.extractedText.isBlank()) text else "${item.extractedText}\n\n$text"
                val parsedInvoice = SmartDocumentProcessor.parseInvoiceMetadata(merged)
                val updated = item.copy(
                    extractedText = merged,
                    invoice = if (parsedInvoice.hasAnyField() && !item.invoice.hasAnyField()) parsedInvoice else item.invoice
                )
                repository.updateScan(updated)
                syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
                _events.tryEmit("OCR text extracted")
            } else {
                _events.tryEmit("No text found on this page")
            }
        }
    }

    fun clearSavedPageAiState() {
        _savedPageAiState.value = AiEnhancementUiState.Idle
    }

    fun runAiAutoEnhanceOnSavedScan(item: ScanItem, pageIndex: Int) {
        val path = item.pagePaths.getOrNull(pageIndex) ?: return
        if (_savedPageAiState.value is AiEnhancementUiState.Analyzing) return
        viewModelScope.launch {
            _savedPageAiState.value = AiEnhancementUiState.Analyzing
            try {
                val bmp = ImageProcessor.decodeSampledBitmapFromFile(path)
                if (bmp == null) {
                    _savedPageAiState.value = AiEnhancementUiState.Error("Unable to open scanned page.")
                    return@launch
                }
                val result = AiDocumentEnhancer.analyzeDocumentForEnhancement(bmp)
                result.onSuccess { plan ->
                    val enhancedPath = withContext(Dispatchers.Default) {
                        val enhancedBmp = ImageProcessor.applyAiEnhancementPlan(bmp, plan)
                        val saved = ImageProcessor.saveBitmapToScans(appContext, enhancedBmp, prefix = "ai_doc")
                        enhancedBmp.recycle()
                        saved
                    }
                    bmp.recycle()
                    val updatedPaths = item.pagePaths.toMutableList()
                    if (pageIndex in updatedPaths.indices) {
                        val oldPath = updatedPaths[pageIndex]
                        updatedPaths[pageIndex] = enhancedPath
                        withContext(Dispatchers.IO) { runCatching { File(oldPath).delete() } }
                    }
                    val updated = item.copy(
                        pagePaths = updatedPaths,
                        appliedFilter = plan.recommendedFilter
                    )
                    repository.updateScan(updated)
                    syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
                    refreshStorageUsage()
                    _savedPageAiState.value = AiEnhancementUiState.Applied(plan)
                    _events.tryEmit("AI Enhanced Page ${pageIndex + 1} (${plan.qualityScoreBefore} → ${plan.qualityScoreAfter})")
                }.onFailure { err ->
                    bmp.recycle()
                    val msg = err.localizedMessage ?: "AI auto enhancement failed."
                    _savedPageAiState.value = AiEnhancementUiState.Error(msg)
                    _events.tryEmit(msg)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val msg = e.localizedMessage ?: "AI auto enhancement failed."
                _savedPageAiState.value = AiEnhancementUiState.Error(msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun runAiCleanupOnSavedScan(item: ScanItem, pageIndex: Int, tool: AiCleanupTool) {
        val path = item.pagePaths.getOrNull(pageIndex) ?: return
        if (_savedPageCleanupLoading.value) return
        viewModelScope.launch {
            _savedPageCleanupLoading.value = true
            try {
                val bmp = ImageProcessor.decodeSampledBitmapFromFile(path)
                if (bmp == null) {
                    _events.tryEmit("Unable to read scanned page")
                    return@launch
                }
                val result = AiCleanupStudio.runAiCleanup(bmp, tool)
                result.onSuccess { (cleanedBmp, recipe) ->
                    val newPath = withContext(Dispatchers.IO) {
                        val saved = ImageProcessor.saveBitmapToScans(appContext, cleanedBmp, prefix = "clean_doc")
                        cleanedBmp.recycle()
                        saved
                    }
                    bmp.recycle()
                    val updatedPaths = item.pagePaths.toMutableList()
                    if (pageIndex in updatedPaths.indices) {
                        val oldPath = updatedPaths[pageIndex]
                        updatedPaths[pageIndex] = newPath
                        withContext(Dispatchers.IO) { runCatching { File(oldPath).delete() } }
                    }
                    val updated = item.copy(pagePaths = updatedPaths)
                    repository.updateScan(updated)
                    syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
                    refreshStorageUsage()
                    _events.tryEmit("${tool.label}: ${recipe.summary}")
                }.onFailure { err ->
                    bmp.recycle()
                    _events.tryEmit(err.localizedMessage ?: "${tool.label} failed")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "${tool.label} failed")
            } finally {
                _savedPageCleanupLoading.value = false
            }
        }
    }

    fun runMultiLanguageOcrOnSavedScan(item: ScanItem, pageIndex: Int, language: OcrLanguage) {
        val path = item.pagePaths.getOrNull(pageIndex) ?: return
        if (_savedPageOcrLoading.value) return
        viewModelScope.launch {
            _savedPageOcrLoading.value = true
            try {
                val bmp = ImageProcessor.decodeSampledBitmapFromFile(path)
                if (bmp == null) {
                    _events.tryEmit("Unable to open scanned page")
                    return@launch
                }
                val result = AiCleanupStudio.extractMultiLanguageOcr(bmp, language)
                bmp.recycle()
                result.onSuccess { text ->
                    val merged = if (item.extractedText.isBlank()) text else "${item.extractedText}\n\n$text"
                    val parsedInvoice = SmartDocumentProcessor.parseInvoiceMetadata(merged)
                    val updated = item.copy(
                        extractedText = merged,
                        invoice = if (parsedInvoice.hasAnyField() && !item.invoice.hasAnyField()) parsedInvoice else item.invoice
                    )
                    repository.updateScan(updated)
                    syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
                    _events.tryEmit("${language.label} OCR extracted!")
                }.onFailure { err ->
                    _events.tryEmit(err.localizedMessage ?: "Multi-language OCR failed")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Multi-language OCR failed")
            } finally {
                _savedPageOcrLoading.value = false
            }
        }
    }

    fun saveScanPagesAsJpgToGallery(item: ScanItem, pageIndex: Int? = null) {
        val targetPaths = if (pageIndex != null) {
            listOfNotNull(item.pagePaths.getOrNull(pageIndex))
        } else {
            item.pagePaths
        }
        if (targetPaths.isEmpty()) {
            _events.tryEmit("No scanned pages available to save as JPG")
            return
        }
        viewModelScope.launch {
            val baseTitle = if (pageIndex != null && item.pagePaths.size > 1) {
                "${item.title}_Page${pageIndex + 1}"
            } else {
                item.title
            }
            val result = PdfExporter.saveImagePathsAsJpgToGallery(
                context = appContext,
                imagePaths = targetPaths,
                title = baseTitle
            )
            result.onSuccess { count ->
                _events.tryEmit(
                    "Saved $count HD ${if (count == 1) "JPG" else "JPGs"} to Pictures/PDF Scaner"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to save JPG")
            }
        }
    }

    fun deletePageFromScan(item: ScanItem, pageIndex: Int) {
        if (pageIndex !in item.pagePaths.indices) return
        viewModelScope.launch {
            val pathToRemove = item.pagePaths[pageIndex]
            withContext(Dispatchers.IO) { runCatching { File(pathToRemove).delete() } }
            val updatedPaths = item.pagePaths.toMutableList().apply { removeAt(pageIndex) }
            if (updatedPaths.isEmpty() && item.extractedText.isBlank() && item.qrRawValue.isBlank()) {
                repository.deleteScan(item)
                if (!isGuest) cloudSyncRepository?.deleteCloudScan(currentUserId, item.id)
            } else {
                val updated = item.copy(pagePaths = updatedPaths)
                repository.updateScan(updated)
                syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
            }
            refreshStorageUsage()
            _events.tryEmit("Page removed")
        }
    }

    fun togglePin(item: ScanItem) {
        viewModelScope.launch {
            val updated = item.copy(isPinned = !item.isPinned)
            repository.updateScan(updated)
            syncItemToCloudIfSignedIn(updated, _preferredCropMode.value)
        }
    }

    fun deleteScan(item: ScanItem) {
        viewModelScope.launch {
            repository.deleteScan(item)
            if (!isGuest) cloudSyncRepository?.deleteCloudScan(currentUserId, item.id)
            refreshStorageUsage()
            _events.tryEmit("Deleted \"${item.title}\"")
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllScans()
            if (!isGuest) cloudSyncRepository?.clearUserCloudScans(currentUserId)
            refreshStorageUsage()
            _events.tryEmit(if (isGuest) "Cleared local scan history" else "Cleared local and cloud scan history")
        }
    }

    fun shareImagePath(path: String, title: String) {
        val file = File(path)
        if (!file.exists()) {
            _events.tryEmit("Image file unavailable")
            return
        }
        PdfExporter.shareFile(appContext, file, "image/jpeg", "Share $title")
    }

    fun shareBitmapPng(bitmap: Bitmap, fileName: String) {
        viewModelScope.launch {
            val file = PdfExporter.saveBitmapForShare(appContext, bitmap, fileName)
            if (file != null) {
                PdfExporter.shareFile(appContext, file, "image/png", "Share QR Code")
            }
        }
    }

    // --- Multi-Format Exports (Word, JPG, JPEG, PNG, TXT, CSV) ---

    fun exportSavedScanToWord(item: ScanItem) {
        viewModelScope.launch {
            _events.tryEmit("Converting \"${item.title}\" to Word (.docx)…")
            val result = DocumentConverter.convertScanToWord(
                context = appContext,
                title = item.title,
                imagePaths = item.pagePaths,
                existingExtractedText = item.extractedText
            )
            result.onSuccess { docxFile ->
                PdfExporter.shareFile(
                    context = appContext,
                    file = docxFile,
                    mimeType = ConversionTool.PDF_TO_WORD.outputMimeType,
                    chooserTitle = "Share Word Document (.docx)"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to export Word document")
            }
        }
    }

    fun exportSavedScanToExcel(item: ScanItem) {
        viewModelScope.launch {
            _events.tryEmit("Converting \"${item.title}\" to Excel (.xlsx)…")
            val result = OfficeFormatExporters.convertScanToExcel(
                context = appContext,
                title = item.title,
                imagePaths = item.pagePaths,
                existingText = item.extractedText
            )
            result.onSuccess { xlsxFile ->
                PdfExporter.shareFile(
                    context = appContext,
                    file = xlsxFile,
                    mimeType = OfficeFormatExporters.MIME_XLSX,
                    chooserTitle = "Share Excel Workbook (.xlsx)"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to export Excel workbook")
            }
        }
    }

    fun exportSavedScanToPowerPoint(item: ScanItem) {
        viewModelScope.launch {
            _events.tryEmit("Building PowerPoint (.pptx) for \"${item.title}\"…")
            val result = OfficeFormatExporters.convertScanToPowerPoint(
                context = appContext,
                title = item.title,
                imagePaths = item.pagePaths
            )
            result.onSuccess { pptxFile ->
                PdfExporter.shareFile(
                    context = appContext,
                    file = pptxFile,
                    mimeType = OfficeFormatExporters.MIME_PPTX,
                    chooserTitle = "Share PowerPoint Presentation (.pptx)"
                )
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to export PowerPoint presentation")
            }
        }
    }

    fun exportSavedScanPageAsImage(item: ScanItem, pageIndex: Int, extension: String) {
        val path = item.pagePaths.getOrNull(pageIndex) ?: return
        viewModelScope.launch {
            val result = DocumentConverter.exportScanPageAsImage(
                context = appContext,
                sourcePath = path,
                title = "${item.title}_p${pageIndex + 1}",
                extension = extension
            )
            result.onSuccess { imageFile ->
                PdfExporter.shareFile(appContext, imageFile, "image/jpeg", "Share HD .${extension.uppercase()}")
            }.onFailure { err ->
                _events.tryEmit(err.localizedMessage ?: "Failed to export image")
            }
        }
    }

    fun exportSavedScanPageAsPng(item: ScanItem, pageIndex: Int) {
        val path = item.pagePaths.getOrNull(pageIndex) ?: return
        viewModelScope.launch {
            val pngFile = PdfExporter.exportScanPageAsPng(appContext, path, "${item.title}_p${pageIndex + 1}")
            if (pngFile != null) {
                PdfExporter.shareFile(appContext, pngFile, "image/png", "Share Lossless PNG")
            } else {
                _events.tryEmit("Unable to export PNG")
            }
        }
    }

    fun exportSavedScanAsTxt(item: ScanItem) {
        val content = buildString {
            appendLine(item.title)
            if (item.invoice.hasAnyField()) {
                appendLine("---")
                if (item.invoice.vendorName.isNotBlank()) appendLine("Vendor: ${item.invoice.vendorName}")
                if (item.invoice.invoiceNumber.isNotBlank()) appendLine("Invoice #: ${item.invoice.invoiceNumber}")
                if (item.invoice.invoiceDate.isNotBlank()) appendLine("Date: ${item.invoice.invoiceDate}")
                if (item.invoice.gstin.isNotBlank()) appendLine("GSTIN: ${item.invoice.gstin}")
                if (item.invoice.totalAmount.isNotBlank()) appendLine("Total: ${item.invoice.totalAmount}")
                appendLine("---")
            }
            if (item.extractedText.isNotBlank()) appendLine(item.extractedText)
            if (item.qrRawValue.isNotBlank()) appendLine("Code: ${item.qrRawValue}")
        }.trim()

        if (content.isBlank()) {
            _events.tryEmit("Run Extract Text first to export TXT")
            return
        }
        viewModelScope.launch {
            val txtFile = PdfExporter.exportTextAsTxt(appContext, item.title, content)
            if (txtFile != null) {
                PdfExporter.shareFile(appContext, txtFile, "text/plain", "Share Text File (.txt)")
            } else {
                _events.tryEmit("Unable to export TXT")
            }
        }
    }

    fun exportInvoicesCsv(specificItems: List<ScanItem>? = null) {
        val targets = specificItems ?: allScans.value.filter { it.kind == ScanKind.RECEIPT || it.invoice.hasAnyField() }
        if (targets.isEmpty()) {
            _events.tryEmit("No invoices or receipts found to export")
            return
        }
        viewModelScope.launch {
            val csv = SmartDocumentProcessor.exportInvoicesToCsv(appContext, targets)
            PdfExporter.shareFile(appContext, csv, "text/csv", "Share Invoices CSV (WhatsApp / Email / Drive)")
        }
    }

    fun exportBarcodesCsv() {
        val targets = allScans.value.filter { it.kind == ScanKind.QR_CODE && it.qrRawValue.isNotBlank() }
        if (targets.isEmpty()) {
            _events.tryEmit("No scanned barcodes found to export")
            return
        }
        viewModelScope.launch {
            val csv = SmartDocumentProcessor.exportBarcodesToCsv(appContext, targets)
            PdfExporter.shareFile(appContext, csv, "text/csv", "Share Barcodes & Stock CSV")
        }
    }

    // --- Document Format Conversion & PDF Toolkit Engine ---

    fun clearConversionState() {
        _converterState.value = ConverterUiState.Idle
    }

    fun convertPdfToWord(pdfUri: Uri) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(ConversionTool.PDF_TO_WORD, "Opening PDF…")
            val result = DocumentConverter.convertPdfToWord(appContext, pdfUri) { status ->
                _converterState.value = ConverterUiState.Converting(ConversionTool.PDF_TO_WORD, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit("PDF converted to Word (.docx)")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to convert PDF to Word"
                _converterState.value = ConverterUiState.Error(ConversionTool.PDF_TO_WORD, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun convertWordToPdf(wordUri: Uri) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(ConversionTool.WORD_TO_PDF, "Reading Word file…")
            val result = DocumentConverter.convertWordToPdf(appContext, wordUri) { status ->
                _converterState.value = ConverterUiState.Converting(ConversionTool.WORD_TO_PDF, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit("Word document converted to HD PDF")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to convert Word to PDF"
                _converterState.value = ConverterUiState.Error(ConversionTool.WORD_TO_PDF, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun convertPdfToExcel(pdfUri: Uri) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(ConversionTool.PDF_TO_EXCEL, "Opening PDF…")
            val result = OfficeFormatExporters.convertPdfToExcel(appContext, pdfUri) { status ->
                _converterState.value = ConverterUiState.Converting(ConversionTool.PDF_TO_EXCEL, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit("PDF converted to Excel (.xlsx)")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to convert PDF to Excel"
                _converterState.value = ConverterUiState.Error(ConversionTool.PDF_TO_EXCEL, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun convertPdfToPowerPoint(pdfUri: Uri) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(ConversionTool.PDF_TO_PPT, "Opening PDF…")
            val result = OfficeFormatExporters.convertPdfToPowerPoint(appContext, pdfUri) { status ->
                _converterState.value = ConverterUiState.Converting(ConversionTool.PDF_TO_PPT, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit("PDF converted to PowerPoint (.pptx)")
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to convert PDF to PowerPoint"
                _converterState.value = ConverterUiState.Error(ConversionTool.PDF_TO_PPT, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun convertPdfToImages(pdfUri: Uri, tool: ConversionTool) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(tool, "Opening PDF…")
            val result = DocumentConverter.convertPdfToImages(appContext, pdfUri, tool) { status ->
                _converterState.value = ConverterUiState.Converting(tool, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit(conv.summary)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to convert PDF to images"
                _converterState.value = ConverterUiState.Error(tool, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun convertImagesToPdf(
        imageUris: List<Uri>,
        tool: ConversionTool,
        pageSize: PdfPageSize = PdfPageSize.A4
    ) {
        if (imageUris.isEmpty()) return
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(tool, "Preparing HD images…")
            val result = DocumentConverter.convertImagesToPdf(appContext, imageUris, tool, pageSize) { status ->
                _converterState.value = ConverterUiState.Converting(tool, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit(conv.summary)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to convert images to PDF"
                _converterState.value = ConverterUiState.Error(tool, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun compressPdf(pdfUri: Uri, quality: PdfQuality = PdfQuality.PORTAL_SMALL) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(ConversionTool.COMPRESS_PDF, "Analyzing PDF…")
            val result = DocumentConverter.compressPdf(appContext, pdfUri, quality) { status ->
                _converterState.value = ConverterUiState.Converting(ConversionTool.COMPRESS_PDF, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit(conv.summary)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to compress PDF"
                _converterState.value = ConverterUiState.Error(ConversionTool.COMPRESS_PDF, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun mergePdfs(pdfUris: List<Uri>) {
        if (pdfUris.size < 2) {
            _events.tryEmit("Select at least 2 PDF files to merge")
            return
        }
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(ConversionTool.MERGE_PDF, "Reading ${pdfUris.size} PDFs…")
            val result = DocumentConverter.mergePdfs(appContext, pdfUris) { status ->
                _converterState.value = ConverterUiState.Converting(ConversionTool.MERGE_PDF, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit(conv.summary)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to merge PDFs"
                _converterState.value = ConverterUiState.Error(ConversionTool.MERGE_PDF, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun splitPdf(pdfUri: Uri, pageRangeSpec: String) {
        viewModelScope.launch {
            _converterState.value = ConverterUiState.Converting(ConversionTool.SPLIT_PDF, "Extracting pages…")
            val result = DocumentConverter.splitPdf(appContext, pdfUri, pageRangeSpec) { status ->
                _converterState.value = ConverterUiState.Converting(ConversionTool.SPLIT_PDF, status)
            }
            result.onSuccess { conv ->
                _converterState.value = ConverterUiState.Success(conv)
                _events.tryEmit(conv.summary)
            }.onFailure { err ->
                val msg = err.localizedMessage ?: "Failed to split PDF"
                _converterState.value = ConverterUiState.Error(ConversionTool.SPLIT_PDF, msg)
                _events.tryEmit(msg)
            }
        }
    }

    fun shareConversionResult(result: ConversionResult, shareZip: Boolean = false) {
        if (shareZip && result.zipArchive != null) {
            PdfExporter.shareFile(appContext, result.zipArchive, "application/zip", "Share ${result.title} ZIP")
            return
        }
        DocumentConverter.shareConvertedFiles(appContext, result.outputFiles, result.mimeType, "Share ${result.tool.title}")
    }

    fun saveConvertedFileToUri(sourceFile: File, destinationUri: Uri, label: String = "File") {
        viewModelScope.launch {
            val ok = PdfExporter.copyFileToUri(appContext, sourceFile, destinationUri)
            _events.tryEmit(if (ok) "$label saved to storage" else "Failed to save $label")
        }
    }

    fun importConvertedImagesToLibrary(result: ConversionResult) {
        if (result.outputFiles.isEmpty() || result.mimeType != "image/jpeg") return
        viewModelScope.launch {
            val savedPaths = withContext(Dispatchers.IO) {
                result.outputFiles.mapNotNull { file ->
                    val bmp = ImageProcessor.decodeSampledBitmapFromFile(file.absolutePath) ?: return@mapNotNull null
                    try {
                        ImageProcessor.saveBitmapToScans(appContext, bmp, prefix = "pdfpg")
                    } finally {
                        bmp.recycle()
                    }
                }
            }
            if (savedPaths.isEmpty()) {
                _events.tryEmit("Unable to import converted pages")
                return@launch
            }
            val newId = repository.saveNewScan(
                title = result.title.replace('_', ' '),
                kind = ScanKind.DOCUMENT,
                pagePaths = savedPaths,
                appliedFilter = ScanFilter.ORIGINAL
            )
            refreshStorageUsage()
            syncScanToCloudIfSignedIn(
                localScanId = newId,
                title = result.title.replace('_', ' '),
                kind = ScanKind.DOCUMENT,
                pageCount = savedPaths.size,
                extractedText = "",
                qrRawValue = "",
                qrFormat = "",
                qrType = QrContentType.TEXT,
                appliedFilter = ScanFilter.ORIGINAL,
                cropMode = _preferredCropMode.value,
                pinned = false
            )
            _events.tryEmit("Saved ${savedPaths.size} HD pages to Library")
        }
    }

    private suspend fun syncScanToCloudIfSignedIn(
        localScanId: Long,
        title: String,
        kind: ScanKind,
        pageCount: Int,
        extractedText: String,
        qrRawValue: String,
        qrFormat: String,
        qrType: QrContentType,
        appliedFilter: ScanFilter,
        cropMode: CropMode,
        pinned: Boolean
    ) {
        if (isGuest || cloudSyncRepository == null) return
        cloudSyncRepository.upsertCloudScan(
            userId = currentUserId,
            localScanId = localScanId,
            title = title,
            kind = kind,
            pageCount = pageCount,
            extractedText = extractedText,
            qrRawValue = qrRawValue,
            qrFormat = qrFormat,
            qrType = qrType,
            appliedFilter = appliedFilter,
            cropMode = cropMode,
            pinned = pinned
        )
    }

    private suspend fun syncItemToCloudIfSignedIn(item: ScanItem, cropMode: CropMode) {
        if (isGuest || cloudSyncRepository == null) return
        val safeItem = if (item.isLocked) item.copy(extractedText = "") else item
        cloudSyncRepository.upsertCloudScanFromItem(currentUserId, safeItem, cropMode)
    }
}

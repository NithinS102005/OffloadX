package com.example.offload

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import android.content.Context
import android.os.BatteryManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.fragment.app.activityViewModels
import androidx.lifecycle.lifecycleScope
import com.google.android.material.card.MaterialCardView
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext


class UploadFragment : Fragment() {

    private lateinit var logRepo: OffloadLogRepository

    private val viewModel: SharedViewModel by activityViewModels()

    private var selectedMode: String = "COMPOSITE"
    private var selectedUri: Uri? = null
    private var uploadJob: Job? = null
    private var actualFileSizeMB: Double = 0.0
    private var lastLocalBenchmarkMs: Long = 0L

    // Processing modes per file type (chosen by dialogs)
    private var selectedImageMode: String = "UPSCALE_3X"
    private var selectedPdfMode: String = "ANALYZE"
    private var selectedTextMode: String = "WORD_COUNT"
    private var selectedVideoMode: String = "FACE_DETECTION"

    // Routing: true = Auto (decision engine), false = Manual
    private var isAutoRouting: Boolean = true

    // View references (using findViewById instead of ViewBinding to avoid stale binding class crashes)

    private var etHubIp: TextInputEditText? = null
    private var etTaskTitle: TextInputEditText? = null
    private var tvFileStatus: TextView? = null
    private var btnRoutingAuto: Button? = null
    private var btnRoutingManual: Button? = null
    private var tvAutoRouteInfo: TextView? = null
    private var layoutManualOptions: LinearLayout? = null
    private var cbLocal: CheckBox? = null
    private var cbCloud: CheckBox? = null
    private var tvManualRouteInfo: TextView? = null
    private var btnModeComposite: Button? = null
    private var btnModeComplex: Button? = null
    private var btnSearchFile: MaterialCardView? = null
    private var btnFinalUpload: Button? = null

    // File picker launcher
    private val filePickerLauncher = registerForActivityResult(
    ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
    if (uri != null) {
    selectedUri = uri
    analyzeFile(uri)
    // Enable the upload button now that a file is selected
    btnFinalUpload?.isEnabled = true
    btnFinalUpload?.alpha = 1.0f
    }
    }

    private val pairHub = registerForActivityResult(com.journeyapps.barcodescanner.ScanContract()) { result ->
        val contents = result.contents ?: return@registerForActivityResult
        val ctx = context ?: return@registerForActivityResult
        val address = saveHubPairing(ctx, contents)
        if (address != null) {
            etHubIp?.setText(address)
            refreshHubStatus()
            Toast.makeText(ctx, "Laptop saved", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(ctx, "Scan the QR code shown by OffloadX Hub", Toast.LENGTH_LONG).show()
        }
    }

    private fun refreshHubStatus() {
        val status = view?.findViewById<TextView>(R.id.tvHubStatus) ?: return
        val address = etHubIp?.text?.toString().orEmpty()
        val ctx = requireContext().applicationContext
        if (address.isBlank()) {
            status.text = "Pair with your laptop to process files"
            return
        }
        status.text = "Checking laptop…"
        viewLifecycleOwner.lifecycleScope.launch {
            val reachable = withContext(Dispatchers.IO) {
                runCatching {
                    val request = java.net.URL("${normalizeHubAddress(address)}/api/health/")
                        .openConnection() as java.net.HttpURLConnection
                    try {
                        authorizeHubConnection(ctx, request)
                        request.connectTimeout = 4000
                        request.readTimeout = 4000
                        request.responseCode == 200
                    } finally {
                        request.disconnect()
                    }
                }.getOrDefault(false)
            }
            if (etHubIp?.text?.toString() == address) {
                status.text = if (reachable) "Laptop connected" else "Laptop offline · check OffloadX Hub and Tailscale"
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val prefs = requireContext().getSharedPreferences("OffloadXPrefs", Context.MODE_PRIVATE)
        etHubIp?.setText(prefs.getString("hub_ip", ""))
        refreshHubStatus()
    }

    override fun onCreateView(
    inflater: LayoutInflater,
    container: ViewGroup?,
    savedInstanceState: Bundle?
    ): View? {
    return inflater.inflate(R.layout.fragment_upload, container, false)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
    super.onViewCreated(view, savedInstanceState)

    logRepo = OffloadLogRepository(requireContext())

    // Find all views manually — avoids any generated binding class issues

    etHubIp = view.findViewById(R.id.etHubIp)
    etTaskTitle = view.findViewById(R.id.etTaskTitle)
    tvFileStatus = view.findViewById(R.id.tvFileStatus)
    btnRoutingAuto = view.findViewById(R.id.btnRoutingAuto)
    btnRoutingManual = view.findViewById(R.id.btnRoutingManual)
    tvAutoRouteInfo = view.findViewById(R.id.tvAutoRouteInfo)
    layoutManualOptions = view.findViewById(R.id.layoutManualOptions)
    cbLocal = view.findViewById(R.id.cbLocal)
    cbCloud = view.findViewById(R.id.cbCloud)
    tvManualRouteInfo = view.findViewById(R.id.tvManualRouteInfo)
    btnModeComposite = view.findViewById(R.id.btnModeComposite)
    btnModeComplex = view.findViewById(R.id.btnModeComplex)
    btnSearchFile = view.findViewById(R.id.btnSearchFile)
    btnFinalUpload = view.findViewById(R.id.btnFinalUpload)

    // Disable upload button initially — requires a file to be selected first
    btnFinalUpload?.isEnabled = false
    btnFinalUpload?.alpha = 0.4f

    val prefs = requireActivity().getSharedPreferences("OffloadXPrefs", Context.MODE_PRIVATE)
    etHubIp?.setText(prefs.getString("hub_ip", ""))
    refreshHubStatus()
    view.findViewById<Button>(R.id.btnPairHub).setOnClickListener {
        pairHub.launch(com.journeyapps.barcodescanner.ScanOptions().apply {
            setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE)
            setPrompt("Scan the QR code on your laptop")
            setBeepEnabled(false)
        })
    }



    // --- DIRECT REDIRECTION: Listen for shared files from outside the app ---
    viewModel.sharedUri.observe(viewLifecycleOwner) { uri ->
    if (uri != null) {
    selectedMode = "DIRECT REDIRECTION"
    selectedUri = uri
    tvFileStatus?.text = "Mode: Direct Redirection (Shared File)"
    analyzeFile(uri)
    btnFinalUpload?.isEnabled = true
    btnFinalUpload?.alpha = 1.0f
    viewModel.setSharedUri(null)
    }
    }

    // ── Routing Strategy Toggle ────────────────────────────────────────────
    btnRoutingAuto?.setOnClickListener {
    isAutoRouting = true
    setRoutingUI(auto = true)
    }

    btnRoutingManual?.setOnClickListener {
    isAutoRouting = false
    setRoutingUI(auto = false)
    }

    // Manual sub-option: mutual exclusion between Local and Hub/Cloud
    cbLocal?.setOnCheckedChangeListener { _, isChecked ->
    if (isChecked) {
    cbCloud?.isChecked = false
    tvManualRouteInfo?.text = "Local: Process entirely on-device."
    }
    }

    cbCloud?.setOnCheckedChangeListener { _, isChecked ->
    if (isChecked) {
    cbLocal?.isChecked = false
    tvManualRouteInfo?.text = "Hub/Cloud: Send to edge node or cloud server."
    }
    }

    // ── Execution Mode Buttons ─────────────────────────────────────────────
    btnModeComposite?.setOnClickListener {
    selectedMode = "COMPOSITE"
    tvFileStatus?.text = "Select File for Upload"
    activateModeButton(composite = true)
    }

    btnModeComplex?.setOnClickListener {
    selectedMode = "COMPLEX"
    tvFileStatus?.text = "Select File for Upload"
    activateModeButton(composite = false)
    }

    // ── File Picker ────────────────────────────────────────────────────────
    btnSearchFile?.setOnClickListener {
    filePickerLauncher.launch(arrayOf("*/*"))
    }

    // ── Upload Button ──────────────────────────────────────────────────────
    btnFinalUpload?.setOnClickListener {
    if (selectedUri == null) {
    Toast.makeText(context, "Select a file first", Toast.LENGTH_SHORT).show()
    return@setOnClickListener
    }

    val title = etTaskTitle?.text.toString()
    if (title.isEmpty()) {
    etTaskTitle?.error = "Title Required"
    return@setOnClickListener
    }

    val ipAddress = etHubIp?.text?.toString()?.trim().orEmpty()
    // Validate manual routing selection
    if (!isAutoRouting && cbLocal?.isChecked != true && cbCloud?.isChecked != true) {
    Toast.makeText(context, "Pick Local or Hub/Cloud", Toast.LENGTH_SHORT).show()
    return@setOnClickListener
    }

    val mimeType = requireContext().contentResolver.getType(selectedUri!!) ?: ""
    val taskDesc = view?.findViewById<TextInputEditText>(R.id.etTaskDesc)?.text?.toString() ?: ""
    dispatchProcessingDialog(mimeType, title, ipAddress, taskDesc)
    }
    }

    // ─── Routing UI helper ────────────────────────────────────────────────────

    private fun setRoutingUI(auto: Boolean) {
    val ctx = requireContext()
    if (auto) {
    btnRoutingAuto?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.primary_color))
    btnRoutingAuto?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.white_color))
    btnRoutingManual?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.input_bg_color))
    btnRoutingManual?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.text_secondary))
    tvAutoRouteInfo?.visibility = View.VISIBLE
    layoutManualOptions?.visibility = View.GONE
    } else {
    btnRoutingManual?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.primary_color))
    btnRoutingManual?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.white_color))
    btnRoutingAuto?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.input_bg_color))
    btnRoutingAuto?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.text_secondary))
    tvAutoRouteInfo?.visibility = View.GONE
    layoutManualOptions?.visibility = View.VISIBLE
    }
    }

    private fun activateModeButton(composite: Boolean) {
    val ctx = requireContext()
    if (composite) {
    btnModeComposite?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.primary_color))
    btnModeComposite?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.white_color))
    btnModeComplex?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.input_bg_color))
    btnModeComplex?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.text_secondary))
    } else {
    btnModeComplex?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.primary_color))
    btnModeComplex?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.white_color))
    btnModeComposite?.backgroundTintList = android.content.res.ColorStateList.valueOf(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.input_bg_color))
    btnModeComposite?.setTextColor(
    androidx.core.content.ContextCompat.getColor(ctx, R.color.text_secondary))
    }
    }

    // ─── File-type-specific processing dialog dispatcher ─────────────────────

    /**
    * Detects the file type from MIME type and shows the appropriate
    * processing-mode dialog (or goes directly for unknown types).
    */
    private fun dispatchProcessingDialog(mimeType: String, title: String, ipAddress: String, taskDesc: String) {
    when {
    mimeType.contains("image") -> showImageModeDialog { mode ->
    selectedImageMode = mode
    startUpload(title, ipAddress, taskDesc)
    }
    mimeType.contains("video") -> showVideoModeDialog { mode ->
    selectedVideoMode = mode
    startUpload(title, ipAddress, taskDesc)
    }
    mimeType.contains("pdf") -> showPdfModeDialog { mode ->
    selectedPdfMode = mode
    startUpload(title, ipAddress, taskDesc)
    }
    mimeType.contains("text") || mimeType.contains("json") ||
    mimeType.contains("csv") || mimeType.contains("xml") -> showTextModeDialog { mode ->
    selectedTextMode = mode
    startUpload(title, ipAddress, taskDesc)
    }
    else -> startUpload(title, ipAddress, taskDesc) // docx, xlsx, zip, etc.
    }
    }

    // ─── Processing-mode dialogs ──────────────────────────────────────────────

    private fun showImageModeDialog(onModeChosen: (String) -> Unit) {
    val modeLabels = arrayOf(
    "Upscale photo 3× · laptop GPU",
    "Grayscale",
    "Object Detection (Face)",
    "Edge Detection",
    "Blur (Gaussian)",
    "Sharpen",
    "Sepia",
    "Invert (Negative)"
    )
    val modeValues = arrayOf(
    "UPSCALE_3X", "GRAYSCALE", "OBJECT_DETECTION", "EDGE_DETECT", "BLUR", "SHARPEN", "SEPIA", "INVERT"
    )
    var idx = modeValues.indexOf(selectedImageMode).takeIf { it >= 0 } ?: 0

    com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
    .setTitle("Choose Image Processing")
    .setSingleChoiceItems(modeLabels, idx) { _, which -> idx = which }
    .setPositiveButton("Process") { _, _ -> onModeChosen(modeValues[idx]) }
    .setNegativeButton("Cancel", null)
    .show()
    }

    private fun showVideoModeDialog(onModeChosen: (String) -> Unit) {
    val modeLabels = arrayOf(
    "Face Detection (AI)",
    "Frame Analytics (Edge density report)",
    "Thumbnail Extract (First clear frame)",
    "Passthrough (Store + link)"
    )
    val modeValues = arrayOf(
    "FACE_DETECTION", "FRAME_ANALYTICS", "THUMBNAIL", "PASSTHROUGH"
    )
    var idx = modeValues.indexOf(selectedVideoMode).takeIf { it >= 0 } ?: 0

    com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
    .setTitle("Choose Video Processing")
    .setSingleChoiceItems(modeLabels, idx) { _, which -> idx = which }
    .setPositiveButton("Process") { _, _ -> onModeChosen(modeValues[idx]) }
    .setNegativeButton("Cancel", null)
    .show()
    }

    private fun showPdfModeDialog(onModeChosen: (String) -> Unit) {
    val modeLabels = arrayOf(
    "Analyze (Word / page count + metadata)",
    "Text Extract (Pull all readable text)",
    "Store & Link (Save original, return URL)"
    )
    val modeValues = arrayOf(
    "ANALYZE", "TEXT_EXTRACT", "STORE"
    )
    var idx = modeValues.indexOf(selectedPdfMode).takeIf { it >= 0 } ?: 0

    com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
    .setTitle("Choose PDF Processing")
    .setSingleChoiceItems(modeLabels, idx) { _, which -> idx = which }
    .setPositiveButton("Process") { _, _ -> onModeChosen(modeValues[idx]) }
    .setNegativeButton("Cancel", null)
    .show()
    }

    private fun showTextModeDialog(onModeChosen: (String) -> Unit) {
    val modeLabels = arrayOf(
    "Word Count (Words, lines, chars)",
    "Keyword Frequency (Top-20 words)",
    "Sentiment Scan (Positive / Negative ratio)",
    "Store & Link (Save original, return URL)"
    )
    val modeValues = arrayOf(
    "WORD_COUNT", "KEYWORD_FREQ", "SENTIMENT", "STORE"
    )
    var idx = modeValues.indexOf(selectedTextMode).takeIf { it >= 0 } ?: 0

    com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
    .setTitle("Choose Text Processing")
    .setSingleChoiceItems(modeLabels, idx) { _, which -> idx = which }
    .setPositiveButton("Process") { _, _ -> onModeChosen(modeValues[idx]) }
    .setNegativeButton("Cancel", null)
    .show()
    }

    // ─── Core upload / routing logic ─────────────────────────────────────────

    /**
    * Determines the execution route (based on Auto/Manual selection and
    * decision engine), then performs the upload or local processing.
    */
    private fun startUpload(title: String, ipAddress: String, taskDesc: String = "") {
    if (uploadJob?.isActive == true) return
    requireActivity().getSharedPreferences("OffloadXPrefs", Context.MODE_PRIVATE)
    .edit().putString("hub_ip", ipAddress).apply()

    val battery = getBatteryPercentage()
    val netType = getNetworkType()
    val ctx = requireContext()
    val fileToUpload = selectedUri ?: return
    val mimeType = ctx.contentResolver.getType(fileToUpload) ?: ""
    // Combine all chosen modes into a single extra param map
    val chosenMode = resolveFileProcessingMode(mimeType)

    val uploadSizeMB = actualFileSizeMB
    val uploadMode = selectedMode

    val manualRoute = if (isAutoRouting) null else {
        if (cbCloud?.isChecked == true) ExecutionRoute.HUB else ExecutionRoute.LOCAL
    }
    val decision = DecisionEngine().decide(
        dataSizeMB = uploadSizeMB,
        batteryPercent = battery,
        networkType = netType,
        manualRoute = manualRoute
    )
    if (mimeType.startsWith("image/") && selectedImageMode == "UPSCALE_3X" &&
        decision == ExecutionRoute.LOCAL
    ) {
        Toast.makeText(ctx, "3× upscaling needs the laptop. Check your routing settings.", Toast.LENGTH_LONG).show()
        return
    }

    btnFinalUpload?.isEnabled = false
    btnFinalUpload?.alpha = 0.4f
    btnFinalUpload?.text = "Processing…"  // overrides "Upload Task"

    uploadJob = viewLifecycleOwner.lifecycleScope.launch {
    val start = System.currentTimeMillis()
    val taskStartMs = start

    var routeDuration = System.currentTimeMillis() - start
    var hubComputeTimeMs: Long = 0L
    var executionStatusMsg = "Decided Route"
    var finalProcessedUrl = ""
    var resultFileType = ""
    var taskSucceeded = true

    if (decision == ExecutionRoute.HUB || decision == ExecutionRoute.CLOUD) {
    if (ipAddress.isBlank()) {
        Toast.makeText(context, "Pair with your laptop first", Toast.LENGTH_LONG).show()
        btnFinalUpload?.isEnabled = true
        btnFinalUpload?.alpha = 1.0f
        btnFinalUpload?.text = "Process file"
        return@launch
    }

    // Fast reachability check — fail in ~2s instead of 60s timeout
    val baseUrl = normalizeHubAddress(ipAddress)
    val reachable = withContext(Dispatchers.IO) {
        var probe: java.net.HttpURLConnection? = null
        try {
            probe = java.net.URL("$baseUrl/api/health/").openConnection() as java.net.HttpURLConnection
            authorizeHubConnection(ctx, probe)
            probe.connectTimeout = 2000
            probe.readTimeout = 2000
            probe.requestMethod = "GET"
            probe.responseCode in 200..299
        } catch (_: Exception) { false }
        finally { probe?.disconnect() }
    }

    if (!reachable) {
        withContext(Dispatchers.Main) {
            if (!isAdded) return@withContext
            btnFinalUpload?.isEnabled = true
            btnFinalUpload?.alpha = 1.0f
            btnFinalUpload?.text = "Process file"
            Toast.makeText(context, "Hub unreachable at $ipAddress", Toast.LENGTH_LONG).show()
        }
        return@launch
    }

    val client = HubOffloadClient(ctx)
    val tier = if (decision == ExecutionRoute.CLOUD) "CLOUD" else "HUB"
    val offloadResponse = client.offloadToHub(
    ipAddress, "android_device_1", "IMAGE_GRAYSCALE", fileToUpload, tier,
    imageMode = selectedImageMode,
    pdfMode = selectedPdfMode,
    textMode = selectedTextMode,
    videoMode = selectedVideoMode
    )

    routeDuration = System.currentTimeMillis() - start
    hubComputeTimeMs = offloadResponse.serverProcessingTimeMs

    if (offloadResponse.success) {
    val tierLabel = if (tier == "CLOUD") "Cloud" else "Hub"
    executionStatusMsg = "[$tierLabel OK] Round-trip: ${routeDuration}ms | Server compute: ${hubComputeTimeMs}ms"
    offloadResponse.computeDevice?.let { executionStatusMsg += " | $it" }
    finalProcessedUrl = offloadResponse.resultMsg.orEmpty()
    resultFileType = offloadResponse.fileType
    offloadResponse.errorMessage?.let { executionStatusMsg += " | $it" }
    } else {
    val tierLabel = if (tier == "CLOUD") "Cloud" else "Hub"
    taskSucceeded = false
    executionStatusMsg = "[$tierLabel FAIL] ${offloadResponse.errorMessage}"
    }
    } else {
    // Local processing benchmark
    val localStart = System.currentTimeMillis()
    withContext(Dispatchers.Default) { runLocalBenchmarkCompute() }
    val localDone = System.currentTimeMillis()
    routeDuration = localDone - localStart
    lastLocalBenchmarkMs = routeDuration
    executionStatusMsg = "[Local OK] On-device compute: ${routeDuration}ms"
    }

    // ── Switch to Main thread to update UI ────────────────────────────
    withContext(Dispatchers.Main) {
    if (!isAdded) return@withContext // fragment gone

    btnFinalUpload?.isEnabled = true
    btnFinalUpload?.alpha = 1.0f
    btnFinalUpload?.text = "Process file"

    val logStr = "Mode: $uploadMode | Route: $decision | "+
    "Size: ${"%.2f".format(uploadSizeMB)}MB | Processing: $chosenMode\n$executionStatusMsg"

    viewModel.addTask(title, logStr)

    val dbNode = when (decision) {
    ExecutionRoute.LOCAL -> "LOCAL"
    ExecutionRoute.HUB -> "HUB"
    ExecutionRoute.CLOUD -> "CLOUD"
    }

    // Determine what the server actually returned — prefer server result's file_type
    // because e.g. video THUMBNAIL → image, FRAME_ANALYTICS → data, PASSTHROUGH → video
    val (prettyFileType, extStr) = when {
    mimeType.contains("image") -> Pair("image", ".jpg")
    mimeType.contains("video") -> Pair("video", ".mp4") // fixed from "image"
    mimeType.contains("pdf") -> Pair("pdf", ".pdf")
    mimeType.contains("text") -> Pair("text", ".txt")
    mimeType.contains("csv") -> Pair("text", ".csv")
    mimeType.contains("json") -> Pair("text", ".json")
    mimeType.contains("word") ||
    mimeType.contains("wordprocessingml") -> Pair("doc", ".docx")
    mimeType.contains("spreadsheetml") ||
    mimeType.contains("ms-excel") -> Pair("doc", ".xlsx")
    else -> Pair("doc", "")
    }

    val modeSuffix = "[$chosenMode]"
    val today = java.text.SimpleDateFormat("MMM dd, yyyy",
    java.util.Locale.getDefault()).format(java.util.Date())
    val recordedMs = if (hubComputeTimeMs > 0L) hubComputeTimeMs else routeDuration

    if (taskSucceeded) viewModel.addFile(
    FileModel(
    fileName = title + (Uri.parse(finalProcessedUrl).lastPathSegment
        ?.substringAfterLast('.', "")?.takeIf { it.isNotBlank() }?.let { ".$it" } ?: extStr),
    fileSize = "${"%.2f".format(uploadSizeMB)} MB",
    fileDate = today,
    fileType = resultFileType.ifBlank { prettyFileType },
    processedUrl = finalProcessedUrl,
    description = taskDesc.ifEmpty { executionStatusMsg },
    processingTimeMs = recordedMs,
    dataSizeMB = uploadSizeMB,
    taskType = uploadMode,
    executionNode = dbNode
    )
    )

    // ── Log to SQLite ─────────────────────────────────────────────
    val taskEndMs = System.currentTimeMillis()
    val dbDataType = when (uploadMode) {
    "COMPOSITE"-> "COMPOSITE"
    "COMPLEX"-> "COMPLEX"
    "DIRECT REDIRECTION"-> "SIMPLE"
    else -> "COMPOSITE"
    }
    val dbStatus = if (taskSucceeded) "SUCCESS" else "FAILURE"
    kotlinx.coroutines.withContext(Dispatchers.IO) {
    logRepo.insertLog(
    taskName = title,
    dataType = dbDataType,
    processingNode = dbNode,
    startTimeMs = taskStartMs,
    endTimeMs = taskEndMs,
    status = dbStatus,
    inputSizeMB = uploadSizeMB
    )
    }

    Toast.makeText(context, executionStatusMsg, Toast.LENGTH_LONG).show()
    }
    }
    }

    /** Returns human-readable processing mode for the selected file type. */
    private fun resolveFileProcessingMode(mimeType: String): String = when {
    mimeType.contains("image") -> selectedImageMode
    mimeType.contains("video") -> selectedVideoMode
    mimeType.contains("pdf") -> selectedPdfMode
    mimeType.contains("text") || mimeType.contains("json") ||
    mimeType.contains("csv") || mimeType.contains("xml") -> selectedTextMode
    else -> "DEFAULT"
    }

    // ─── Local CPU benchmark simulation ──────────────────────────────────────

    private fun runLocalBenchmarkCompute() {
    val size = 400
    val matrix = Array(size) { row -> IntArray(size) { col -> row * size + col } }
    val temp = Array(size) { IntArray(size) }
    repeat(20) {
    for (r in 0 until size) for (c in 0 until size) temp[c][r] = matrix[r][c]
    for (r in 0 until size) for (c in 0 until size) matrix[r][c] = temp[r][c]
    }
    }

    // ─── File analysis ────────────────────────────────────────────────────────

    private fun analyzeFile(uri: Uri) {
    val mimeType = requireContext().contentResolver.getType(uri) ?: ""

    requireContext().contentResolver.query(uri, null, null, null, null)?.use { cursor ->
    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
    if (sizeIndex != -1 && cursor.moveToFirst()) {
    val sizeBytes = cursor.getLong(sizeIndex)
    actualFileSizeMB = sizeBytes / (1024.0 * 1024.0)
    val fileName = if (nameIndex >= 0) cursor.getString(nameIndex) ?: "Unknown" else "Unknown"

    // No file size limit - OffloadX is designed for heavy workloads

    val typHint = when {
    mimeType.contains("image") -> "Image"
    mimeType.contains("video") -> "Video"
    mimeType.contains("pdf") -> "PDF"
    mimeType.contains("text") || mimeType.contains("csv") ||
    mimeType.contains("json") -> "Text"
    else -> "Document"
    }

    tvFileStatus?.text =
    "$typHint: $fileName\nSize: ${"%.2f".format(actualFileSizeMB)} MB"
    }
    }
    }

    // ─── System helpers ───────────────────────────────────────────────────────

    private fun getBatteryPercentage(): Int {
    val bm = requireContext().getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    return bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    }

    private fun getNetworkType(): NetworkType {
    val cm = requireContext().getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    val activeNetwork = cm.activeNetwork ?: return NetworkType.OFFLINE
    val caps = cm.getNetworkCapabilities(activeNetwork) ?: return NetworkType.OFFLINE
    return when {
    caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || cm.isActiveNetworkMetered -> NetworkType.MOBILE
    caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) -> NetworkType.WIFI
    else -> NetworkType.OFFLINE
    }
    }

    override fun onDestroyView() {
    super.onDestroyView()
    // Clear all view references

    etHubIp = null
    etTaskTitle = null
    tvFileStatus = null
    btnRoutingAuto = null
    btnRoutingManual = null
    tvAutoRouteInfo = null
    layoutManualOptions = null
    cbLocal = null
    cbCloud = null
    tvManualRouteInfo = null
    btnModeComposite = null
    btnModeComplex = null
    btnSearchFile = null
    btnFinalUpload = null
    }
}
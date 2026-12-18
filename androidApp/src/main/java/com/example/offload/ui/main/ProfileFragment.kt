package com.example.offload.ui.main
import com.example.offload.R

import com.example.offload.ui.main.*
import com.example.offload.ui.adapter.*
import com.example.offload.viewmodel.*
import com.example.offload.model.*
import com.example.offload.data.local.*
import com.example.offload.data.remote.*
import com.example.offload.engine.*



import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.SwitchCompat
import androidx.fragment.app.Fragment
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import android.net.Uri
import android.widget.EditText
import android.widget.LinearLayout
import com.google.android.material.imageview.ShapeableImageView

class ProfileFragment : Fragment(R.layout.fragment_profile) {

    private val pickMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            view?.findViewById<ShapeableImageView>(R.id.ivProfilePic)?.setImageURI(uri)
            try {
                // Copy the picture to internal storage so we have persistent access
                val inputStream = requireActivity().contentResolver.openInputStream(uri)
                if (inputStream != null) {
                    val prefs = requireActivity().getSharedPreferences("OffloadXPrefs", android.content.Context.MODE_PRIVATE)
                    
                    // delete old file if it exists to clean up disk space
                    val oldUri = prefs.getString("pfp_uri", null)
                    if (oldUri != null && oldUri.startsWith("/")) {
                        java.io.File(oldUri).delete()
                    }
                
                    val fileName = "profile_pic_${System.currentTimeMillis()}.jpg"
                    val file = java.io.File(requireContext().filesDir, fileName)
                    val outputStream = java.io.FileOutputStream(file)
                    inputStream.copyTo(outputStream)
                    inputStream.close()
                    outputStream.close()
                    
                    val bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
                    if (bitmap != null) {
                        view?.findViewById<ShapeableImageView>(R.id.ivProfilePic)?.setImageBitmap(bitmap)
                    }
                    
                    prefs.edit().putString("pfp_uri", file.absolutePath).apply()
                } else {
                    Toast.makeText(context, "Could not open selected image", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                e.printStackTrace()
                Toast.makeText(context, "Failed to save profile picture permanently", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val tvUserName  = view.findViewById<TextView>(R.id.tvUserName)
        val tvUserEmail   = view.findViewById<TextView>(R.id.tvUserEmail)
        val switch        = view.findViewById<SwitchCompat>(R.id.switchDarkMode)
        val btnPass       = view.findViewById<LinearLayout>(R.id.btnChangePasswordLayout)
        val btnLogout     = view.findViewById<Button>(R.id.btnLogout)
        val ivProfilePic  = view.findViewById<ShapeableImageView>(R.id.ivProfilePic)
        val btnEditProfile = view.findViewById<LinearLayout>(R.id.btnEditProfileLayout)
        val btnDeleteAccount = view.findViewById<Button>(R.id.btnDeleteAccount)
        
        // Edge Node components
        val btnSetHubIp = view.findViewById<LinearLayout>(R.id.btnSetHubIpLayout)
        val tvCurrentHubIp = view.findViewById<TextView>(R.id.tvCurrentHubIp)

        val prefs = requireActivity().getSharedPreferences("OffloadXPrefs", android.content.Context.MODE_PRIVATE)

        // --- Hub IP Configuration ---
        val currentIp = prefs.getString("hub_ip", "")
        tvCurrentHubIp.text = currentIp?.takeIf { it.isNotBlank() } ?: "No laptop paired"

        btnSetHubIp.setOnClickListener {
            val address = EditText(requireContext()).apply {
                inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_URI
                hint = "http://192.168.1.5:8000"
                setSingleLine()
            }
            val editor = AlertDialog.Builder(requireContext())
                .setTitle("Development server")
                .setMessage("Enter the address printed by run_server.py. Use a trusted local network.")
                .setView(address)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create()

            AlertDialog.Builder(requireContext())
                .setTitle("Laptop connection")
                .setMessage("Connect Tailscale on both devices. To pair or switch laptops, open Upload and tap Pair with laptop.")
                .setNeutralButton("Development server") { _, _ ->
                    editor.show()
                    editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                        val rawAddress = address.text.toString().trim()
                        val origin = pairedOrigin(normalizeHubAddress(rawAddress))
                        if (origin == null) {
                            address.error = "Enter a valid server address"
                        } else {
                            prefs.edit().putString("hub_ip", origin).apply()
                            tvCurrentHubIp.text = origin
                            editor.dismiss()
                        }
                    }
                }
                .setPositiveButton("OK", null)
                .show()
        }

        // --- Profile Picture Logic ---
        val savedUri = prefs.getString("pfp_uri", null)
        if (savedUri != null) {
            try {
                if (savedUri.startsWith("/")) { // It's an internal file path
                    val bitmap = android.graphics.BitmapFactory.decodeFile(savedUri)
                    if (bitmap != null) {
                        ivProfilePic.setImageBitmap(bitmap)
                    } else {
                        ivProfilePic.setImageURI(Uri.fromFile(java.io.File(savedUri)))
                    }
                } else { // Fallback for old URI style
                    ivProfilePic.setImageURI(Uri.parse(savedUri))
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        ivProfilePic.setOnClickListener {
            pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }

        tvUserName.text = "OffloadX"
        tvUserEmail.text = "Local device"
        listOf(btnPass, btnLogout, btnEditProfile, btnDeleteAccount).forEach { it.visibility = View.GONE }

        // --- Dark Mode Toggle ---
        val isDark = prefs.getBoolean("dark_mode", AppCompatDelegate.getDefaultNightMode() == AppCompatDelegate.MODE_NIGHT_YES)
        switch.isChecked = isDark


        switch.setOnCheckedChangeListener { _, isChecked ->
            prefs.edit().putBoolean("dark_mode", isChecked).apply()
            if (isChecked) {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            } else {
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            }
        }

        // --- Privacy Policy ---
        view.findViewById<LinearLayout>(R.id.btnPrivacyPolicyLayout)?.setOnClickListener {
            showPrivacyPolicyDialog()
        }

        // --- Help & Support ---
        view.findViewById<LinearLayout>(R.id.btnHelpSupportLayout)?.setOnClickListener {
            showHelpSupportDialog()
        }

    }

    // ── Privacy Policy Dialog ─────────────────────────────────────────────────
    private fun showPrivacyPolicyDialog() {
        val policy = """
Files and processing results stay on the laptop you connect to. Task history is stored on this phone. OffloadX does not require an account. Transfers use the private connection to your paired laptop.
        """.trimIndent()

        AlertDialog.Builder(requireContext())
            .setTitle("Privacy Policy")
            .setMessage(policy)
            .setPositiveButton("Got it", null)
            .show()
    }

    // ── Help & Support Dialog ─────────────────────────────────────────────────
    private fun showHelpSupportDialog() {
        val helpText = """
Need help? We're here for you!

Contact Us
   Email: offloadxhelp@gmail.com
   Response time: within 24–48 hours

─────────────────────────────
FREQUENTLY ASKED QUESTIONS

Q: The edge node shows "Not connected"?
A: Connect Tailscale on both devices and keep OffloadX Hub open on your laptop. In Upload, tap Pair with laptop and scan the QR code.

Q: Processing fails with a timeout?
A: Large video files may take time. Increase the read timeout or try a smaller file. Make sure the server console shows no errors.

Q: Can I use cloud mode without a laptop?
A: Cloud simulation runs on the paired laptop.

Q: How do I clear my processed file history?
A: Go to the Downloads tab → triple-dot menu → Clear All.

Q: What file types are supported?
A: Images (JPG/PNG/WebP), Videos (MP4/MKV), PDFs, Text/CSV/JSON files, and Word/Excel documents.

Q: Why does the decision engine sometimes pick Local?
A: The engine picks Local when battery is critically low (<=5%), when the device is offline, or when on mobile data with files >50 MB to save bandwidth.

─────────────────────────────
Quick Tips
• Tap the Edge Node Status "Ping" button in the Dashboard to verify connection.
• Use "Manual" routing to force a specific node for testing.
• The Stats tab shows benchmark comparisons between Local, Hub, and Cloud.
        """.trimIndent()

        val scrollView = android.widget.ScrollView(requireContext())
        val tv = android.widget.TextView(requireContext()).apply {
            text = helpText
            textSize = 13f
            setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(), R.color.text_primary))
            val pad = (16 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        scrollView.addView(tv)

        AlertDialog.Builder(requireContext())
            .setTitle("Help & Support")
            .setView(scrollView)
            .setPositiveButton("Close", null)
            .setNeutralButton("Send Email") { _, _ ->
                try {
                    val intent = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                        data = android.net.Uri.parse("mailto:offloadxhelp@gmail.com")
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "OffloadX Support Request")
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(context, "No email app found. Please email: offloadxhelp@gmail.com", Toast.LENGTH_LONG).show()
                }
            }
            .show()
    }
}
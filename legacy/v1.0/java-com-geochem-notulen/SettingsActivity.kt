package com.geochem.notulen

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.RadioButton
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsActivity : AppCompatActivity() {

    private lateinit var etKey: EditText
    private lateinit var etModel: EditText
    private lateinit var etCompany: EditText
    private lateinit var etNotulis: EditText
    private lateinit var etGlossary: EditText
    private lateinit var rbId: RadioButton
    private lateinit var rbEn: RadioButton

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)
        title = "Pengaturan"
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        etKey = findViewById(R.id.etKey)
        etModel = findViewById(R.id.etModel)
        etCompany = findViewById(R.id.etCompany)
        etNotulis = findViewById(R.id.etNotulis)
        etGlossary = findViewById(R.id.etGlossary)
        rbId = findViewById(R.id.rbId)
        rbEn = findViewById(R.id.rbEn)

        etKey.setText(Prefs.apiKey(this))
        etModel.setText(Prefs.model(this))
        etCompany.setText(Prefs.company(this))
        etNotulis.setText(Prefs.notulis(this))
        etGlossary.setText(Prefs.glossary(this))
        if (Prefs.english(this)) rbEn.isChecked = true else rbId.isChecked = true

        findViewById<Button>(R.id.btnGetKey).setOnClickListener {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
            } catch (e: Exception) {
                Toast.makeText(this, "Buka aistudio.google.com/apikey di browser", Toast.LENGTH_LONG).show()
            }
        }
        findViewById<Button>(R.id.btnModels).setOnClickListener { testAndPickModel(it as Button) }
        findViewById<Button>(R.id.btnSaveSettings).setOnClickListener {
            save()
            Toast.makeText(this, "Pengaturan disimpan", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    override fun onPause() {
        super.onPause()
        save()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    private fun save() {
        Prefs.save(
            this,
            apiKey = etKey.text.toString(),
            model = etModel.text.toString().ifBlank { DEFAULT_MODEL },
            company = etCompany.text.toString(),
            notulis = etNotulis.text.toString(),
            english = rbEn.isChecked,
            glossary = etGlossary.text.toString()
        )
    }

    private fun testAndPickModel(btn: Button) {
        val key = etKey.text.toString().trim()
        if (key.isEmpty()) {
            Toast.makeText(this, "Isi API key dulu.", Toast.LENGTH_SHORT).show()
            return
        }
        btn.isEnabled = false
        btn.text = "Menghubungi Gemini…"
        lifecycleScope.launch {
            try {
                val models = withContext(Dispatchers.IO) { GeminiClient(key, DEFAULT_MODEL).listModels() }
                if (models.isEmpty()) {
                    Toast.makeText(this@SettingsActivity, "API key valid, tetapi tidak ada model yang tersedia.", Toast.LENGTH_LONG).show()
                } else {
                    val arr = models.toTypedArray()
                    AlertDialog.Builder(this@SettingsActivity)
                        .setTitle("API key valid ✓ — pilih model\n(disarankan: versi \"flash\" terbaru)")
                        .setItems(arr) { _, which -> etModel.setText(arr[which]) }
                        .setNegativeButton("Tutup", null)
                        .show()
                }
            } catch (e: Exception) {
                AlertDialog.Builder(this@SettingsActivity)
                    .setTitle("Gagal terhubung")
                    .setMessage(friendlyError(e))
                    .setPositiveButton("OK", null)
                    .show()
            } finally {
                btn.isEnabled = true
                btn.text = "Tes API key & pilih model"
            }
        }
    }
}

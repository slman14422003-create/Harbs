package com.salman.herbalencyclopedia.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.salman.herbalencyclopedia.data.remote.CatalogFile
import com.salman.herbalencyclopedia.ui.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ManualCatalogImport(
    onImport: (String, (Boolean, String?) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    contentColor: Color = MaterialTheme.colorScheme.primary
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf<String?>(null) }
    var inspection by remember { mutableStateOf<CatalogFile.Inspection?>(null) }
    var busy by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }
    val readFailed = tr("تعذّرت قراءة الملف")
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            saveError = null
            scope.launch {
                val body = CatalogFile.read(context, uri)
                text = body
                inspection = if (body == null) {
                    CatalogFile.Inspection(false, readFailed)
                } else {
                    withContext(Dispatchers.Default) { CatalogFile.inspect(body) }
                }
                busy = false
            }
        }
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        OutlinedButton(
            onClick = { launcher.launch(arrayOf("application/json", "text/plain", "application/octet-stream", "*/*")) },
            enabled = !busy
        ) {
            Text(tr("اختيار ملف JSON يدوياً"), color = contentColor)
        }
        val err = saveError
        if (err != null) {
            Spacer(Modifier.height(6.dp))
            Text(err, color = contentColor, style = MaterialTheme.typography.labelSmall)
        }
    }
    val result = inspection
    if (result != null) {
        AlertDialog(
            onDismissRequest = { inspection = null; text = null },
            title = { Text(tr("نتيجة اختبار الملف")) },
            text = {
                Column {
                    if (result.ok) {
                        Text(tr("الملف سليم ويمكن تحميله"))
                        Spacer(Modifier.height(8.dp))
                        Text(tr("أعشاب") + ": " + result.herbs)
                        Text(tr("تصنيفات") + ": " + result.categories)
                        Text(tr("خلطات") + ": " + result.blends)
                        if (result.skippedHerbs > 0) Text(tr("أعشاب متجاهلة") + ": " + result.skippedHerbs)
                        if (result.orphanHerbs > 0) Text(tr("أعشاب بتصنيف غير موجود") + ": " + result.orphanHerbs)
                    } else {
                        Text(tr(result.reason))
                    }
                }
            },
            confirmButton = {
                if (result.ok) {
                    TextButton(onClick = {
                        val body = text
                        inspection = null
                        text = null
                        if (body != null) onImport(body) { ok, msg -> if (!ok) saveError = msg }
                    }) { Text(tr("تحميل وحفظ محلياً")) }
                } else {
                    TextButton(onClick = { inspection = null; text = null }) { Text(tr("إغلاق")) }
                }
            },
            dismissButton = {
                if (result.ok) TextButton(onClick = { inspection = null; text = null }) { Text(tr("إلغاء")) }
            }
        )
    }
}

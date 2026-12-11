package com.dubfa.ai

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalLayoutDirection

@OptIn(ExperimentalMaterial3Api::class)
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme {
                    var video by remember { mutableStateOf<Uri?>(null) }
                    var message by remember { mutableStateOf("برای شروع، یک ویدئو انتخاب کنید.") }
                    val picker = rememberLauncherForActivityResult(
                        ActivityResultContracts.OpenDocument()
                    ) { uri ->
                        video = uri
                        message = if (uri == null) "فایلی انتخاب نشد." else "ویدئو انتخاب شد. اتصال آپلود در مرحله بعد تکمیل می‌شود."
                    }
                    Scaffold(topBar = {
                        CenterAlignedTopAppBar(title = { Text("DUBFA AI") })
                    }) { padding ->
                        Column(
                            modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(18.dp)
                        ) {
                            Text("استودیوی دوبله هوشمند فارسی", style = MaterialTheme.typography.headlineSmall)
                            Text("ویدئوی انگلیسی، هندی، ترکی و زبان‌های دیگر را انتخاب کنید و خروجی فارسی دریافت کنید.")
                            OutlinedButton(onClick = { picker.launch(arrayOf("video/*")) }) {
                                Text("انتخاب ویدئو از گوشی")
                            }
                            Text(if (video == null) "فایلی انتخاب نشده" else "ویدئو آماده انتخاب شده است")
                            Text("حداکثر مدت هدف: ۲ ساعت")
                            Text("زبان خروجی: فارسی")
                            Text(message, color = MaterialTheme.colorScheme.secondary)
                            Button(onClick = { message = "سرویس آپلود و موتور دوبله هنوز به این نسخه متصل نشده‌اند." }, enabled = video != null) {
                                Text("شروع دوبله")
                            }
                        }
                    }
                }
            }
        }
    }
}

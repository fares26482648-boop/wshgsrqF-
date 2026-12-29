package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.PostDialect
import com.example.data.PostType
import com.example.ui.components.GlassCard
import com.example.viewmodel.AiImageUiState
import com.example.viewmodel.AiTextUiState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    textState: AiTextUiState,
    imageState: AiImageUiState,
    onGeneratePost: (String, PostDialect, PostType) -> Unit,
    onRunTool: (String) -> Unit,
    onGenerateImage: (String) -> Unit,
    onUseInScheduler: () -> Unit
) {
    val context = LocalContext.current
    var tabIndex by remember { mutableIntStateOf(0) }
    var promptInput by remember { mutableStateOf("") }
    var imagePrompt by remember { mutableStateOf("") }
    var selectedDialect by remember { mutableStateOf(PostDialect.EGYPTIAN_AR) }

    Column(modifier = Modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = tabIndex) {
            Tab(
                selected = tabIndex == 0,
                onClick = { tabIndex = 0 },
                text = { Text("مساعد المحتوى (Gemini)") }
            )
            Tab(
                selected = tabIndex == 1,
                onClick = { tabIndex = 1 },
                text = { Text("استوديو الصور (AI)") }
            )
        }

        if (tabIndex == 0) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GlassCard {
                        Text("توليد محتوى ذكي بدون تكرار", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "يعمل مباشرة عبر Firebase AI Logic (Gemini) مع حماية App Check — دون الحاجة لإدخال مفتاح API على الهاتف.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PostDialect.entries.forEach { d ->
                                FilterChip(
                                    selected = selectedDialect == d,
                                    onClick = { selectedDialect = d },
                                    label = { Text(d.labelAr) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = promptInput,
                            onValueChange = { promptInput = it },
                            label = { Text("اكتب موضوع المنشور أو سؤالك التسويقي") },
                            modifier = Modifier.fillMaxWidth().height(110.dp).testTag("ai_prompt_input"),
                            maxLines = 5
                        )
                        Button(
                            onClick = { onGeneratePost(promptInput, selectedDialect, PostType.MARKETING) },
                            modifier = Modifier.fillMaxWidth().testTag("ai_generate_post_btn")
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("إنشاء منشور تسويقي متكامل")
                        }
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(onClick = {
                                onRunTool("اقترح 10 عناوين جذابة ومبتكرة ${selectedDialect.labelAr} لموضوع: $promptInput")
                            }) { Text("عناوين جذابة") }
                            OutlinedButton(onClick = {
                                onRunTool("اقترح 15 هاشتاجًا عربيًا وإنجليزيًا متصدرًا لمجال: $promptInput")
                            }) { Text("هاشتاجات") }
                            OutlinedButton(onClick = {
                                onRunTool("أعطني جدول 7 أفكار منشورات يومية متنوعة ومبتكرة لصفحة Facebook عن: $promptInput")
                            }) { Text("أفكار يومية") }
                            OutlinedButton(onClick = {
                                onRunTool("اقترح أفضل أوقات النشر لجمهور عربي ومصري على Facebook مع تحليل سبب اختيار كل وقت لمجال: $promptInput")
                            }) { Text("أفضل أوقات النشر") }
                        }
                    }
                }

                item {
                    when (textState) {
                        is AiTextUiState.Idle -> Unit
                        is AiTextUiState.Loading -> GlassCard {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                Text("جاري التوليد عبر Gemini...")
                            }
                        }
                        is AiTextUiState.Streaming -> GlassCard {
                            Text("جاري الكتابة...", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(textState.text, style = MaterialTheme.typography.bodyMedium)
                        }
                        is AiTextUiState.Success -> GlassCard {
                            Text("النتيجة الجاهزة", style = MaterialTheme.typography.titleMedium)
                            Text(textState.text, style = MaterialTheme.typography.bodyMedium)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(ClipData.newPlainText("ai_post", textState.text))
                                }) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.size(4.dp))
                                    Text("نسخ")
                                }
                                Button(onClick = onUseInScheduler) {
                                    Text("إرسال للجدولة")
                                }
                            }
                        }
                        is AiTextUiState.Error -> GlassCard {
                            Text(
                                text = "خطأ من خدمة الذكاء الاصطناعي: ${textState.message}",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    GlassCard {
                        Text("إنشاء صور تسويقية للمنشورات", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "تعمل ميزة توليد الصور عبر نموذج Gemini Nano Banana 2.1 (قد تستغرق 30-60 ثانية، وتتطلب ترقية المشروع لخطة Blaze في Firebase).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = imagePrompt,
                            onValueChange = { imagePrompt = it },
                            label = { Text("وصف الصورة المطلوبة") },
                            placeholder = { Text("مثال: كوب قهوة مختصة على طاولة خشبية بإضاءة دافئة لتصميم إعلان") },
                            modifier = Modifier.fillMaxWidth().height(110.dp).testTag("ai_image_prompt_input"),
                            maxLines = 4
                        )
                        Button(
                            onClick = { onGenerateImage(imagePrompt) },
                            modifier = Modifier.fillMaxWidth().testTag("ai_generate_image_btn")
                        ) {
                            Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.size(6.dp))
                            Text("توليد الصورة بالذكاء الاصطناعي")
                        }
                    }
                }

                item {
                    when (imageState) {
                        is AiImageUiState.Idle -> Unit
                        is AiImageUiState.Loading -> GlassCard {
                            Column(
                                modifier = Modifier.fillMaxWidth().padding(18.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator()
                                Text("جاري إنشاء الصورة (قد يستغرق 30-60 ثانية)...")
                            }
                        }
                        is AiImageUiState.Success -> GlassCard {
                            Image(
                                bitmap = imageState.bitmap.asImageBitmap(),
                                contentDescription = "صورة تم إنشاؤها بالذكاء الاصطناعي",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                            )
                        }
                        is AiImageUiState.Error -> GlassCard {
                            Text(
                                text = "تعذر توليد الصورة: ${imageState.message}",
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }
        }
    }
}
